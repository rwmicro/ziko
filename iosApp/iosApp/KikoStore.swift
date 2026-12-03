import Foundation
import StoreKit
import UIKit
import ComposeApp

/// Ziko Plus côté iPhone : StoreKit 2.
///
/// L'achat se fait ici ; le code Kotlin partagé (composeApp/.../plus/StoreSubscriptionService.kt)
/// envoie ensuite l'identifiant de la transaction au serveur, qui la relit chez Apple
/// (App Store Server API) avant d'ouvrir Plus. Une transaction n'est close (`finish`) qu'une fois
/// enregistrée par le serveur : si l'app est coupée entre-temps, StoreKit la redonne au lancement.
///
/// Aucune clé ici : les produits se créent dans App Store Connect (docs/ziko-plus-stores.md).
final class KikoStore: NSObject, StoreBridge {
    static let shared = KikoStore()

    var platform: String { "ios" }

    private var updates: Task<Void, Never>?
    private var observer: StoreListener?
    /// Transactions vérifiées par StoreKit, en attente d'enregistrement par le serveur.
    private var unfinished: [String: Transaction] = [:]
    private let lock = NSLock()

    func start() {
        Store.shared.bridge = self
        // Renouvellements, accord parental (« Demander à acheter »), achat interrompu.
        updates = Task.detached { [weak self] in
            for await result in Transaction.updates {
                guard let self, case .verified(let tx) = result, tx.revocationDate == nil else { continue }
                self.keep(tx)
                self.observer?.onPurchases(purchases: [Self.purchase(of: tx)])
            }
        }
    }

    // MARK: - StoreBridge (appelé par Kotlin)

    func loadProducts(ids: [String], listener: StoreListener) {
        Task { @MainActor in
            do {
                var out: [StoreProduct] = []
                for product in try await Product.products(for: ids) {
                    let trial = await Self.trialDays(product)
                    out.append(StoreProduct(
                        productId: product.id,
                        price: product.displayPrice,
                        priceMicros: Self.micros(product.price),
                        currency: product.priceFormatStyle.currencyCode,
                        trialDays: trial
                    ))
                }
                listener.onProducts(products: out)
            } catch {
                listener.onError(message: "Le magasin n'a pas répondu. Réessaie.")
            }
        }
    }

    func purchase(productId: String, accountId: String, listener: StoreListener) {
        Task { @MainActor in
            do {
                guard let product = try await Product.products(for: [productId]).first else {
                    listener.onError(message: "Cette formule n'est pas encore en vente.")
                    return
                }
                var options: Set<Product.PurchaseOption> = []
                // Le compte Ziko voyage avec l'achat : le serveur vérifie qu'il est bien à cette personne.
                if let account = UUID(uuidString: accountId) { options.insert(.appAccountToken(account)) }
                switch try await product.purchase(options: options) {
                case .success(.verified(let tx)):
                    keep(tx)
                    listener.onPurchases(purchases: [Self.purchase(of: tx)])
                case .success(.unverified):
                    listener.onError(message: "L'achat n'a pas pu être vérifié. Réessaie.")
                case .pending:
                    listener.onError(message: "Achat en attente d'accord. Plus s'ouvrira dès qu'il sera validé.")
                case .userCancelled:
                    listener.onCancelled()
                @unknown default:
                    listener.onCancelled()
                }
            } catch {
                listener.onError(message: "Le magasin n'a pas répondu. Réessaie.")
            }
        }
    }

    func restore(listener: StoreListener) {
        Task { @MainActor in
            // Demande à l'App Store les achats faits ailleurs (autre iPhone, réinstallation).
            try? await AppStore.sync()
            var found: [StorePurchase] = []
            for await result in Transaction.currentEntitlements {
                guard case .verified(let tx) = result, tx.productType == .autoRenewable, tx.revocationDate == nil else {
                    continue
                }
                found.append(Self.purchase(of: tx))
            }
            listener.onPurchases(purchases: found)
        }
    }

    func finish(purchase: StorePurchase) {
        guard let id = purchase.transactionId else { return }
        lock.lock()
        let tx = unfinished.removeValue(forKey: id)
        lock.unlock()
        if let tx { Task { await tx.finish() } }
    }

    func observe(listener: StoreListener) {
        observer = listener
    }

    func openManagement() {
        Task { @MainActor in
            let scene = UIApplication.shared.connectedScenes.first { $0.activationState == .foregroundActive }
            if let scene = scene as? UIWindowScene {
                try? await AppStore.showManageSubscriptions(in: scene)
            } else if let url = URL(string: "https://apps.apple.com/account/subscriptions") {
                _ = await UIApplication.shared.open(url)
            }
        }
    }

    func formatPrice(micros: Int64, currency: String) -> String {
        (Decimal(micros) / 1_000_000).formatted(.currency(code: currency))
    }

    // MARK: - Outils

    private func keep(_ tx: Transaction) {
        lock.lock()
        unfinished[String(tx.id)] = tx
        lock.unlock()
    }

    private static func purchase(of tx: Transaction) -> StorePurchase {
        StorePurchase(productId: tx.productID, transactionId: String(tx.id), purchaseToken: nil)
    }

    private static func micros(_ price: Decimal) -> Int64 {
        NSDecimalNumber(decimal: price * 1_000_000).int64Value
    }

    /// Jours d'essai gratuit, seulement si cette personne y a encore droit.
    private static func trialDays(_ product: Product) async -> Int32 {
        guard let sub = product.subscription, let intro = sub.introductoryOffer, intro.paymentMode == .freeTrial,
              await sub.isEligibleForIntroOffer else { return 0 }
        let n = intro.period.value
        switch intro.period.unit {
        case .day: return Int32(n)
        case .week: return Int32(n * 7)
        case .month: return Int32(n * 30)
        case .year: return Int32(n * 365)
        @unknown default: return 0
        }
    }
}
