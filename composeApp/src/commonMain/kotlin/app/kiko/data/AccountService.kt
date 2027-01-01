package app.kiko.data

import app.kiko.chats.MediaFile
import app.kiko.i18n.UiText
import app.kiko.i18n.load
import app.kiko.i18n.ui
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.common_session_expired
import app.kiko.resources.err_account_closed
import app.kiko.resources.err_account_exists
import app.kiko.resources.err_bad_code
import app.kiko.resources.err_bad_credentials
import app.kiko.resources.err_email_not_confirmed
import app.kiko.resources.err_no_connection
import app.kiko.resources.err_permission_denied
import app.kiko.resources.err_photo_refused
import app.kiko.resources.err_photos_disabled
import app.kiko.resources.err_provider_disabled
import app.kiko.resources.err_rate_limit
import app.kiko.resources.err_sign_in_failed
import app.kiko.resources.err_sign_in_with_failed
import app.kiko.resources.err_token_unverified
import app.kiko.resources.err_too_fast
import app.kiko.resources.err_too_many_exports
import app.kiko.resources.err_unknown
import app.kiko.resources.err_weak_password
import app.kiko.resources.photo_invalid
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Apple
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.IDTokenProvider
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionSource
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.storage.storage
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

/** Ce que l'inscription enregistre à la fin du parcours. */
data class NewProfile(
    val firstName: String,
    val birthDate: LocalDate,
    val city: String,
    val showCity: Boolean,
    val timeZone: String,
    /** Valeur de l'enum SQL `correction_preference` : all, major_only ou none. */
    val correction: String,
    val nativeLanguages: Set<String>,
    val targetLanguage: String,
    /** Niveau CECR dans la langue apprise : A1 à C2. */
    val level: String,
    val interests: List<String>,
) {
    val nativeLanguage: String get() = nativeLanguages.firstOrNull().orEmpty()
}

/** Le compte connecté : son identifiant, et son prénom s'il a déjà un profil. */
data class SignedInUser(
    val id: String,
    val firstName: String?,
    /** Prénom et date de naissance gardés à l'inscription, pour reprendre un parcours interrompu. */
    val pendingFirstName: String?,
    val pendingBirthDate: String?,
)

enum class SignUpOutcome { NeedsCode, SignedIn }

/** Comptes Apple et Google : l'e-mail vient du fournisseur, le prénom et la date de naissance sont demandés ensuite. */
enum class SocialProvider(val label: String) { Apple("Apple"), Google("Google") }

/**
 * Erreur à montrer à la personne. [text] est traduit au moment de l'afficher (voir [describe]) ;
 * [message] garde la clé du texte, pour les journaux.
 */
open class AccountException(val text: UiText, cause: Throwable? = null) : Exception(text.debugKey(), cause) {
    constructor(res: StringResource, cause: Throwable? = null) : this(res.ui(), cause)
    constructor(message: String, cause: Throwable? = null) : this(UiText.Plain(message), cause)
}

private fun UiText.debugKey(): String = when (this) {
    is UiText.Res -> id.key
    is UiText.Plain -> text
}

/** Le texte d'une erreur, traduit dans la langue de l'appareil. */
suspend fun Throwable.describe(): String? = (this as? AccountException)?.text?.load() ?: message

/** Le texte d'une erreur, à traduire au moment de l'afficher. */
fun Throwable.uiText(): UiText? = (this as? AccountException)?.text ?: message?.let { UiText.Plain(it) }

/** Le compte existe mais l'e-mail n'a pas été confirmé : il faut passer par le code. */
class EmailNotConfirmedException(cause: Throwable? = null) :
    AccountException(Res.string.err_email_not_confirmed, cause)

/** Compte et profil, côté serveur : une fonction par façon de se connecter, c'est voulu. */
@Suppress("TooManyFunctions")
interface AccountService {
    /** Attend que la session enregistrée soit chargée ; null si personne n'est connecté. */
    suspend fun restore(): SignedInUser?
    suspend fun signUp(email: String, password: String, firstName: String, birthDate: LocalDate): SignUpOutcome
    suspend fun confirmCode(email: String, code: String)
    suspend fun resendCode(email: String)
    suspend fun signIn(email: String, password: String): SignedInUser
    suspend fun saveProfile(profile: NewProfile)

    /** Oublie la session de l'appareil, même sans réseau : le serveur est prévenu si possible. */
    suspend fun signOut()

    /** Mot de passe oublié : envoie un code à cette adresse, si un compte l'utilise (rien ne le dit sinon). */
    suspend fun sendPasswordResetCode(email: String)

