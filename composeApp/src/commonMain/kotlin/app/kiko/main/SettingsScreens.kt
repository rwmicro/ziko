package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.AccountSecurityInfo
import app.kiko.data.BlockedUser
import app.kiko.data.ContactPolicy
import app.kiko.data.CorrectionPreference
import app.kiko.data.MySettings
import app.kiko.data.ProfileService
import app.kiko.i18n.UiText
import app.kiko.i18n.manualUiLanguage
import app.kiko.i18n.setUiLanguage
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.notifications.NotificationController
import app.kiko.notifications.NotificationSettings
import app.kiko.onboarding.MinPasswordLength
import app.kiko.onboarding.passwordProblem
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.me_account
import app.kiko.resources.me_account_value
import app.kiko.resources.me_app_icon
import app.kiko.resources.me_app_language
import app.kiko.resources.me_blocked
import app.kiko.resources.me_blocked_empty
import app.kiko.resources.me_contact_everyone
import app.kiko.resources.me_contact_title
import app.kiko.resources.me_contact_verified
import app.kiko.resources.me_correction_all
import app.kiko.resources.me_correction_detail
import app.kiko.resources.me_correction_major
import app.kiko.resources.me_correction_none
import app.kiko.resources.me_correction_title
import app.kiko.resources.me_delete_account
import app.kiko.resources.me_export
import app.kiko.resources.me_export_sent
import app.kiko.resources.me_notifications
import app.kiko.resources.me_notifications_value
import app.kiko.resources.me_security
import app.kiko.resources.me_security_value
import app.kiko.resources.me_settings
import app.kiko.resources.me_sign_out
import app.kiko.resources.me_unblock
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoRadioOption
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoTip
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Sections de l'écran Réglages : menu principal ou entrée directe depuis l'onglet Moi. */
internal enum class SettingsSection {
    Hub,
    Notifications,
    AppLanguage,
    AppIcon,
    Security,
    Account,
}

/**
 * Écran Réglages complet, organisé par rubriques (Notifications, Langue de l'app, Icône, Sécurité, Compte).
 * Chaque entrée de l'onglet Moi peut ouvrir directement sa rubrique tout en gardant un retour fluide.
 */
