package app.kiko.main

import androidx.compose.runtime.Immutable
import app.kiko.chats.ChatCache
import app.kiko.chats.MemoryChatCache
import app.kiko.data.BookmarkService
import app.kiko.data.ChatService
import app.kiko.data.DailyStreakService
import app.kiko.data.DemoBookmarkService
import app.kiko.data.DemoChatService
import app.kiko.data.DemoDailyStreakService
import app.kiko.data.DemoFeedService
import app.kiko.data.DemoFeedbackService
import app.kiko.data.DemoHelpService
import app.kiko.data.DemoLearnService
import app.kiko.data.DemoMeService
import app.kiko.data.DemoPartnerService
import app.kiko.data.DemoProfileService
import app.kiko.data.DemoSalonService
import app.kiko.data.FeedService
import app.kiko.data.FeedbackService
import app.kiko.data.HelpService
import app.kiko.data.LearnService
import app.kiko.data.MeService
import app.kiko.data.PartnerService
import app.kiko.data.ProfileService
import app.kiko.data.SalonService
import app.kiko.data.SupabaseBookmarkService
import app.kiko.data.SupabaseChatService
import app.kiko.data.SupabaseDailyStreakService
import app.kiko.data.SupabaseFeedService
import app.kiko.data.SupabaseFeedbackService
import app.kiko.data.SupabaseHelpService
import app.kiko.data.SupabaseLearnService
import app.kiko.data.SupabaseMeService
import app.kiko.data.SupabasePartnerService
import app.kiko.data.SupabaseProfileService
import app.kiko.data.SupabaseSalonService
import app.kiko.notifications.DemoNotificationService
import app.kiko.notifications.NotificationService
import app.kiko.notifications.SupabaseNotificationService
import app.kiko.plus.DemoSubscriptionService
import app.kiko.plus.PerksService
import app.kiko.plus.SubscriptionService
import app.kiko.plus.SupabasePerksService
import app.kiko.salons.DemoSalonMedia
import app.kiko.salons.SalonMedia
import app.kiko.salons.Salons
import io.github.jan.supabase.SupabaseClient

/**
 * Les services de l'écran principal. Aucun n'a de valeur par défaut : un oubli ne doit pas montrer des
 * données d'exemple à une personne connectée. Deux jeux seulement : [supabase] et [demo].
 */
@Immutable
@Suppress("LongParameterList") // Une ligne par service, sans défaut : c'est voulu (voir ci-dessus).
class MainServices(
    val partners: PartnerService,
    val chats: ChatService,
    val notifications: NotificationService,
    /** Ce que l'appareil garde des discussions ; la démo reste en mémoire. */
    val chatCache: ChatCache,
    /** Ziko Plus : le magasin de la plateforme quand il est branché. */
    val subscriptions: SubscriptionService,
    /** Gels de série et mode voyage, tenus par le serveur ; null : la démo, en mémoire. */
    val perks: PerksService?,
    val me: MeService,
    val feed: FeedService,
    val learn: LearnService,
    val bookmarks: BookmarkService,
    val profile: ProfileService,
    val dailyStreak: DailyStreakService,
    val salons: SalonService,
    /** Le son des salons (LiveKit) ; null : la salle sans le son. */
    val salonMedia: SalonMedia?,
    val feedback: FeedbackService,
    val help: HelpService,
) {
    companion object {
        /** Une personne connectée. */
        fun supabase(
            client: SupabaseClient,
            chatCache: ChatCache,
            subscriptions: SubscriptionService,
        ): MainServices =
            MainServices(
                partners = SupabasePartnerService(client),
                chats = SupabaseChatService(client),
                notifications = SupabaseNotificationService(client),
                chatCache = chatCache,
                subscriptions = subscriptions,
                perks = SupabasePerksService(client),
                me = SupabaseMeService(client),
                feed = SupabaseFeedService(client),
                learn = SupabaseLearnService(client),
                bookmarks = SupabaseBookmarkService(client),
                profile = SupabaseProfileService(client),
                dailyStreak = SupabaseDailyStreakService(client),
                salons = SupabaseSalonService(client),
                salonMedia = Salons.media,
                feedback = SupabaseFeedbackService(client),
                help = SupabaseHelpService(client),
            )

        /** L'app avec des partenaires d'exemple, sans compte ni serveur. */
        fun demo(): MainServices {
            val feed = DemoFeedService()
            val learn = DemoLearnService()
            return MainServices(
                partners = DemoPartnerService(),
                chats = DemoChatService(),
                notifications = DemoNotificationService(),
                chatCache = MemoryChatCache(),
                subscriptions = DemoSubscriptionService(),
                perks = null,
                me = DemoMeService(),
                feed = feed,
                learn = learn,
                bookmarks = DemoBookmarkService(feed, learn),
                profile = DemoProfileService(),
                dailyStreak = DemoDailyStreakService(),
                salons = DemoSalonService(),
                salonMedia = DemoSalonMedia(),
                feedback = DemoFeedbackService(),
                help = DemoHelpService(),
            )
        }
    }
}
