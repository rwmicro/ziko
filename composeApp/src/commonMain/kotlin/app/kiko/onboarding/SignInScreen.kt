package app.kiko.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.kiko.data.AccountException
import app.kiko.data.AccountService
import app.kiko.data.EmailNotConfirmedException
import app.kiko.data.SignedInUser
import app.kiko.data.describe
import app.kiko.resources.Res
import app.kiko.resources.common_one_moment
import app.kiko.resources.onb_email
import app.kiko.resources.onb_email_placeholder
import app.kiko.resources.onb_password
import app.kiko.resources.pw_forgot
import app.kiko.resources.signin_button
import app.kiko.resources.signin_create
import app.kiko.resources.signin_header
import app.kiko.resources.signin_subtitle
import app.kiko.resources.signin_title
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoScreenTitle
import app.kiko.ui.components.KikoStepHeader
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Connexion « J'ai déjà un compte » : Apple, Google, ou e-mail et mot de passe. */
@Composable
fun SignInScreen(
    account: AccountService,
    onBack: () -> Unit,
    onSignedIn: (SignedInUser) -> Unit,
    onCreateAccount: () -> Unit,
    onNeedsCode: (email: String) -> Unit,
    onForgotPassword: (email: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val ready = email.contains('@') && password.isNotEmpty() && !busy

    Column(Modifier.fillMaxSize().safeDrawingPadding().kikoFormFrame().padding(horizontal = 20.dp, vertical = 12.dp)) {
        KikoStepHeader(current = null, total = 0, onBack = onBack, label = stringResource(Res.string.signin_header))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            KikoScreenTitle(
                stringResource(Res.string.signin_title),
                subtitle = stringResource(Res.string.signin_subtitle),
            )
            SocialButtons(
                account = account,
                busy = busy,
                onBusy = { busy = it },
                onSignedIn = onSignedIn,
                onError = { error = it },
            )
            KikoTextField(
                value = email,
                onValueChange = { email = it.trim() },
                label = stringResource(Res.string.onb_email),
                placeholder = stringResource(Res.string.onb_email_placeholder),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            KikoTextField(
                value = password,
                onValueChange = { password = it.take(72) },
                label = stringResource(Res.string.onb_password),
                password = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            KikoLinkButton(stringResource(Res.string.pw_forgot), { if (!busy) onForgotPassword(email) })
        }
        error?.let {
            Text(
                it,
                style = Kiko.type.captionStrong,
                color = Kiko.colors.error,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        KikoButton(
            stringResource(if (busy) Res.string.common_one_moment else Res.string.signin_button),
            onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        onSignedIn(account.signIn(email, password))
                    } catch (e: EmailNotConfirmedException) {
                        runCatching { account.resendCode(email) }
                        onNeedsCode(email)
                    } catch (e: AccountException) {
                        error = e.describe()
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = ready,
            modifier = Modifier.fillMaxWidth(),
        )
        KikoLinkButton(
            stringResource(Res.string.signin_create),
            { if (!busy) onCreateAccount() },
            Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
        )
    }
}