@Composable
internal fun MeSettingsScreen(
    initialSection: SettingsSection = SettingsSection.Hub,
    alerts: NotificationController,
    onBack: () -> Unit,
    onEnableAlerts: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    profileService: ProfileService? = null,
    isPlus: Boolean = false,
    onOpenPlus: () -> Unit = {},
) {
    var stack by remember(initialSection) { mutableStateOf(listOf(initialSection)) }
    val current = stack.last()
    val goBack: () -> Unit = {
        if (stack.size > 1) stack = stack.dropLast(1) else onBack()
    }
    val openSection: (SettingsSection) -> Unit = { target ->
        stack = stack + target
    }

    LaunchedEffect(alerts) { alerts.refreshPermission() }
    KikoBackHandler(onBack = goBack)

    val title = when (current) {
        SettingsSection.Hub -> stringResource(Res.string.me_settings)
        SettingsSection.Notifications -> stringResource(Res.string.me_notifications)
        SettingsSection.AppLanguage -> stringResource(Res.string.me_app_language)
        SettingsSection.AppIcon -> stringResource(Res.string.me_app_icon)
        SettingsSection.Security -> stringResource(Res.string.me_security)
        SettingsSection.Account -> stringResource(Res.string.me_account)
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(title, goBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                when (current) {
                    SettingsSection.Hub -> SettingsHubContent(
                        onOpen = openSection,
                        onSignOut = onSignOut,
                        onDeleteAccount = onDeleteAccount,
                    )
                    SettingsSection.Notifications -> NotificationSettings(alerts, onEnable = onEnableAlerts)
                    SettingsSection.AppLanguage -> AppLanguageSettingsContent(profileService)
                    SettingsSection.AppIcon -> AppIconSettingsContent(
                        isPlus = isPlus,
                        onOpenPlus = onOpenPlus,
                    )
                    SettingsSection.Security -> profileService?.let { SecuritySettingsContent(it) }
                    SettingsSection.Account -> AccountSettingsContent(
                        profile = profileService,
                        onSignOut = onSignOut,
                        onDeleteAccount = onDeleteAccount,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsHubContent(
    onOpen: (SettingsSection) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val ui = uiLanguage()
    val langLabel = countryFlag(if (ui == "id") "ID" else "FR") + " " + (Languages.byCode(ui)?.displayName() ?: ui)
    val iconLabel = remember { AppIconManager.current() }.displayName()
    Column {
        KikoMenuRow(
            stringResource(Res.string.me_notifications),
            icon = KikoIcons.Bell,
            value = stringResource(Res.string.me_notifications_value),
            onClick = { onOpen(SettingsSection.Notifications) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_app_language),
            icon = KikoIcons.Flag,
            value = langLabel,
            onClick = { onOpen(SettingsSection.AppLanguage) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_app_icon),
            icon = KikoIcons.Palette,
            value = iconLabel,
            onClick = { onOpen(SettingsSection.AppIcon) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_security),
            icon = KikoIcons.Block,
            value = stringResource(Res.string.me_security_value),
            onClick = { onOpen(SettingsSection.Security) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_account),
            icon = KikoIcons.Me,
            value = stringResource(Res.string.me_account_value),
            onClick = { onOpen(SettingsSection.Account) },
        )
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        KikoButton(
            stringResource(Res.string.me_sign_out),
            onSignOut,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
        KikoButton(
            stringResource(Res.string.me_delete_account),
            onDeleteAccount,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.Soft,
        )
    }
}

/** Choix de la langue de l'interface (strictement les langues supportées par l'app : français et indonésien). */
@Composable
private fun AppLanguageSettingsContent(profileService: ProfileService?) {
    val scope = rememberCoroutineScope()
    val manual = manualUiLanguage()
    var savedNote by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }

    fun applyChoice(code: String?, label: String) {
        setUiLanguage(code)
        savedNote = "Langue réglée sur : $label"
        val effective = uiLanguage()
        profileService?.let { svc ->
            scope.launch {
                guarded({ error = it }) { svc.setUiLanguage(effective) }
            }
        }
    }

    KikoSectionLabel("Langue d'affichage et des notifications")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KikoRadioOption(
            text = "Suivre la langue du téléphone",
            detail = "Automatique selon les réglages de ton appareil",
            selected = manual == null,
            onClick = { applyChoice(null, "Langue du téléphone") },
        )
        KikoRadioOption(
            text = "${countryFlag("FR")} Français",
            detail = "Français",
            selected = manual == "fr",
            onClick = { applyChoice("fr", "Français") },
        )
        KikoRadioOption(
            text = "${countryFlag("ID")} Bahasa Indonesia",
            detail = "Indonésien",
            selected = manual == "id",
            onClick = { applyChoice("id", "Bahasa Indonesia") },
        )
    }
    error?.let { KikoErrorText(it.text()) }
    savedNote?.let { KikoTip(it) }
    Text(
        "Ce réglage s'applique aux dates, aux traductions, aux notifications et aux messages de l'équipe.",
        style = Kiko.type.caption,
        color = Kiko.colors.mid,
    )
}

/** Sécurité et confidentialité : préférences de correction, qui peut écrire, et comptes bloqués. */
@Composable
private fun SecuritySettingsContent(profile: ProfileService) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<MySettings?>(null) }
    var blocked by remember { mutableStateOf<List<BlockedUser>?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(profile) {
        settings = guarded({ error = it }) { profile.settings() }
        blocked = guarded({ error = it }) { profile.blockedUsers() }
    }
    error?.let { KikoErrorText(it.text()) }
    val s = settings ?: MySettings()

    KikoSectionLabel(stringResource(Res.string.me_correction_title))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            CorrectionPreference.All to Res.string.me_correction_all,
            CorrectionPreference.MajorOnly to Res.string.me_correction_major,
            CorrectionPreference.None to Res.string.me_correction_none,
        ).forEach { (pref, label) ->
            KikoRadioOption(stringResource(label), s.correction == pref, {
                settings = s.copy(correction = pref)
                scope.launch { guarded({ error = it }) { profile.setCorrection(pref) } }
            })
        }
        Text(stringResource(Res.string.me_correction_detail), style = Kiko.type.caption, color = c.mid)
    }

    KikoSectionLabel(stringResource(Res.string.me_contact_title))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            ContactPolicy.Everyone to Res.string.me_contact_everyone,
            ContactPolicy.Verified to Res.string.me_contact_verified,
        ).forEach { (policy, label) ->
            KikoRadioOption(stringResource(label), s.contact == policy, {
                settings = s.copy(contact = policy)
                scope.launch { guarded({ error = it }) { profile.setContact(policy) } }
            })
        }
    }

    KikoSectionLabel(stringResource(Res.string.me_blocked))
    val list = blocked.orEmpty()
    if (list.isEmpty()) {
        Text(stringResource(Res.string.me_blocked_empty), style = Kiko.type.caption, color = c.mid)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { user ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(user.firstName, style = Kiko.type.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
                    KikoButton(
                        stringResource(Res.string.me_unblock),
                        {
                            blocked = blocked?.filterNot { it.id == user.id }
                            scope.launch { guarded({ error = it }) { profile.unblock(user.id) } }
                        },
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                        keepCase = true,
                    )
                }
            }
        }
    }
}

