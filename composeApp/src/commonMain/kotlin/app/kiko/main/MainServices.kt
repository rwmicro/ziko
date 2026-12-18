package app.kiko.main

import androidx.compose.runtime.Immutable
import app.kiko.chats.ChatCache
import app.kiko.chats.MemoryChatCache
import app.kiko.data.ChatService
import app.kiko.data.DailyStreakService
import app.kiko.data.DemoChatService
import app.kiko.data.DemoDailyStreakService
import app.kiko.data.DemoFeedService
import app.kiko.data.DemoLearnService
import app.kiko.data.DemoMeService
import app.kiko.data.DemoPartnerService
import app.kiko.data.DemoProfileService
import app.kiko.data.DemoSalonService
import app.kiko.data.FeedService
import app.kiko.data.LearnService
import app.kiko.data.MeService
import app.kiko.data.PartnerService
import app.kiko.data.ProfileService
import app.kiko.data.SalonService
import app.kiko.notifications.DemoNotificationService
import app.kiko.notifications.NotificationService
import app.kiko.plus.DemoSubscriptionService
import app.kiko.plus.PerksService
import app.kiko.plus.StoreNotConnectedSubscriptionService
import app.kiko.plus.SubscriptionService
import app.kiko.salons.DemoSalonMedia
import app.kiko.salons.SalonMedia

/** Regroupe l'ensemble des services nécessaires au fonctionnement de l'écran principal. */
@Immutable
class MainServices(
    val partners: PartnerService,
    val chats: ChatService,
    val notifications: NotificationService,
    val chatCache: ChatCache = MemoryChatCache(),
    val subscriptions: SubscriptionService = StoreNotConnectedSubscriptionService(),
    val perks: PerksService? = null,
    val me: MeService = DemoMeService(),
    val feed: FeedService = DemoFeedService(),
    val learn: LearnService = DemoLearnService(),
    val profile: ProfileService = DemoProfileService(),
    val dailyStreak: DailyStreakService = DemoDailyStreakService(),
    val salons: SalonService = DemoSalonService(),
    val salonMedia: SalonMedia? = DemoSalonMedia(),
) {
    companion object {
        fun demo(): MainServices =
            MainServices(
                partners = DemoPartnerService(),
                chats = DemoChatService(),
                notifications = DemoNotificationService(),
                subscriptions = DemoSubscriptionService(),
            )
    }
}
