@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import app.kiko.data.Partner
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Disponible maintenant : en ligne et réveillé chez lui (8 h – 22 h).
 * Ces personnes passent en tête de la liste Partenaires. Un fuseau inconnu n'écarte personne.
 */
fun Partner.isAvailableNow(now: Instant): Boolean {
    val zone = runCatching { TimeZone.of(timeZone) }.getOrNull()
    return isOnline(now) && (zone == null || now.toLocalDateTime(zone).hour in AWAKE_HOURS)
}
