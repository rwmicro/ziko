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
import app.kiko.data.AccountService
import app.kiko.data.SignedInUser
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.common_one_moment
import app.kiko.resources.onb_code_label
import app.kiko.resources.onb_email
import app.kiko.resources.onb_email_placeholder
import app.kiko.resources.onb_resend_code
import app.kiko.resources.pw_forgot
import app.kiko.resources.pw_new
import app.kiko.resources.pw_reset_ask
import app.kiko.resources.pw_reset_save
import app.kiko.resources.pw_reset_send
import app.kiko.resources.pw_reset_sent
import app.kiko.resources.pw_reset_title
import app.kiko.resources.pw_rule_length
import app.kiko.resources.pw_rule_mix
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoScreenTitle
import app.kiko.ui.components.KikoStepHeader
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.guarded
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** « Mot de passe oublié ? » : l'e-mail, puis le code reçu avec le nouveau mot de passe. */
@Composable
@Suppress("CyclomaticComplexMethod") // Un formulaire à deux étapes : des conditions d'affichage, pas de logique.
fun ResetPasswordScreen(
    account: AccountService,
    initialEmail: String,
    onBack: () -> Unit,
    onSignedIn: (SignedInUser) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(initialEmail) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    // Un code ne sert qu'une fois : après un échec du mot de passe seul, on ne le revérifie pas.
    var codeAccepted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }

    val codeReady = codeAccepted || code.length >= MIN_CODE_LENGTH
    val ready = !busy && if (sent) codeReady && passwordProblem(password) == null else email.contains('@')

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                guarded({ error = it }) { block() }
            } finally {
                busy = false
            }
        }
    }

    suspend fun ask() {
        account.sendPasswordResetCode(email)
        sent = true
    }

    suspend fun save() {
        if (!codeAccepted) {
            account.confirmPasswordResetCode(email, code)
            codeAccepted = true
        }
        onSignedIn(account.setNewPassword(password))
    }

    val leave: () -> Unit = {
        // Le code a ouvert une session : partir sans choisir de mot de passe la referme.
        if (codeAccepted) run { account.signOut(); onBack() } else onBack()
    }
    KikoBackHandler(onBack = leave)

    Column(Modifier.fillMaxSize().safeDrawingPadding().kikoFormFrame().padding(horizontal = 20.dp, vertical = 12.dp)) {
        KikoStepHeader(current = null, total = 0, onBack = leave, label = stringResource(Res.string.pw_forgot))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            KikoScreenTitle(
                stringResource(Res.string.pw_reset_title),
                subtitle = if (sent) {
                    stringResource(Res.string.pw_reset_sent, email)
                } else {
                    stringResource(Res.string.pw_reset_ask)
                },
            )
            if (!sent) {
                KikoTextField(
                    value = email,
                    onValueChange = { email = it.trim() },
                    label = stringResource(Res.string.onb_email),
                    placeholder = stringResource(Res.string.onb_email_placeholder),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                CodeAndPassword(
                    code = code.takeUnless { codeAccepted },
                    onCode = { code = it },
                    password = password,
                    onPassword = { password = it },
                )
            }
        }
        error?.let { KikoErrorText(it.text()) }
        KikoButton(
            stringResource(
                when {
                    busy -> Res.string.common_one_moment
                    sent -> Res.string.pw_reset_save
                    else -> Res.string.pw_reset_send
                },
            ),
            onClick = {
                run { if (sent) save() else ask() }
            },
            enabled = ready,
            modifier = Modifier.fillMaxWidth(),
        )
        if (sent && !codeAccepted) {
            KikoLinkButton(
                stringResource(Res.string.onb_resend_code),
                { run { account.sendPasswordResetCode(email) } },
                Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
            )
        }
    }
}

/** Le code reçu ([code] null : déjà accepté) et le nouveau mot de passe. */
@Composable
private fun CodeAndPassword(
    code: String?,
    onCode: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
) {
    if (code != null) {
        KikoTextField(
            value = code,
            onValueChange = { onCode(it.filter(Char::isDigit).take(MAX_CODE_LENGTH)) },
            label = stringResource(Res.string.onb_code_label),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    KikoTextField(
        value = password,
        onValueChange = { onPassword(it.take(MAX_PASSWORD_LENGTH)) },
        label = stringResource(Res.string.pw_new),
        password = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordRules(password)
}

/** Les règles du mot de passe, cochées pendant la saisie. */
@Composable
internal fun PasswordRules(password: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PasswordRule(
            stringResource(Res.string.pw_rule_length, MIN_PASSWORD_LENGTH),
            password.length >= MIN_PASSWORD_LENGTH,
        )
        PasswordRule(stringResource(Res.string.pw_rule_mix), passwordHasMix(password))
    }
}

@Composable
internal fun PasswordRule(label: String, satisfied: Boolean) {
    Text(
        text = (if (satisfied) "✓ " else "• ") + label,
        style = Kiko.type.micro,
        color = if (satisfied) Kiko.colors.ok else Kiko.colors.mid,
    )
}

/** Le code fait 6 à 8 chiffres selon le réglage du projet Supabase. */
internal const val MIN_CODE_LENGTH = 6
internal const val MAX_CODE_LENGTH = 8

/** Au-delà, bcrypt ignore la suite. */
private const val MAX_PASSWORD_LENGTH = 72
