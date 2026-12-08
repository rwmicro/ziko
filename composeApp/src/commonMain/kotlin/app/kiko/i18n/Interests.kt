package app.kiko.i18n

import androidx.compose.runtime.Composable
import app.kiko.resources.Res
import app.kiko.resources.interest_animals
import app.kiko.resources.interest_art
import app.kiko.resources.interest_badminton
import app.kiko.resources.interest_cinema
import app.kiko.resources.interest_cooking
import app.kiko.resources.interest_ecology
import app.kiko.resources.interest_fashion
import app.kiko.resources.interest_football
import app.kiko.resources.interest_hiking
import app.kiko.resources.interest_music
import app.kiko.resources.interest_photo
import app.kiko.resources.interest_podcasts
import app.kiko.resources.interest_reading
import app.kiko.resources.interest_tech
import app.kiko.resources.interest_theatre
import app.kiko.resources.interest_travel
import app.kiko.resources.interest_video_games
import app.kiko.resources.interest_yoga
import org.jetbrains.compose.resources.stringResource

/**
 * Les centres d'intérêt sont enregistrés en français (« Cinéma ») : c'est leur identifiant,
 * partagé par tous les profils quelle que soit leur langue. Seul l'affichage est traduit.
 */
private val InterestNames = mapOf(
    "Cinéma" to Res.string.interest_cinema,
    "Cuisine" to Res.string.interest_cooking,
    "Voyage" to Res.string.interest_travel,
    "Musique" to Res.string.interest_music,
    "Foot" to Res.string.interest_football,
    "Lecture" to Res.string.interest_reading,
    "Jeux vidéo" to Res.string.interest_video_games,
    "Randonnée" to Res.string.interest_hiking,
    "Photo" to Res.string.interest_photo,
    "Art" to Res.string.interest_art,
    "Tech" to Res.string.interest_tech,
    "Yoga" to Res.string.interest_yoga,
    "Animaux" to Res.string.interest_animals,
    "Théâtre" to Res.string.interest_theatre,
    "Écologie" to Res.string.interest_ecology,
    "Podcasts" to Res.string.interest_podcasts,
    "Mode" to Res.string.interest_fashion,
    "Badminton" to Res.string.interest_badminton,
)

/** Le nom d'un centre d'intérêt dans la langue de l'appareil ; un intérêt inconnu reste tel quel. */
@Composable
fun interestLabel(key: String): String = InterestNames[key]?.let { stringResource(it) } ?: key