/** Compte : adresse e-mail, changement de mot de passe sécurisé, export RGPD, déconnexion et suppression. */
@Composable
private fun AccountSettingsContent(
    profile: ProfileService?,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<AccountSecurityInfo?>(null) }
    var loadError by remember { mutableStateOf<UiText?>(null) }
    var exported by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        if (profile != null) {
            info = guarded({ loadError = it }) { profile.accountSecurityInfo() }
        }
    }

    loadError?.let { KikoErrorText(it.text()) }

    if (profile != null) {
        EmailChangeSection(profile = profile, info = info) { updatedEmail ->
            info = (info ?: AccountSecurityInfo()).copy(email = updatedEmail)
        }
        PasswordChangeSection(profile = profile, info = info)
    }

    KikoSectionLabel("Données et session")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (profile != null) {
            KikoMenuRow(
                stringResource(Res.string.me_export),
                icon = KikoIcons.Notebook,
                value = if (exported) stringResource(Res.string.me_export_sent) else null,
                onClick = {
                    if (!exported) {
                        scope.launch {
                            guarded({ loadError = it }) { profile.requestDataExport() }?.let { exported = true }
                        }
                    }
                },
            )
        }
        KikoButton(
            stringResource(Res.string.me_sign_out),
            onSignOut,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
        KikoButton(
            stringResource(Res.string.me_delete_account),
            onDeleteAccount,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.Soft,
        )
    }
}

