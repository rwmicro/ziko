import Foundation
import SwiftUI
#if canImport(ActivityKit)
import ActivityKit
#endif

/// Partagé entre l'app, les widgets et l'extension des notifications (groupe d'apps).
enum KikoGroup {
    static let id = "group.app.ziko"
    static let snapshotKey = "snapshot"
    static var defaults: UserDefaults? { UserDefaults(suiteName: id) }
}

/// Le JSON écrit par l'app Kotlin (composeApp/.../notifications/WidgetSnapshot.kt).
/// Les heures sont en millisecondes depuis 1970.
struct KikoSnapshot: Codable {
    var updatedAt: Double
    var streak: Streak?
    var partners: [Partner]
    var nextCall: Call?

    struct Streak: Codable {
        var conversationId: String
        var partnerName: String
        var days: Int
        var waitingForMe: Bool
    }

    struct Partner: Codable {
        var conversationId: String
        var name: String
        var timeZone: String
        var lastSeen: Double?
        var unread: Int
        var lastMessage: String?
        var lastMessageMine: Bool
        var streak: Int

        func online(at date: Date) -> Bool {
            guard let seen = lastSeen else { return false }
            return date.timeIntervalSince1970 * 1000 - seen < 5 * 60 * 1000
        }
    }

    struct Call: Codable {
        var callId: String
        var conversationId: String
        var partnerName: String
        var partnerTimeZone: String
        var startsAt: Double
        var minutes: Int

        var start: Date { Date(timeIntervalSince1970: startsAt / 1000) }
        var end: Date { start.addingTimeInterval(Double(minutes) * 60) }
    }

    static func decode(_ json: String?) -> KikoSnapshot? {
        guard let data = json?.data(using: .utf8), !data.isEmpty else { return nil }
        return try? JSONDecoder().decode(KikoSnapshot.self, from: data)
    }

    static func load() -> KikoSnapshot? {
        decode(KikoGroup.defaults?.string(forKey: KikoGroup.snapshotKey))
    }

    func save() {
        guard let data = try? JSONEncoder().encode(self), let json = String(data: data, encoding: .utf8) else { return }
        KikoGroup.defaults?.set(json, forKey: KikoGroup.snapshotKey)
    }
}

/// Couleurs du design system (composeApp/.../ui/theme/KikoColors.kt, palette claire).
enum KikoColor {
    static let paper = Color(red: 1.0, green: 0.976, blue: 0.925)
    static let ink = Color(red: 0.165, green: 0.122, blue: 0.102)
    static let mid = Color(red: 0.431, green: 0.384, blue: 0.349)
    static let primary = Color(red: 0.784, green: 0.220, blue: 0.102)
    static let primaryLight = Color(red: 1.0, green: 0.894, blue: 0.839)
    static let sun = Color(red: 0.965, green: 0.725, blue: 0.231)
    static let sunLight = Color(red: 1.0, green: 0.937, blue: 0.761)
    static let sunInk = Color(red: 0.478, green: 0.353, blue: 0.0)
    static let ok = Color(red: 0.055, green: 0.584, blue: 0.580)
    static let okLight = Color(red: 0.851, green: 0.945, blue: 0.937)
    static let okInk = Color(red: 0.039, green: 0.369, blue: 0.365)
    static let tints: [Color] = [
        Color(red: 0.961, green: 0.608, blue: 0.294), Color(red: 0.055, green: 0.584, blue: 0.580),
        Color(red: 0.867, green: 0.247, blue: 0.102), Color(red: 0.788, green: 0.541, blue: 0.071),
        Color(red: 0.549, green: 0.353, blue: 0.620), Color(red: 0.247, green: 0.486, blue: 0.675),
    ]

    /// La même teinte que l'avatar de l'app : le hashCode de Kotlin (String.hashCode de Java), puis abs % 6.
    static func tint(for name: String) -> Color {
        var h: Int32 = 0
        for unit in name.utf16 { h = h &* 31 &+ Int32(unit) }
        let index = Int(h == Int32.min ? 0 : abs(h)) % tints.count
        return tints[index]
    }

    /// Le ciel chez l'autre (ChatSky.kt) : aube 5-8 h, jour 8-18 h, crépuscule 18-21 h, nuit.
    static func sky(hour: Int) -> Color {
        switch hour {
        case 5...7: return Color(red: 0.961, green: 0.604, blue: 0.420)
        case 8...17: return Color(red: 0.427, green: 0.741, blue: 0.933)
        case 18...20: return Color(red: 0.886, green: 0.408, blue: 0.247)
        default: return Color(red: 0.110, green: 0.125, blue: 0.322)
        }
    }
}

