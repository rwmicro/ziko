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

/// La tête de la mascotte, dessinée dans un carré de 120 (l'ancien dessin, vert : l'app utilise LezoPoses.kt).
/// Sur l'écran verrouillé, iOS la rend d'une seule teinte : les formes restent lisibles en gris.
struct MascotHead: View {
    var mood: KikoMood

    private static let skin = Color(red: 0.620, green: 0.722, blue: 0.290)
    private static let skinDark = Color(red: 0.435, green: 0.541, blue: 0.173)
    private static let ink = KikoColor.ink
    private static let drop = Color(red: 0.427, green: 0.741, blue: 0.933)
    private static let cheek = Color(red: 1.0, green: 0.561, blue: 0.478)

    var body: some View {
        Canvas { ctx, size in
            ctx.scaleBy(x: size.width / 120, y: size.height / 120)
            func disc(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat, _ c: Color, _ a: Double = 1) {
                ctx.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)), with: .color(c.opacity(a)))
            }
            func oval(_ rect: CGRect, _ c: Color) { ctx.fill(Path(ellipseIn: rect), with: .color(c)) }
            func curve(_ a: CGPoint, _ ctrl: CGPoint, _ b: CGPoint, _ w: CGFloat = 3, _ c: Color = MascotHead.ink) {
                var p = Path(); p.move(to: a); p.addQuadCurve(to: b, control: ctrl)
                ctx.stroke(p, with: .color(c), style: StrokeStyle(lineWidth: w, lineCap: .round, lineJoin: .round))
            }
            func line(_ pts: [CGPoint], _ w: CGFloat = 3) {
                var p = Path(); p.addLines(pts)
                ctx.stroke(p, with: .color(MascotHead.ink), style: StrokeStyle(lineWidth: w, lineCap: .round, lineJoin: .round))
            }
            func sweat(_ x: CGFloat, _ y: CGFloat) {
                var p = Path(); p.move(to: CGPoint(x: x, y: y))
                p.addQuadCurve(to: CGPoint(x: x, y: y + 13), control: CGPoint(x: x + 8, y: y + 10))
                p.addQuadCurve(to: CGPoint(x: x, y: y), control: CGPoint(x: x - 8, y: y + 10))
                ctx.fill(p, with: .color(MascotHead.drop))
            }
            func eyes(white: CGFloat = 9.5, pupil: CGFloat = 6.5, look: CGFloat = 1) {
                disc(27, 44, white, .white); disc(93, 44, white, .white)
                disc(29, 44 + look, pupil, MascotHead.ink); disc(91, 44 + look, pupil, MascotHead.ink)
                disc(31, 42.5 + look, pupil / 3, .white); disc(93, 42.5 + look, pupil / 3, .white)
            }
            // Le corps et la tête.
            oval(CGRect(x: 43, y: 70, width: 34, height: 40), MascotHead.skin)
            oval(CGRect(x: 51, y: 82, width: 18, height: 24), Color(red: 0.957, green: 0.937, blue: 0.796))
            oval(CGRect(x: 18, y: 22, width: 84, height: 52), MascotHead.skin)
            disc(27, 44, 13, MascotHead.skin); disc(93, 44, 13, MascotHead.skin)
            for (x, y) in [(20.0, 92.0), (27.0, 90.0), (100.0, 92.0), (93.0, 90.0)] { disc(x, y, 3.2, MascotHead.skin) }
            disc(60, 30, 3, MascotHead.skinDark)
            disc(34, 62, 6, MascotHead.cheek, 0.35); disc(86, 62, 6, MascotHead.cheek, 0.35)
            // Le visage, selon l'humeur.
            switch mood {
            case .happy:
                eyes(); curve(CGPoint(x: 44, y: 58), CGPoint(x: 60, y: 68), CGPoint(x: 76, y: 58))
            case .hello:
                disc(27, 44, 9.5, .white); disc(29, 45, 6.5, MascotHead.ink)
                curve(CGPoint(x: 85, y: 46), CGPoint(x: 93, y: 36), CGPoint(x: 101, y: 46), 3.6)
                curve(CGPoint(x: 42, y: 57), CGPoint(x: 60, y: 70), CGPoint(x: 78, y: 57))
            case .party:
                curve(CGPoint(x: 19, y: 46), CGPoint(x: 27, y: 36), CGPoint(x: 35, y: 46), 3.6)
                curve(CGPoint(x: 85, y: 46), CGPoint(x: 93, y: 36), CGPoint(x: 101, y: 46), 3.6)
                var mouth = Path(); mouth.move(to: CGPoint(x: 44, y: 55)); mouth.addLine(to: CGPoint(x: 76, y: 55))
                mouth.addQuadCurve(to: CGPoint(x: 44, y: 55), control: CGPoint(x: 60, y: 76))
                ctx.fill(mouth, with: .color(MascotHead.ink))
            case .worried:
                eyes(look: -1.5)
                line([CGPoint(x: 18, y: 30), CGPoint(x: 33, y: 26)]); line([CGPoint(x: 102, y: 30), CGPoint(x: 87, y: 26)])
                line([CGPoint(x: 46, y: 63), CGPoint(x: 52, y: 60), CGPoint(x: 58, y: 63), CGPoint(x: 64, y: 60), CGPoint(x: 70, y: 63), CGPoint(x: 74, y: 61)])
                sweat(106, 20)
            case .panic:
                eyes(white: 11, pupil: 3.4, look: 0)
                line([CGPoint(x: 16, y: 27), CGPoint(x: 32, y: 30)], 3.4); line([CGPoint(x: 104, y: 27), CGPoint(x: 88, y: 30)], 3.4)
                disc(60, 63, 7.5, MascotHead.ink); disc(60, 66, 3.5, MascotHead.cheek)
                sweat(106, 18); sweat(10, 22)
            case .sad:
                eyes(look: 3)
                line([CGPoint(x: 19, y: 33), CGPoint(x: 33, y: 27)]); line([CGPoint(x: 101, y: 33), CGPoint(x: 87, y: 27)])
                curve(CGPoint(x: 47, y: 66), CGPoint(x: 60, y: 57), CGPoint(x: 73, y: 66))
                sweat(24, 56)
            case .sulk:
                eyes(look: 2)
                var lids = Path()
                lids.addArc(center: CGPoint(x: 27, y: 45), radius: 10.5, startAngle: .degrees(180), endAngle: .degrees(0), clockwise: false)
                lids.addArc(center: CGPoint(x: 93, y: 45), radius: 10.5, startAngle: .degrees(180), endAngle: .degrees(0), clockwise: false)
                ctx.fill(lids, with: .color(MascotHead.skin))
                line([CGPoint(x: 17, y: 45), CGPoint(x: 38, y: 45)]); line([CGPoint(x: 82, y: 45), CGPoint(x: 103, y: 45)])
                curve(CGPoint(x: 52, y: 63), CGPoint(x: 61, y: 60), CGPoint(x: 69, y: 64))
                disc(34, 62, 6, MascotHead.cheek, 0.6); disc(86, 62, 6, MascotHead.cheek, 0.6)
            case .sleep:
                curve(CGPoint(x: 19, y: 43), CGPoint(x: 27, y: 51), CGPoint(x: 35, y: 43), 3.4)
                curve(CGPoint(x: 85, y: 43), CGPoint(x: 93, y: 51), CGPoint(x: 101, y: 43), 3.4)
                curve(CGPoint(x: 55, y: 60), CGPoint(x: 60, y: 64), CGPoint(x: 65, y: 60))
                line([CGPoint(x: 98, y: 8), CGPoint(x: 107, y: 8), CGPoint(x: 98, y: 18), CGPoint(x: 107, y: 18)], 2.6)
            }
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityHidden(true)
    }
}
