@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalUnsignedTypes::class)

package app.kiko.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.kiko.data.AccountException
import app.kiko.data.AccountService
import app.kiko.data.AUTH_CALLBACK_SCHEME
import app.kiko.data.SignedInUser
import app.kiko.data.SocialProvider
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_cannot_open_sign_in
import app.kiko.resources.err_no_id_token
import app.kiko.resources.err_provider_refused
import app.kiko.resources.err_sign_in_with_failed
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AuthenticationServices.ASAuthorization
import platform.AuthenticationServices.ASAuthorizationAppleIDCredential
import platform.AuthenticationServices.ASAuthorizationAppleIDProvider
import platform.AuthenticationServices.ASAuthorizationController
import platform.AuthenticationServices.ASAuthorizationControllerDelegateProtocol
import platform.AuthenticationServices.ASAuthorizationControllerPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASAuthorizationScopeEmail
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.UIKit.UIApplication
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
actual fun rememberSocialSignIn(account: AccountService): SocialSignIn = remember(account) { IosSocialSignIn(account) }

private class IosSocialSignIn(private val account: AccountService) : SocialSignIn {
    // AuthenticationServices ne garde que des références faibles : on les tient le temps de la connexion.
    private var appleController: ASAuthorizationController? = null
    private var appleDelegate: AppleDelegate? = null
    private var webSession: ASWebAuthenticationSession? = null
    private val webAnchor = WebAnchor()

    override suspend fun signIn(provider: SocialProvider): SignedInUser? = when (provider) {
        SocialProvider.Apple -> apple()
        SocialProvider.Google -> inAppBrowser(provider)
    }

    /** Fenêtre « Se connecter avec Apple » : seul l'e-mail est demandé, pas le nom. */
    private suspend fun apple(): SignedInUser? {
        val rawNonce = randomNonce()
        val credential = appleCredential(rawNonce) ?: return null
        val idToken = credential.identityToken?.utf8() ?: throw AccountException(Res.string.err_no_id_token.ui("Apple"))
        return account.signInWithIdToken(SocialProvider.Apple, idToken, rawNonce)
    }

    override suspend fun appleRevocation(): AppleRevocation = try {
        val credential = appleCredential(randomNonce())
        val code = credential?.authorizationCode?.utf8()
        when {
            credential == null -> AppleRevocation.Cancelled
            code == null -> AppleRevocation.Unavailable
            else -> AppleRevocation.Code(code)
        }
    } catch (@Suppress("SwallowedException") e: AccountException) {
        AppleRevocation.Unavailable // Une panne chez Apple n'empêche pas de supprimer son compte.
    }

    /** La réponse d'Apple ; null si la personne a fermé la fenêtre. */
    private suspend fun appleCredential(rawNonce: String): ASAuthorizationAppleIDCredential? =
        suspendCancellableCoroutine { cont ->
            val request = ASAuthorizationAppleIDProvider().createRequest().apply {
                requestedScopes = listOf(ASAuthorizationScopeEmail)
                nonce = sha256Hex(rawNonce)
            }
            val delegate = AppleDelegate { result ->
                appleController = null
                appleDelegate = null
                if (cont.isActive) cont.resumeWith(result)
            }
            val controller = ASAuthorizationController(listOf(request))
            controller.delegate = delegate
            controller.presentationContextProvider = delegate
            appleDelegate = delegate
            appleController = controller
            controller.performRequests()
        }

    /** Page de connexion du fournisseur dans une fenêtre intégrée, qui se ferme sur ziko://login?code=… */
    private suspend fun inAppBrowser(provider: SocialProvider): SignedInUser? {
        val url = NSURL(string = account.browserSignInUrl(provider))
        val callback = suspendCancellableCoroutine<NSURL?> { cont ->
            val onDone = { callbackUrl: NSURL?, error: NSError? ->
                webSession = null
                if (cont.isActive) {
                    when {
                        callbackUrl != null -> cont.resume(callbackUrl)
                        // ASWebAuthenticationSessionErrorCodeCanceledLogin (1) : la personne a fermé la fenêtre.
                        error == null || error.code == 1L -> cont.resume(null)
                        else -> cont.resumeWithException(AccountException(failed(provider)))
                    }
                }
            }
            val session = ASWebAuthenticationSession(url, AUTH_CALLBACK_SCHEME, onDone)
            session.presentationContextProvider = webAnchor
            webSession = session
            cont.invokeOnCancellation { session.cancel() }
            if (!session.start()) {
                webSession = null
                cont.resumeWithException(AccountException(Res.string.err_cannot_open_sign_in.ui(provider.label)))
            }
        } ?: return null
        val params = NSURLComponents(callback, false).queryItems.orEmpty()
            .mapNotNull { it as? NSURLQueryItem }
            .associate { it.name to it.value }
        params["error_description"]?.let {
            throw AccountException(Res.string.err_provider_refused.ui(provider.label, it))
        }
        val code = params["code"] ?: throw AccountException(failed(provider))
        return account.completeBrowserSignIn(code)
    }
}

private fun failed(provider: SocialProvider): UiText = Res.string.err_sign_in_with_failed.ui(provider.label)

private class AppleDelegate(
    private val onResult: (Result<ASAuthorizationAppleIDCredential?>) -> Unit,
) : NSObject(),
    ASAuthorizationControllerDelegateProtocol,
    ASAuthorizationControllerPresentationContextProvidingProtocol {

    override fun authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithAuthorization: ASAuthorization,
    ) {
        val credential = didCompleteWithAuthorization.credential as? ASAuthorizationAppleIDCredential
        onResult(
            if (credential != null) Result.success(credential)
            else Result.failure(AccountException(Res.string.err_no_id_token.ui("Apple"))),
        )
    }

    override fun authorizationController(controller: ASAuthorizationController, didCompleteWithError: NSError) {
        // ASAuthorizationErrorCanceled (1001) : la personne a fermé la fenêtre.
        onResult(
            if (didCompleteWithError.code == 1001L) Result.success(null)
            else Result.failure(AccountException(Res.string.err_sign_in_with_failed.ui("Apple"))),
        )
    }

    override fun presentationAnchorForAuthorizationController(
        controller: ASAuthorizationController,
    ): ASPresentationAnchor = keyWindow()
}

private fun NSData.utf8(): String? = NSString.create(data = this, encoding = NSUTF8StringEncoding)?.toString()

private class WebAnchor : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(
        session: ASWebAuthenticationSession,
    ): ASPresentationAnchor = keyWindow()
}

private fun keyWindow(): UIWindow? = UIApplication.sharedApplication.connectedScenes
    .mapNotNull { it as? UIWindowScene }
    .flatMap { scene -> scene.windows.mapNotNull { it as? UIWindow } }
    .let { windows -> windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull() }

/** Nonce à usage unique : Apple l'inscrit (haché) dans le jeton, Supabase vérifie qu'il correspond. */
private fun randomNonce(): String = NSUUID().UUIDString + NSUUID().UUIDString

private fun sha256Hex(value: String): String {
    val data = value.encodeToByteArray()
    val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
    data.usePinned { input ->
        digest.usePinned { output ->
            CC_SHA256(input.addressOf(0), data.size.convert(), output.addressOf(0))
        }
    }
    return digest.joinToString("") { it.toString(16).padStart(2, '0') }
}