enum KikoTime {
    static func clock(_ date: Date, timeZone: String) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "fr_FR")
        f.timeZone = TimeZone(identifier: timeZone) ?? .current
        f.dateFormat = "HH:mm"
        return f.string(from: date)
    }

    static func hour(_ date: Date, timeZone: String) -> Int {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: timeZone) ?? .current
        return cal.component(.hour, from: date)
    }

    static func city(_ timeZone: String) -> String {
        timeZone == "UTC" ? "UTC" : (timeZone.split(separator: "/").last.map(String.init) ?? timeZone).replacingOccurrences(of: "_", with: " ")
    }
}

/// Avatar sans photo : l'initiale sur la teinte du prénom.
struct KikoAvatar: View {
    var name: String
    var size: CGFloat

    var body: some View {
        Circle()
            .fill(KikoColor.tint(for: name))
            .frame(width: size, height: size)
            .overlay(
                Text(String(name.prefix(1)).uppercased())
                    .font(.system(size: size * 0.42, weight: .heavy, design: .rounded))
                    .foregroundColor(.white)
            )
    }
}

#if canImport(ActivityKit)
/// Appel prévu qui approche (maquettes 25, 32, 33, 35). Les noms suivent supabase/functions/_shared/payloads.ts.
@available(iOS 16.1, *)
struct CallAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var startsAtEpoch: Double
        var minutes: Int
        var joined: Bool

        var start: Date { Date(timeIntervalSince1970: startsAtEpoch) }
        var end: Date { start.addingTimeInterval(Double(minutes) * 60) }
    }

    var callId: String
    var conversationId: String
    var partnerName: String
    var partnerCity: String
    var partnerTimeZone: String
}

/// Série qui va se perdre ce soir (maquettes 34 et 36).
@available(iOS 16.1, *)
struct StreakAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var deadlineEpoch: Double
        var streak: Int

        var deadline: Date { Date(timeIntervalSince1970: deadlineEpoch) }
    }

    var conversationId: String
    var partnerName: String
}
#endif

enum KikoLink {
    static func chat(_ conversationId: String?) -> URL {
        URL(string: "ziko://chat/\(conversationId ?? "home")")!
    }
}

// MARK: - Humeurs de la mascotte

/// Les huit têtes de la mascotte. Les noms suivent MascotMood.kt (composeApp) et `mood` dans les
/// notifications (supabase/functions/_shared/copy.ts) : les trois doivent rester d'accord.
enum KikoMood: String {
    case hello, happy, worried, panic, party, sad, sulk, sleep

    /// La même règle que `mascotMood` côté Kotlin (MascotMood.kt) : détendue le matin, coucou à midi,
    /// inquiète à 19 h, panique à 22 h 30, fête quand tu as écrit, dort quand il fait nuit chez l'autre,
    /// boude après trois jours sans ouvrir l'app.
    static func now(_ snapshot: KikoSnapshot?, at date: Date = Date()) -> (mood: KikoMood, text: String) {
        let cal = Calendar.current
        let hour = cal.component(.hour, from: date)
        let minute = cal.component(.minute, from: date)
        let clock = hour * 60 + minute
        let streak = snapshot?.streak
        let daysAway = snapshot.map { Int((date.timeIntervalSince1970 * 1000 - $0.updatedAt) / 86_400_000) } ?? 0
        if daysAway >= 3 {
            if let name = streak?.partnerName { return (.sulk, "Je ne boude pas. Enfin, un peu. \(name) a demandé si tu allais bien.") }
            return (.sulk, "Je ne boude pas. Enfin, un peu.")
        }
        guard let streak else { return (.hello, "Un petit « halo » à quelqu'un ?") }
        if !streak.waitingForMe { return (.party, "\(streak.days) jours ! \(streak.partnerName) et toi, c'est du solide.") }
        let partnerHour = snapshot?.partners.first { $0.conversationId == streak.conversationId }
            .map { KikoTime.hour(date, timeZone: $0.timeZone) }
        if clock >= 22 * 60 + 30 { return (.panic, "Plus que \(remaining(24 * 60 - clock)) !") }
        if clock >= 19 * 60 { return (.worried, "Ta série de \(streak.days) jours commence à transpirer.") }
        if let h = partnerHour, h >= 23 || h < 7 { return (.sleep, "Il est \(h) h chez \(streak.partnerName). Ton message l'attendra à son réveil.") }
        if clock >= 12 * 60 { return (.hello, "Un petit « halo » en passant ?") }
        return (.happy, "\(streak.partnerName) t'a écrit. Tranquille, tu as la journée.")
    }