@Composable
private fun EmailChangeSection(
    profile: ProfileService,
    info: AccountSecurityInfo?,
    onEmailUpdated: (String) -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var newEmail by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var sentTo by remember { mutableStateOf<String?>(null) }

    val trimmed = newEmail.trim()
    val currentEmail = info?.email
    val sameAsCurrent = !currentEmail.isNullOrBlank() && currentEmail.equals(trimmed, ignoreCase = true)
    val formatValid = SettingsEmailPattern.matches(trimmed)
    val inlineError = when {
        trimmed.isEmpty() -> null
        sameAsCurrent -> "C'est déjà ton adresse e-mail actuelle."
        !formatValid -> "Cette adresse e-mail ne semble pas valide."
        else -> null
    }

    KikoSectionLabel("Adresse e-mail")
    KikoCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Adresse actuelle", style = Kiko.type.micro, color = c.mid)
                Text(info?.email ?: "Chargement…", style = Kiko.type.bodyStrong, color = c.ink)
            }
            info?.providers.orEmpty().distinct().forEach { provider ->
                val label = when (provider.lowercase()) {
                    "google" -> "Google"
                    "apple" -> "Apple"
                    "email" -> "E-mail"
                    else -> provider
                }
                KikoTag(label, style = KikoTagStyle.Neutral)
            }
        }

        if (!editing) {
            KikoButton(
                text = "Changer d'adresse e-mail",
                onClick = {
                    editing = true
                    error = null
                    sentTo = null
                },
                modifier = Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        } else {
            KikoTextField(
                value = newEmail,
                onValueChange = {
                    newEmail = it
                    error = null
                    sentTo = null
                },
                label = "Nouvelle adresse e-mail",
                placeholder = "nouvelle.adresse@exemple.com",
                error = inlineError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            Text(
                "Un lien de confirmation sera envoyé à ta nouvelle adresse. " +
                    "Le changement prendra effet dès que tu l'auras validé.",
                style = Kiko.type.micro,
                color = c.mid,
            )
            error?.let { KikoErrorText(it.text()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KikoButton(
                    text = "Annuler",
                    onClick = {
                        editing = false
                        newEmail = ""
                        error = null
                    },
                    modifier = Modifier.weight(1f),
                    style = KikoButtonStyle.White,
                    size = KikoButtonSize.Small,
                    enabled = !busy,
                    keepCase = true,
                )
                KikoButton(
                    text = if (busy) "Envoi…" else "Confirmer",
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val ok = guarded({ error = it }) { profile.updateEmail(trimmed) }
                            if (ok != null) {
                                sentTo = trimmed
                                onEmailUpdated(trimmed)
                                newEmail = ""
                                editing = false
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                    size = KikoButtonSize.Small,
                    enabled = !busy && formatValid && !sameAsCurrent,
                    keepCase = true,
                )
            }
        }
        sentTo?.let { target ->
            KikoTip("Un lien de confirmation a été envoyé à $target. Pense à vérifier tes courriers indésirables.")
        }
    }
}

@Composable
private fun PasswordChangeSection(
    profile: ProfileService,
    info: AccountSecurityInfo?,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resetBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var successNote by remember { mutableStateOf<String?>(null) }

    val needsCurrent = info?.hasEmailPassword != false
    val hasMinLength = newPassword.length >= MinPasswordLength
    val hasMix = newPassword.any { it.isLetter() } && newPassword.any { it.isDigit() }
    val differsFromCurrent = !needsCurrent || currentPassword.isEmpty() || newPassword != currentPassword
    val confirmMatches = confirmPassword.isNotEmpty() && confirmPassword == newPassword
    val confirmError = if (confirmPassword.isNotEmpty() && confirmPassword != newPassword) {
        "Les deux mots de passe ne correspondent pas."
    } else {
        null
    }
    val canSubmit = !busy &&
        (!needsCurrent || currentPassword.isNotEmpty()) &&
        passwordProblem(newPassword) == null &&
        differsFromCurrent &&
        confirmMatches

    KikoSectionLabel("Mot de passe")
    KikoCard(Modifier.fillMaxWidth()) {
        if (!editing) {
            Text(
                if (needsCurrent) {
                    "Choisis un mot de passe robuste d'au moins $MinPasswordLength caractères " +
                        "avec des lettres et des chiffres."
                } else {
                    "Ton compte utilise une connexion rapide. Tu peux aussi définir un mot de passe de secours."
                },
                style = Kiko.type.caption,
                color = c.mid,
            )
            KikoButton(
                text = if (needsCurrent) "Changer de mot de passe" else "Définir un mot de passe",
                onClick = {
                    editing = true
                    error = null
                    successNote = null
                },
                modifier = Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        } else {
            if (needsCurrent) {
                KikoTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        error = null
                    },
                    label = "Mot de passe actuel",
                    placeholder = "Ton mot de passe actuel",
                    password = true,
                )
                KikoLinkButton(
                    text = if (resetBusy) "Envoi du lien…" else "Mot de passe oublié ? Recevoir un lien par e-mail",
                    onClick = {
                        if (!resetBusy) {
                            resetBusy = true
                            error = null
                            scope.launch {
                                val ok = guarded({ error = it }) { profile.sendPasswordResetEmail() }
                                if (ok != null) {
                                    val dest = info?.email ?: "ton adresse e-mail"
                                    successNote = "Lien de réinitialisation envoyé à $dest."
                                }
                                resetBusy = false
                            }
                        }
                    },
                )
            }
            KikoTextField(
                value = newPassword,
                onValueChange = {
                    newPassword = it
                    error = null
                },
                label = "Nouveau mot de passe",
                placeholder = "$MinPasswordLength caractères, lettres et chiffres",
                password = true,
            )
            // Règles en direct pour guider la saisie.
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PasswordRule("Au moins $MinPasswordLength caractères", hasMinLength)
                PasswordRule("Contient des lettres et des chiffres", hasMix)
                if (needsCurrent && currentPassword.isNotEmpty() && newPassword.isNotEmpty()) {
                    PasswordRule("Différent du mot de passe actuel", differsFromCurrent)
                }
            }
            KikoTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    error = null
                },
                label = "Confirmer le nouveau mot de passe",
                placeholder = "Saisis à nouveau le mot de passe",
                error = confirmError,
                password = true,
            )
            error?.let { KikoErrorText(it.text()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KikoButton(
                    text = "Annuler",
                    onClick = {
                        editing = false
                        currentPassword = ""
                        newPassword = ""
                        confirmPassword = ""
                        error = null
                    },
                    modifier = Modifier.weight(1f),
                    style = KikoButtonStyle.White,
                    size = KikoButtonSize.Small,
                    enabled = !busy,
                    keepCase = true,
                )
                KikoButton(
                    text = if (busy) "Mise à jour…" else "Mettre à jour",
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val ok = guarded({ error = it }) {
                                profile.updatePassword(
                                    currentPassword = currentPassword.takeIf { needsCurrent },
                                    newPassword = newPassword,
                                )
                            }
                            if (ok != null) {
                                currentPassword = ""
                                newPassword = ""
                                confirmPassword = ""
                                editing = false
                                successNote = "Ton mot de passe a bien été mis à jour."
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                    size = KikoButtonSize.Small,
                    enabled = canSubmit,
                    keepCase = true,
                )
            }
        }
        successNote?.let { KikoTip(it) }
    }
}

@Composable
private fun PasswordRule(label: String, satisfied: Boolean) {
    val c = Kiko.colors
    Text(
        text = (if (satisfied) "✓ " else "• ") + label,
        style = Kiko.type.micro,
        color = if (satisfied) c.ok else c.mid,
    )
}

private val SettingsEmailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")
