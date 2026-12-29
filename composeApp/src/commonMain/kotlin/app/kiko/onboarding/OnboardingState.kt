package app.kiko.onboarding

import app.kiko.CefrLevel
import app.kiko.Languages
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.correction_all
import app.kiko.resources.correction_all_detail
import app.kiko.resources.correction_major
import app.kiko.resources.correction_major_detail
import app.kiko.resources.correction_none
import app.kiko.resources.correction_none_detail
import app.kiko.resources.err_accept_terms
import app.kiko.resources.err_birth_date
import app.kiko.resources.err_email
import app.kiko.resources.err_first_name
import app.kiko.resources.err_password_length
import app.kiko.resources.err_password_mix
import app.kiko.resources.err_too_young
import kotlinx.datetime.LocalDate
import kotlinx.datetime.yearsUntil
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.jetbrains.compose.resources.StringResource

enum class CorrectionPreference(val label: StringResource, val detail: StringResource, val sqlValue: String) {
    All(Res.string.correction_all, Res.string.correction_all_detail, "all"),
    MajorOnly(Res.string.correction_major, Res.string.correction_major_detail, "major_only"),
    None(Res.string.correction_none, Res.string.correction_none_detail, "none"),
}

/**
 * Centres d'intérêt proposés à l'inscription (au moins 3 à choisir),
 * enregistrés en français (voir i18n/Interests.kt).
 */
val InterestChoices: List<String> = listOf(
    "Cinéma", "Cuisine", "Voyage", "Musique", "Foot", "Lecture",
    "Jeux vidéo", "Randonnée", "Photo", "Art", "Tech", "Yoga",
    "Animaux", "Théâtre", "Écologie", "Podcasts", "Mode", "Badminton",
)

/** Ceux que l'équipe propose, sinon ceux de l'app : il en faut assez pour pouvoir choisir. */
fun interestChoices(fromTeam: List<String>): List<String> =
    fromTeam.takeIf { it.size >= MinInterests } ?: InterestChoices

const val MinInterests = 3
const val MinimumAge = 18
/** Comme le serveur (minimum_password_length dans supabase/config.toml). */
const val MIN_PASSWORD_LENGTH = 10

/**
 * Étapes du parcours, dans l'ordre des maquettes.
 * Identity ne sert qu'aux comptes Apple et Google : ils arrivent sans prénom ni date de naissance.
 */
enum class OnboardingStep(val number: Int?) {
    Account(
        1,
    ), EmailCode(
        null,
    ), Identity(1), Selfie(null), NativeLanguage(2), TargetLanguage(3), Level(4), City(5), Interests(6), Done(null);

    companion object {
        const val COUNTED_STEPS = 6
    }
}

/** Réponses du parcours. Gardées si le système ferme l'app, sauf le mot de passe et le code. */
@Serializable
data class OnboardingState(
    val step: OnboardingStep = OnboardingStep.Account,
    val firstName: String = "",
    val birthDay: String = "",
    val birthMonth: String = "",
    val birthYear: String = "",
    val email: String = "",
    @Transient val password: String = "",
    val acceptedTerms: Boolean = false,
    /** Code de confirmation reçu par e-mail. */
    @Transient val code: String = "",
    /** Le compte existe et la session est ouverte : on ne revient plus aux étapes de compte. */
    val accountCreated: Boolean = false,
    /**
     * Le compte n'a gardé ni prénom ni date de naissance (compte Apple ou Google) :
     * on les demande à l'étape Identity.
     */
    val asksIdentity: Boolean = false,
    val nativeLanguages: Set<String> = emptySet(),
    val targetLanguage: String? = null,
    val level: CefrLevel = CefrLevel.A2,
    val correction: CorrectionPreference = CorrectionPreference.MajorOnly,
    val city: String = "",
    val showCity: Boolean = true,
    val interests: Set<String> = emptySet(),
) {
    /** Rétrocompatibilité : première langue natale. */
    val nativeLanguage: String? get() = nativeLanguages.firstOrNull()
}

/** Date de naissance saisie, ou null si elle est incomplète ou n'existe pas (31 février…). */
fun OnboardingState.birthDate(): LocalDate? {
    val d = birthDay.toIntOrNull() ?: return null
    val m = birthMonth.toIntOrNull() ?: return null
    val y = birthYear.toIntOrNull() ?: return null
    if (birthYear.length != 4) return null
    return runCatching { LocalDate(y, m, d) }.getOrNull()
}

fun ageOn(birth: LocalDate, today: LocalDate): Int = birth.yearsUntil(today)

private val EmailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")

/** Message à afficher sous le formulaire de compte, ou null s'il est valide. */
fun OnboardingState.accountProblem(today: LocalDate): UiText? {
    if (firstName.isBlank()) return Res.string.err_first_name.ui()
    val birth = birthDate() ?: return Res.string.err_birth_date.ui()
    if (ageOn(birth, today) < MinimumAge) return Res.string.err_too_young.ui()
    if (!EmailPattern.matches(email.trim())) return Res.string.err_email.ui()
    passwordProblem(password)?.let { return it }
    if (!acceptedTerms) return Res.string.err_accept_terms.ui()
    return null
}

