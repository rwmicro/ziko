import Foundation
import ComposeApp
#if canImport(Translation)
import Translation
#endif

// TranslationSession(installedSource:target:) n'existe qu'à partir du SDK iOS 26 (Xcode 26,
// Swift 6.2). Avec un SDK plus ancien (Xcode 16, CI macos-15), Translation s'importe mais la
// session ne se crée pas hors SwiftUI : on compile alors sans traduction locale.

/// Le pont vers la traduction d'Apple (framework Translation), appelé par l'app Kotlin
/// (NativeTranslator, composeApp/src/iosMain/kotlin/app/kiko/feed/Translation.ios.kt).
///
/// Sur l'appareil seulement, sans réseau : à partir d'iOS 26, pour une paire de langues déjà
/// téléchargée (Réglages › Général › Langue et région › Langues de traduction). Dans tous les
/// autres cas, on répond nil et l'app passe par le serveur (fonction Edge « translate »).
final class KikoTranslator: NSObject, NativeTranslator {
    static let shared = KikoTranslator()

    func translate(text: String, from: String, to: String, onResult: @escaping (String?) -> Void) {
        #if canImport(Translation) && compiler(>=6.2)
        if #available(iOS 26.0, *) {
            Task.detached(priority: .userInitiated) {
                onResult(await Self.translateInstalled(text, from: from, to: to))
            }
            return
        }
        #endif
        onResult(nil)
    }

    #if canImport(Translation) && compiler(>=6.2)
    @available(iOS 26.0, *)
    private static func translateInstalled(_ text: String, from: String, to: String) async -> String? {
        let source = Locale.Language(identifier: from)
        let target = Locale.Language(identifier: to)
        // « supported » : la paire existe mais n'est pas téléchargée ; la télécharger demande une
        // fenêtre système, alors on laisse le serveur traduire plutôt que d'interrompre.
        guard await LanguageAvailability().status(from: source, to: target) == .installed else { return nil }
        do {
            let session = TranslationSession(installedSource: source, target: target)
            return try await session.translate(text).targetText
        } catch {
            return nil
        }
    }
    #endif
}
