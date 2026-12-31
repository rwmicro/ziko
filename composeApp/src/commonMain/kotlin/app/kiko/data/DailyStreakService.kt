package app.kiko.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * La série du jour : une flamme par jour où la personne ouvre l'app (jour local),
 * un gel de série offert tous les [DailyStreak.WEEK] jours.
 */
data class DailyStreak(
    /** Jours d'affilée, aujourd'hui compris. */
    val days: Int,
    val best: Int,
    /** Où on en est dans la semaine en cours, de 1 à 7 ; le 7ᵉ jour donne le cadeau. */
    val weekDay: Int,
    /** Première ouverture du jour : c'est elle qui montre la bannière. */
    val firstOpen: Boolean,
    /** Le 7ᵉ jour vient d'offrir un gel. */
    val rewarded: Boolean = false,
    /** Un jour manqué vient d'être rattrapé par un gel. */
    val savedByFreeze: Boolean = false,
    /** La série qui vient de se casser (0 si rien n'a cassé). */
    val previous: Int = 0,
    /** Gels gagnés pas encore utilisés. */
    val freezes: Int = 0,
    val rewards: Int = 0,
) {
    /** Repartie à 1 après une vraie série. */
    val restarted: Boolean get() = firstOpen && days == 1 && previous > 1

    companion object {
        const val WEEK = 7

        /** Gels gagnés gardés au plus ; au-delà, le 7ᵉ jour n'en ajoute pas (voir `open_today`). */
        const val MAX_FREEZES = 5
    }
}

interface DailyStreakService {
    /** À chaque ouverture : la première du jour ajoute une flamme. Null sans réseau ou sans session. */
    suspend fun openToday(): DailyStreak?
}

class SupabaseDailyStreakService(private val client: SupabaseClient) : DailyStreakService {
    override suspend fun openToday(): DailyStreak? {
        if (client.auth.currentUserOrNull() == null) return null
        return try {
            client.postgrest.rpc("open_today").decodeList<StreakRow>().firstOrNull()?.toStreak()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // La série est un bonus : sans elle, l'app s'ouvre comme d'habitude.
            null
        }
    }
}

/** La démo : Martin ouvre l'app pour son 7ᵉ jour d'affilée, pour montrer le cadeau. */
class DemoDailyStreakService : DailyStreakService {
    private var opened = false

    override suspend fun openToday(): DailyStreak {
        delay(150.milliseconds)
        val first = !opened
        opened = true
        return DailyStreak(
            days = DEMO_DAYS,
            best = DEMO_DAYS,
            weekDay = (DEMO_DAYS - 1) % DailyStreak.WEEK + 1,
            firstOpen = first,
            rewarded = first,
            freezes = 2,
            rewards = 2,
        )
    }

    private companion object {
        const val DEMO_DAYS = 14
    }
}

@Serializable
private data class StreakRow(
    @SerialName("streak_days") val days: Int,
    @SerialName("best_days") val best: Int,
    @SerialName("week_day") val weekDay: Int,
    @SerialName("first_open") val firstOpen: Boolean,
    val rewarded: Boolean = false,
    @SerialName("saved_by_freeze") val savedByFreeze: Boolean = false,
    @SerialName("previous_days") val previous: Int = 0,
    val freezes: Int = 0,
    @SerialName("rewards_total") val rewards: Int = 0,
) {
    fun toStreak() = DailyStreak(days, best, weekDay, firstOpen, rewarded, savedByFreeze, previous, freezes, rewards)
}