/** Étape Identity (comptes Apple et Google) : prénom, âge et conditions, sans e-mail ni mot de passe. */
fun OnboardingState.identityProblem(today: LocalDate): UiText? {
    val birth = birthDate()
    return when {
        firstName.isBlank() -> Res.string.err_first_name.ui()
        birth == null -> Res.string.err_birth_date.ui()
        ageOn(birth, today) < MinimumAge -> Res.string.err_too_young.ui()
        !acceptedTerms -> Res.string.err_accept_terms.ui()
        else -> null
    }
}

/** Une minuscule, une majuscule et un chiffre, sans accent : la règle lower_upper_letters_digits du serveur. */
fun passwordHasMix(password: String): Boolean =
    password.any { it in 'a'..'z' } && password.any { it in 'A'..'Z' } && password.any { it in '0'..'9' }

/** Message sur le mot de passe, ou null s'il convient (mêmes règles que le serveur). */
fun passwordProblem(password: String): UiText? = when {
    password.length < MIN_PASSWORD_LENGTH -> Res.string.err_password_length.ui(MIN_PASSWORD_LENGTH)
    !passwordHasMix(password) -> Res.string.err_password_mix.ui()
    else -> null
}

/** Le code reçu par e-mail : 6 à 8 chiffres selon le réglage du projet Supabase. */
fun OnboardingState.codeIsComplete(): Boolean = code.length in 6..8 && code.all { it.isDigit() }

fun OnboardingState.canContinue(today: LocalDate): Boolean = when (step) {
    OnboardingStep.Account -> accountProblem(today) == null
    OnboardingStep.EmailCode -> codeIsComplete()
    OnboardingStep.Identity -> identityProblem(today) == null
    OnboardingStep.Selfie -> true
    OnboardingStep.NativeLanguage -> nativeLanguages.isNotEmpty()
    OnboardingStep.TargetLanguage -> targetLanguage != null && targetLanguage !in nativeLanguages
    OnboardingStep.Level -> true
    OnboardingStep.City -> city.isNotBlank()
    OnboardingStep.Interests -> interests.size >= MinInterests
    OnboardingStep.Done -> false
}

fun OnboardingState.next(): OnboardingState {
    val all = OnboardingStep.entries
    val following = all.getOrNull(step.ordinal + 1) ?: return this
    // Les comptes par e-mail ont donné prénom et date de naissance dès le formulaire de compte.
    val nextStep = if (following == OnboardingStep.Identity && !asksIdentity) OnboardingStep.Selfie else following
    // En bêta, une seule paire : la langue à apprendre est l'autre langue de la paire.
    val withTarget = if (nextStep == OnboardingStep.TargetLanguage && targetLanguage == null) {
        copy(targetLanguage = Languages.beta.firstOrNull { it.code !in nativeLanguages }?.code)
    } else this
    return withTarget.copy(step = nextStep)
}

fun OnboardingState.back(): OnboardingState {
    val before = OnboardingStep.entries.getOrNull(step.ordinal - 1) ?: return this
    val previous = if (before == OnboardingStep.Identity && !asksIdentity) OnboardingStep.EmailCode else before
    if (accountCreated && previous.ordinal <= OnboardingStep.EmailCode.ordinal) return this
    // Depuis le code, on revient au formulaire (pour corriger l'e-mail), sans repasser par le code.
    return copy(step = previous, code = "")
}

/** Ce que l'inscription enregistre, ou null s'il manque encore une réponse. */
fun OnboardingState.toNewProfile(timeZone: String): app.kiko.data.NewProfile? {
    val birth = birthDate() ?: return null
    if (nativeLanguages.isEmpty()) return null
    val target = targetLanguage ?: return null
    return app.kiko.data.NewProfile(
        firstName = firstName.trim(),
        birthDate = birth,
        city = city.trim(),
        showCity = showCity,
        timeZone = timeZone,
        correction = correction.sqlValue,
        nativeLanguages = nativeLanguages,
        targetLanguage = target,
        level = level.name,
        interests = interests.sorted(),
    )
}

fun OnboardingState.toggleInterest(interest: String): OnboardingState =
    copy(interests = if (interest in interests) interests - interest else interests + interest)

/**
 * Reprend un parcours interrompu après la création du compte : prénom et date de naissance
 * viennent de ce que le compte a gardé à l'inscription, la suite repart du selfie.
 * Un compte Apple ou Google n'a rien gardé : il passe d'abord par l'étape Identity.
 */
fun OnboardingState.resumeFor(user: app.kiko.data.SignedInUser): OnboardingState {
    val parts = user.pendingBirthDate?.split("-").orEmpty()
    val (
        y,
        m,
        d,
    ) = if (parts.size == 3) Triple(parts[0], parts[1], parts[2]) else Triple(birthYear, birthMonth, birthDay)
    val knowsName = firstName.isNotBlank() || user.pendingFirstName != null
    val knowsIdentity = knowsName && (parts.size == 3 || birthDate() != null)
    return copy(
        step = if (knowsIdentity) OnboardingStep.Selfie else OnboardingStep.Identity,
        asksIdentity = asksIdentity || !knowsIdentity,
        accountCreated = true,
        password = "",
        code = "",
        firstName = firstName.ifBlank { user.pendingFirstName.orEmpty() },
        birthYear = birthYear.ifBlank { y },
        birthMonth = birthMonth.ifBlank { m },
        birthDay = birthDay.ifBlank { d },
    )
}