    /// « 1 h 30 », « 45 min ».
    static func remaining(_ minutes: Int) -> String {
        let h = minutes / 60, m = minutes % 60
        if h == 0 { return "\(m) min" }
        if m == 0 { return "\(h) h" }
        return "\(h) h \(String(format: "%02d", m))"
    }

    /// La couleur du design system qui va avec le ton (fond des vignettes).
    var tint: Color {
        switch self {
        case .hello, .happy: return KikoColor.sunLight
        case .worried: return KikoColor.primaryLight
        case .panic: return KikoColor.primary
        case .party: return KikoColor.sun
        case .sad, .sleep: return Color(red: 0.851, green: 0.906, blue: 0.965)
        case .sulk: return KikoColor.okLight
        }
    }
}

/// Un trait du dessin de Lézo : une forme pleine ou une ligne, dans un carré de 120.
struct LezoLayer {
    let path: Path
    let color: Color
    /// Épaisseur de la ligne ; nil pour une forme pleine.
    let width: CGFloat?

    /// Une ligne de LezoPoses.swift : « f couleur tracé », « s couleur épaisseur tracé » ou « c couleur x y rayon ».
    init?(_ line: Substring) {
        let head = line.split(separator: " ", maxSplits: 2)
        guard head.count == 3, let color = Self.color(head[1]) else { return nil }
        self.color = color
        switch head[0] {
        case "c":
            let n = Self.numbers(head[2])
            guard n.count == 3 else { return nil }
            path = Path(ellipseIn: CGRect(x: n[0] - n[2], y: n[1] - n[2], width: n[2] * 2, height: n[2] * 2))
            width = nil
        case "s":
            let stroke = head[2].split(separator: " ", maxSplits: 1)
            guard stroke.count == 2, let points = Double(stroke[0]) else { return nil }
            path = Self.path(stroke[1])
            width = CGFloat(points)
        default:
            path = Self.path(head[2])
            width = nil
        }
    }

    private static func color(_ hex: Substring) -> Color? {
        guard hex.count == 6, let v = UInt32(hex, radix: 16) else { return nil }
        return Color(
            red: Double(v >> 16 & 255) / 255,
            green: Double(v >> 8 & 255) / 255,
            blue: Double(v & 255) / 255
        )
    }

    private static func numbers(_ text: Substring) -> [CGFloat] {
        text.split(separator: " ").compactMap { Double($0).map { CGFloat($0) } }
    }

    /// Tracé SVG en coordonnées absolues : M, L, C, Q et Z suffisent, le script a déjà remplacé les arcs.
    private static func path(_ d: Substring) -> Path {
        var path = Path()
        var rest = d
        while let command = rest.popFirst() {
            let args = rest.prefix { !$0.isLetter }
            rest = rest.dropFirst(args.count)
            let n = numbers(args)
            let points = stride(from: 0, to: n.count - 1, by: 2).map { CGPoint(x: n[$0], y: n[$0 + 1]) }
            switch (command, points.count) {
            case ("M", 1): path.move(to: points[0])
            case ("L", 1): path.addLine(to: points[0])
            case ("Q", 2): path.addQuadCurve(to: points[1], control: points[0])
            case ("C", 3): path.addCurve(to: points[2], control1: points[0], control2: points[1])
            case ("Z", _): path.closeSubpath()
            default: break
            }
        }
        return path
    }
}

/// Lézo, le même dessin que dans l'app. Sur l'écran verrouillé, iOS le rend d'une seule teinte.
struct MascotHead: View {
    var mood: KikoMood

    private static let drawings: [KikoMood: [LezoLayer]] = [
        KikoMood.hello: LezoPoses.hello,
        .happy: LezoPoses.happy,
        .worried: LezoPoses.worried,
        .panic: LezoPoses.panic,
        .party: LezoPoses.party,
        .sad: LezoPoses.sad,
        .sulk: LezoPoses.sulk,
        .sleep: LezoPoses.sleep,
    ].mapValues { parts in
        parts.flatMap { $0.split(separator: "\n").compactMap { LezoLayer($0) } }
    }

    var body: some View {
        Canvas { ctx, size in
            ctx.scaleBy(x: size.width / 120, y: size.height / 120)
            for layer in Self.drawings[mood] ?? [] {
                if let width = layer.width {
                    let style = StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round)
                    ctx.stroke(layer.path, with: .color(layer.color), style: style)
                } else {
                    ctx.fill(layer.path, with: .color(layer.color))
                }
            }
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityHidden(true)
    }
}