    /** Vérifie le code reçu : il ouvre une session, qui permet ensuite [setNewPassword]. */
    suspend fun confirmPasswordResetCode(email: String, code: String)

    /** Enregistre le nouveau mot de passe, une fois le code vérifié. */
    suspend fun setNewPassword(password: String): SignedInUser

    /** Les connexions Apple et Google activées sur le serveur ; null si on n'a pas pu le savoir (hors ligne). */
    suspend fun socialProviders(): Set<SocialProvider>?

    /** Connexion avec le jeton d'identité rendu par la fenêtre native d'Apple ou de Google. */
    suspend fun signInWithIdToken(provider: SocialProvider, idToken: String, rawNonce: String?): SignedInUser

    /**
     * Ouvre la connexion Apple ou Google dans le navigateur (Android pour Apple, aperçu web).
     * Elle se termine par le lien ziko://login : voir [signedInFromBrowser].
     */
    suspend fun startBrowserSignIn(provider: SocialProvider)

    /** Adresse de la page de connexion du fournisseur, pour une fenêtre de connexion intégrée (iOS). */
    fun browserSignInUrl(provider: SocialProvider): String

    /** Termine une connexion faite dans une fenêtre intégrée, avec le code reçu sur ziko://login. */
    suspend fun completeBrowserSignIn(code: String): SignedInUser

    /** Les connexions terminées par le lien ziko://login, reçu pendant que l'app tournait. */
    fun signedInFromBrowser(): Flow<SignedInUser>

    /** Vrai si le compte connecté utilise « Se connecter avec Apple ». */
    fun usesApple(): Boolean

    /**
     * Supprime le compte et tout ce qui s'y rattache (fonction Edge « delete-account »), puis déconnecte.
     * [exitReason] : la raison choisie avant de partir (record_exit_reason), anonyme.
     * [appleCode] : code rendu par la fenêtre d'Apple, pour révoquer l'autorisation donnée à Ziko.
     */
    suspend fun deleteAccount(exitReason: String? = null, appleCode: String? = null)

    /**
     * Envoie le selfie de vérification (seau privé « selfies ») et ouvre la demande pour l'équipe.
     * À appeler une fois le profil créé : la demande s'y rattache.
     */
    suspend fun submitSelfie(photo: MediaFile, gesture: String)
}

@Suppress("TooManyFunctions")
class SupabaseAccountService(private val client: SupabaseClient) : AccountService {

    override suspend fun restore(): SignedInUser? = guard {
        val status = client.auth.sessionStatus.first { it !is SessionStatus.Initializing }
        if (status is SessionStatus.Authenticated) currentUser() else null
    }

    override suspend fun signUp(
        email: String,
        password: String,
        firstName: String,
        birthDate: LocalDate,
    ): SignUpOutcome = guard {
        client.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("first_name", firstName.trim())
                put("birth_date", birthDate.toString())
            }
        }
        if (client.auth.currentSessionOrNull() != null) SignUpOutcome.SignedIn else SignUpOutcome.NeedsCode
    }

    override suspend fun confirmCode(email: String, code: String): Unit = guard {
        client.auth.verifyEmailOtp(type = OtpType.Email.EMAIL, email = email.trim(), token = code.trim())
    }

    override suspend fun resendCode(email: String): Unit = guard {
        client.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
    }

    override suspend fun signIn(email: String, password: String): SignedInUser = guard {
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        currentUser() ?: throw AccountException(Res.string.err_sign_in_failed)
    }

    override suspend fun saveProfile(profile: NewProfile): Unit = guard {
        val id = client.auth.currentUserOrNull()?.id ?: throw AccountException(Res.string.common_session_expired)
        // Insertion simple : la mise à jour du profil n'est permise que sur certaines colonnes.
        // Si le profil existe déjà (deuxième essai après une coupure), on garde l'existant.
        try {
            client.from("profiles").insert(
                ProfileRow(
                    id = id,
                    firstName = profile.firstName.trim(),
                    birthDate = profile.birthDate.toString(),
                    city = profile.city.trim(),
                    showCity = profile.showCity,
                    timeZone = profile.timeZone,
                    correctionPreference = profile.correction,
                    interests = profile.interests,
                ),
            )
        } catch (e: Exception) {
            val raw = e.message.orEmpty()
            if ("23505" !in raw && "duplicate key" !in raw) throw e
        }
        val languageRows = profile.nativeLanguages.map { lang ->
            LanguageRow(id, lang, isNative = true, level = null)
        } + listOf(
            LanguageRow(id, profile.targetLanguage, isNative = false, level = profile.level),
        )
        client.from("user_languages").upsert(languageRows)
        syncUiLanguage(id)
    }

    /**
     * Range la langue de l'app dans le profil, pour que les notifications arrivent
     * dans la même langue. Sans gravité si ça échoue : le serveur garde la précédente (au départ : français).
     */
    private suspend fun syncUiLanguage(userId: String) {
        runCatching {
            client.from("profiles").update(buildJsonObject { put("ui_language", uiLanguage()) }) {
                filter { eq("id", userId) }
            }
        }
    }

    override suspend fun signOut(): Unit = client.signOutHere()

    override suspend fun sendPasswordResetCode(email: String): Unit = guard {
        client.auth.resetPasswordForEmail(email.trim())
    }

    override suspend fun confirmPasswordResetCode(email: String, code: String): Unit = guard {
        client.auth.verifyEmailOtp(type = OtpType.Email.RECOVERY, email = email.trim(), token = code.trim())
    }

    override suspend fun setNewPassword(password: String): SignedInUser = guard {
        client.auth.updateUser { this.password = password }
        currentUser() ?: throw AccountException(Res.string.err_sign_in_failed)
    }

    private var knownProviders: Set<SocialProvider>? = null

    @OptIn(SupabaseInternal::class)
    @Suppress("TooGenericExceptionCaught") // réseau coupé ou réponse inattendue : même issue, on réessaiera
    override suspend fun socialProviders(): Set<SocialProvider>? = knownProviders ?: try {
        val answer = client.httpClient.request("${client.supabaseHttpUrl}/auth/v1/settings") { method = HttpMethod.Get }
        enabledSocialProviders(answer.bodyAsText()).also { knownProviders = it }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun signInWithIdToken(
        provider: SocialProvider,
        idToken: String,
        rawNonce: String?,
    ): SignedInUser = guard {
        client.auth.signInWith(IDToken) {
            this.provider = provider.toSupabase()
            this.idToken = idToken
            this.nonce = rawNonce
        }
        currentUser() ?: throw AccountException(Res.string.err_sign_in_with_failed.ui(provider.label))
    }

    override suspend fun startBrowserSignIn(provider: SocialProvider): Unit = guard {
        // Adresse de retour par défaut : ziko://login sur mobile, la page elle-même dans l'aperçu web.
        client.auth.signInWith(provider.toSupabase())
    }

    override fun browserSignInUrl(provider: SocialProvider): String = guard {
        client.auth.getOAuthUrl(provider.toSupabase(), redirectUrl = AUTH_CALLBACK_URL)
    }

    override suspend fun completeBrowserSignIn(code: String): SignedInUser = guard {
        client.auth.exchangeCodeForSession(code)
        currentUser() ?: throw AccountException(Res.string.err_sign_in_failed)
    }

    override fun signedInFromBrowser(): Flow<SignedInUser> = client.auth.sessionStatus
        .filter { it is SessionStatus.Authenticated && it.source is SessionSource.External }
        .mapNotNull { runCatching { currentUser() }.getOrNull() }

    override fun usesApple(): Boolean =
        client.auth.currentUserOrNull()?.identities.orEmpty().any { it.provider == Apple.name }

    override suspend fun deleteAccount(exitReason: String?, appleCode: String?): Unit = guard {
        if (client.auth.currentSessionOrNull() == null) throw AccountException(Res.string.common_session_expired)
        // La raison est gardée sans lien avec le compte : un échec ne bloque pas la suppression.
        if (exitReason != null) {
            runCatching { client.postgrest.rpc("record_exit_reason", buildJsonObject { put("p_reason", exitReason) }) }
        }
        if (appleCode == null) {
            client.functions.invoke("delete-account")
        } else {
            client.functions.invoke("delete-account", buildJsonObject { put("apple_code", appleCode) })
        }
        // Le compte n'existe plus côté serveur : on oublie seulement la session gardée sur l'appareil.
        client.signOutHere()
    }

    private suspend fun currentUser(): SignedInUser? {
        val user = client.auth.currentUserOrNull() ?: return null
        val profile = client.from("profiles")
            .select(Columns.list("first_name")) { filter { eq("id", user.id) } }
            .decodeSingleOrNull<ProfileName>()
        if (profile != null) syncUiLanguage(user.id)
        val meta = user.userMetadata
        return SignedInUser(
            id = user.id,
            firstName = profile?.firstName,
            pendingFirstName = meta?.get("first_name")?.jsonPrimitive?.content,
            pendingBirthDate = meta?.get("birth_date")?.jsonPrimitive?.content,
        )
    }

    override suspend fun submitSelfie(photo: MediaFile, gesture: String): Unit = guard {
        val id = client.auth.currentUserOrNull()?.id ?: throw AccountException(Res.string.common_session_expired)
        val path = "$id/${newMessageId()}.${photo.extension}"
        client.storage.from(SELFIE_BUCKET).upload(path, photo.bytes) {
            contentType = ContentType.parse(photo.contentType)
        }
        client.postgrest.rpc(
            "submit_selfie_verification",
            buildJsonObject {
                put("p_path", path)
                put("p_gesture", gesture)
            },
        )
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: AccountException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val raw = e.message.orEmpty().lowercase()
        if ("email not confirmed" in raw || "email_not_confirmed" in raw) throw EmailNotConfirmedException(e)
        throw AccountException(friendlyMessage(e), e)
    }
}

/**
 * Déconnecte cet appareil. supabase-kt garde la session si le serveur est injoignable : on l'efface alors
 * nous-mêmes, sinon le compte se rouvrirait au prochain lancement.
 */
@Suppress("TooGenericExceptionCaught") // réseau coupé, délai dépassé, serveur en panne : même issue
private suspend fun SupabaseClient.signOutHere() {
    try {
        withTimeoutOrNull(SIGN_OUT_TIMEOUT) { auth.signOut(SignOutScope.LOCAL) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // La session est effacée juste après.
    }
    if (auth.currentSessionOrNull() != null) auth.clearSession()
}

private val SIGN_OUT_TIMEOUT = 5.seconds

private fun SocialProvider.toSupabase(): IDTokenProvider = when (this) {
    SocialProvider.Apple -> Apple
    SocialProvider.Google -> Google
}

/** Traduit les erreurs Supabase les plus courantes en phrases claires. */
internal fun friendlyMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "already registered" in raw || "already been registered" in raw || "user_already_exists" in raw ->
            Res.string.err_account_exists.ui()
        "invalid login credentials" in raw || "invalid_credentials" in raw ->
            Res.string.err_bad_credentials.ui()
        "banned" in raw -> Res.string.err_account_closed.ui()
        "message rate limit" in raw -> Res.string.err_too_fast.ui()
        "photos_disabled" in raw -> Res.string.err_photos_disabled.ui()
        "photo_refused" in raw -> Res.string.err_photo_refused.ui()
        "photo_invalid" in raw || "invalid photo path" in raw -> Res.string.photo_invalid.ui()
        "too many exports" in raw -> Res.string.err_too_many_exports.ui()
        "email not confirmed" in raw || "email_not_confirmed" in raw ->
            Res.string.err_email_not_confirmed.ui()
        "provider is not enabled" in raw || "unsupported provider" in raw || "provider_disabled" in raw ->
            Res.string.err_provider_disabled.ui()
        "nonce" in raw || "audience" in raw || "bad_jwt" in raw || "id token" in raw ->
            Res.string.err_token_unverified.ui()
        "token has expired" in raw || "otp_expired" in raw || "invalid otp" in raw ||
            "token" in raw && "invalid" in raw ->
            Res.string.err_bad_code.ui()
        "password" in raw && ("weak" in raw || "at least" in raw || "should be" in raw) ->
            Res.string.err_weak_password.ui()
        "rate limit" in raw || "429" in raw || "over_email_send_rate_limit" in raw ->
            Res.string.err_rate_limit.ui()
        "permission denied" in raw || "42501" in raw ->
            Res.string.err_permission_denied.ui()
        "failed to fetch" in raw || "unable to resolve" in raw || "timeout" in raw || "connect" in raw ->
            Res.string.err_no_connection.ui()
        else -> Res.string.err_unknown.ui(e.message ?: e::class.simpleName.orEmpty())
    }
}

@Serializable
private data class ProfileRow(
    val id: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("birth_date") val birthDate: String,
    val city: String,
    @SerialName("show_city") val showCity: Boolean,
    @SerialName("time_zone") val timeZone: String,
    @SerialName("correction_preference") val correctionPreference: String,
    val interests: List<String>,
)

@Serializable
private data class ProfileName(@SerialName("first_name") val firstName: String)

@Serializable
private data class LanguageRow(
    @SerialName("user_id") val userId: String,
    @SerialName("language_code") val languageCode: String,
    @SerialName("is_native") val isNative: Boolean,
    val level: String?,
)

/** Seau privé des selfies de vérification (supabase/migrations/…_admin.sql) ; effacés dès la décision. */
private const val SELFIE_BUCKET = "selfies"
