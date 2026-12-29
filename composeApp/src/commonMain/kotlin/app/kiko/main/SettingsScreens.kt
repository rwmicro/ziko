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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.AccountSecurityInfo
import app.kiko.data.BlockedUser
import app.kiko.data.ContactPolicy
import app.kiko.data.CorrectionPreference
import app.kiko.data.HelpService
import app.kiko.data.MySettings
import app.kiko.data.ProfileService
import app.kiko.device.CrashConsent
import app.kiko.device.CrashReports
import app.kiko.device.Sharing
import app.kiko.device.appVersionLabel
import app.kiko.i18n.UiText
import app.kiko.i18n.manualUiLanguage
import app.kiko.i18n.setUiLanguage
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.notifications.NotificationController
import app.kiko.notifications.NotificationSettings
import app.kiko.onboarding.MAX_CODE_LENGTH
import app.kiko.onboarding.MIN_CODE_LENGTH
import app.kiko.onboarding.MIN_PASSWORD_LENGTH
import app.kiko.onboarding.PasswordRule
import app.kiko.onboarding.PasswordRules
import app.kiko.onboarding.passwordProblem
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.common_loading
import app.kiko.resources.crash_setting
import app.kiko.resources.crash_setting_detail
import app.kiko.resources.err_email
import app.kiko.resources.err_email_same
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
import app.kiko.resources.me_help
import app.kiko.resources.me_help_value
import app.kiko.resources.me_notifications
import app.kiko.resources.me_notifications_value
import app.kiko.resources.me_security
import app.kiko.resources.me_security_value
import app.kiko.resources.me_settings
import app.kiko.resources.me_sign_out
import app.kiko.resources.me_unblock
import app.kiko.resources.onb_code_label
import app.kiko.resources.onb_password
import app.kiko.resources.onb_password_placeholder
import app.kiko.resources.pw_confirm
import app.kiko.resources.pw_confirm_placeholder
import app.kiko.resources.pw_forgot_send_code
import app.kiko.resources.pw_mismatch
import app.kiko.resources.pw_new
import app.kiko.resources.pw_reset_sent
import app.kiko.resources.pw_rule_different
import app.kiko.resources.set_confirm
import app.kiko.resources.set_data_section
import app.kiko.resources.set_email_change
import app.kiko.resources.set_email_current
import app.kiko.resources.set_email_new
import app.kiko.resources.set_email_new_placeholder
import app.kiko.resources.set_email_note
import app.kiko.resources.set_email_provider
import app.kiko.resources.set_email_section
import app.kiko.resources.set_email_sent
import app.kiko.resources.set_language_follow
import app.kiko.resources.set_language_follow_detail
import app.kiko.resources.set_language_fr_detail
import app.kiko.resources.set_language_id_detail
import app.kiko.resources.set_language_phone
import app.kiko.resources.set_language_saved
import app.kiko.resources.set_language_scope
import app.kiko.resources.set_language_section
import app.kiko.resources.set_password_change
import app.kiko.resources.set_password_current
import app.kiko.resources.set_password_current_placeholder
import app.kiko.resources.set_password_define
import app.kiko.resources.set_password_intro
import app.kiko.resources.set_password_intro_social
import app.kiko.resources.set_password_updated
import app.kiko.resources.set_sending
import app.kiko.resources.set_update
import app.kiko.resources.set_updating
import app.kiko.resources.settings_version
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
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.KikoTwoColumnsMax
import app.kiko.ui.components.KikoTwoPane
import app.kiko.ui.components.guarded
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoSelectedRow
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
    Help,
}

/**
 * Écran Réglages complet, organisé par rubriques (Notifications, Langue de l'app, Icône, Sécurité, Compte, Aide).
 * Chaque entrée de l'onglet Moi peut ouvrir directement sa rubrique tout en gardant un retour fluide.
 */
@Composable
internal fun MeSettingsScreen(
    initialSection: SettingsSection = SettingsSection.Hub,
    alerts: NotificationController,
    help: HelpService,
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

    @Composable
    fun Page(section: SettingsSection, back: (() -> Unit)?) {
        Column(Modifier.fillMaxSize().kikoCentered()) {
            // Sans bouton retour, le titre s'aligne sur le contenu.
            val start = if (back == null) 4.dp else 0.dp
            KikoBackHeader(settingsTitle(section), back, Modifier.padding(start = start))
            KikoScrollColumn(Modifier.weight(1f)) {
                when (section) {
                    SettingsSection.Hub -> Unit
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
                    SettingsSection.Help -> HelpContent(help)
                }
            }
        }
    }

    KikoFullScreen(maxWidth = KikoTwoColumnsMax) {
        KikoTwoPane(
            detailOpen = current != SettingsSection.Hub,
            list = { wide ->
                Column(Modifier.fillMaxSize().kikoCentered()) {
                    KikoBackHeader(settingsTitle(SettingsSection.Hub), onBack)
                    KikoScrollColumn(Modifier.weight(1f)) {
                        SettingsHubContent(
                            // À deux panneaux, le menu reste : une rubrique remplace l'autre au lieu de s'empiler.
                            onOpen = { if (wide) stack = listOf(SettingsSection.Hub, it) else openSection(it) },
                            onSignOut = onSignOut,
                            onDeleteAccount = onDeleteAccount,
                            selected = if (wide) current.orFirst() else null,
                        )
                    }
                }
            },
            placeholder = { Page(SettingsSection.Hub.orFirst(), back = null) },
            detail = { wide -> Page(current, back = goBack.takeUnless { wide }) },
        )
    }
}

/** À deux panneaux, celui de droite n'est jamais vide : il commence par la première rubrique. */
private fun SettingsSection.orFirst(): SettingsSection =
    if (this == SettingsSection.Hub) SettingsSection.Notifications else this

@Composable
private fun settingsTitle(section: SettingsSection): String = stringResource(
    when (section) {
        SettingsSection.Hub -> Res.string.me_settings
        SettingsSection.Notifications -> Res.string.me_notifications
        SettingsSection.AppLanguage -> Res.string.me_app_language
        SettingsSection.AppIcon -> Res.string.me_app_icon
        SettingsSection.Security -> Res.string.me_security
        SettingsSection.Account -> Res.string.me_account
        SettingsSection.Help -> Res.string.me_help
    },
)

@Composable
private fun SettingsHubContent(
    onOpen: (SettingsSection) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    /** La rubrique ouverte à côté. */
    selected: SettingsSection?,
) {
    val ui = uiLanguage()
    val langLabel = countryFlag(if (ui == "id") "ID" else "FR") + " " + (Languages.byCode(ui)?.displayName() ?: ui)
    val iconLabel = remember { AppIconManager.current() }.displayName()
    Column {
        KikoMenuRow(
            stringResource(Res.string.me_notifications),
            icon = KikoIcons.Bell,
            value = stringResource(Res.string.me_notifications_value),
            modifier = kikoSelectedRow(selected == SettingsSection.Notifications),
            onClick = { onOpen(SettingsSection.Notifications) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_app_language),
            icon = KikoIcons.Flag,
            value = langLabel,
            modifier = kikoSelectedRow(selected == SettingsSection.AppLanguage),
            onClick = { onOpen(SettingsSection.AppLanguage) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_app_icon),
            icon = KikoIcons.Palette,
            value = iconLabel,
            modifier = kikoSelectedRow(selected == SettingsSection.AppIcon),
            onClick = { onOpen(SettingsSection.AppIcon) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_security),
            icon = KikoIcons.Block,
            value = stringResource(Res.string.me_security_value),
            modifier = kikoSelectedRow(selected == SettingsSection.Security),
            onClick = { onOpen(SettingsSection.Security) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_account),
            icon = KikoIcons.Me,
            value = stringResource(Res.string.me_account_value),
            modifier = kikoSelectedRow(selected == SettingsSection.Account),
            onClick = { onOpen(SettingsSection.Account) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_help),
            icon = KikoIcons.Lightbulb,
            value = stringResource(Res.string.me_help_value),
            modifier = kikoSelectedRow(selected == SettingsSection.Help),
            onClick = { onOpen(SettingsSection.Help) },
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
        Text(
            stringResource(Res.string.settings_version, appVersionLabel()),
            style = Kiko.type.micro,
            color = Kiko.colors.soft,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

/** Choix de la langue de l'interface (strictement les langues supportées par l'app : français et indonésien). */
@Composable
private fun AppLanguageSettingsContent(profileService: ProfileService?) {
    val scope = rememberCoroutineScope()
    val manual = manualUiLanguage()
    var saved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }

    fun applyChoice(code: String?) {
        setUiLanguage(code)
        saved = true
        val effective = uiLanguage()
        profileService?.let { svc ->
            scope.launch {
                guarded({ error = it }) { svc.setUiLanguage(effective) }
            }
        }
    }

    KikoSectionLabel(stringResource(Res.string.set_language_section))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KikoRadioOption(
            text = stringResource(Res.string.set_language_follow),
            detail = stringResource(Res.string.set_language_follow_detail),
            selected = manual == null,
            onClick = { applyChoice(null) },
        )
        KikoRadioOption(
            text = "${countryFlag("FR")} $FRENCH",
            detail = stringResource(Res.string.set_language_fr_detail),
            selected = manual == "fr",
            onClick = { applyChoice("fr") },
        )
        KikoRadioOption(
            text = "${countryFlag("ID")} $INDONESIAN",
            detail = stringResource(Res.string.set_language_id_detail),
            selected = manual == "id",
            onClick = { applyChoice("id") },
        )
    }
    error?.let { KikoErrorText(it.text()) }
    if (saved) {
        val label = when (manual) {
            "fr" -> FRENCH
            "id" -> INDONESIAN
            else -> stringResource(Res.string.set_language_phone)
        }
        KikoTip(stringResource(Res.string.set_language_saved, label))
    }
    Text(
        stringResource(Res.string.set_language_scope),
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

    var sendCrashes by remember { mutableStateOf(CrashReports.consent == CrashConsent.Always) }
    KikoToggleRow(
        stringResource(Res.string.crash_setting),
        sendCrashes,
        {
            sendCrashes = it
            CrashReports.consent = if (it) CrashConsent.Always else CrashConsent.Never
        },
        detail = stringResource(Res.string.crash_setting_detail),
    )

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

private const val EXPORT_FILE = "ziko-mes-donnees.json"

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
    var exporting by remember { mutableStateOf(false) }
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

    KikoSectionLabel(stringResource(Res.string.set_data_section))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (profile != null) {
            KikoMenuRow(
                stringResource(Res.string.me_export),
                icon = KikoIcons.Notebook,
                value = when {
                    exporting -> stringResource(Res.string.common_loading)
                    exported -> stringResource(Res.string.me_export_sent)
                    else -> null
                },
                onClick = {
                    if (!exporting) {
                        exporting = true
                        loadError = null
                        scope.launch {
                            val data = guarded({ loadError = it }) { profile.exportData() }
                            exporting = false
                            if (data != null) {
                                exported = Sharing.file(EXPORT_FILE, "application/json", data.encodeToByteArray())
                            }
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
        sameAsCurrent -> stringResource(Res.string.err_email_same)
        !formatValid -> stringResource(Res.string.err_email)
        else -> null
    }

    KikoSectionLabel(stringResource(Res.string.set_email_section))
    KikoCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(Res.string.set_email_current), style = Kiko.type.micro, color = c.mid)
                Text(
                    info?.email ?: stringResource(Res.string.common_loading),
                    style = Kiko.type.bodyStrong,
                    color = c.ink,
                )
            }
            info?.providers.orEmpty().distinct().forEach { provider ->
                val label = when (provider.lowercase()) {
                    "google" -> "Google"
                    "apple" -> "Apple"
                    "email" -> stringResource(Res.string.set_email_provider)
                    else -> provider
                }
                KikoTag(label, style = KikoTagStyle.Neutral)
            }
        }

        if (!editing) {
            KikoButton(
                text = stringResource(Res.string.set_email_change),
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
                label = stringResource(Res.string.set_email_new),
                placeholder = stringResource(Res.string.set_email_new_placeholder),
                error = inlineError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            Text(
                stringResource(Res.string.set_email_note),
                style = Kiko.type.micro,
                color = c.mid,
            )
            error?.let { KikoErrorText(it.text()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KikoButton(
                    text = stringResource(Res.string.common_cancel),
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
                    text = stringResource(if (busy) Res.string.set_sending else Res.string.set_confirm),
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
            KikoTip(stringResource(Res.string.set_email_sent, target))
        }
    }
}

/**
 * Changer de mot de passe : avec l'actuel, ou avec un code reçu par e-mail si on l'a oublié.
 * Un compte Apple ou Google peut en définir un, sans mot de passe actuel.
 */
@Composable
private fun PasswordChangeSection(
    profile: ProfileService,
    info: AccountSecurityInfo?,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf(PasswordForm()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var updated by remember { mutableStateOf(false) }
    val needsCurrent = info?.hasEmailPassword != false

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

    KikoSectionLabel(stringResource(Res.string.onb_password))
    KikoCard(Modifier.fillMaxWidth()) {
        if (!editing) {
            Text(
                if (needsCurrent) {
                    stringResource(Res.string.set_password_intro, MIN_PASSWORD_LENGTH)
                } else {
                    stringResource(Res.string.set_password_intro_social)
                },
                style = Kiko.type.caption,
                color = c.mid,
            )
            KikoButton(
                text = stringResource(
                    if (needsCurrent) Res.string.set_password_change else Res.string.set_password_define,
                ),
                onClick = {
                    editing = true
                    error = null
                    updated = false
                },
                modifier = Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        } else {
            PasswordFields(
                form = form,
                needsCurrent = needsCurrent,
                email = info?.email.orEmpty(),
                onChange = {
                    form = it
                    error = null
                },
                onForgot = {
                    run {
                        profile.sendPasswordResetEmail()
                        form = form.copy(byCode = true, current = "")
                    }
                },
            )
            error?.let { KikoErrorText(it.text()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KikoButton(
                    text = stringResource(Res.string.common_cancel),
                    onClick = {
                        editing = false
                        form = PasswordForm()
                        error = null
                    },
                    modifier = Modifier.weight(1f),
                    style = KikoButtonStyle.White,
                    size = KikoButtonSize.Small,
                    enabled = !busy,
                    keepCase = true,
                )
                KikoButton(
                    text = stringResource(if (busy) Res.string.set_updating else Res.string.set_update),
                    onClick = {
                        run {
                            if (form.byCode && !form.codeAccepted) {
                                profile.confirmPasswordResetCode(form.code)
                                form = form.copy(codeAccepted = true)
                            }
                            profile.updatePassword(
                                currentPassword = form.current.takeIf { needsCurrent && !form.byCode },
                                newPassword = form.new,
                            )
                            form = PasswordForm()
                            editing = false
                            updated = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    size = KikoButtonSize.Small,
                    enabled = !busy && form.isReady(needsCurrent),
                    keepCase = true,
                )
            }
        }
        if (updated) KikoTip(stringResource(Res.string.set_password_updated))
    }
}

/** La saisie en cours ; [byCode] : le mot de passe actuel est oublié, un code reçu par e-mail le remplace. */
private data class PasswordForm(
    val current: String = "",
    val new: String = "",
    val confirm: String = "",
    val byCode: Boolean = false,
    val code: String = "",
    /** Un code ne sert qu'une fois : on ne le revérifie pas si seul le mot de passe a échoué. */
    val codeAccepted: Boolean = false,
) {
    val differs: Boolean get() = current.isEmpty() || new != current

    fun isReady(needsCurrent: Boolean): Boolean {
        val proven = when {
            !needsCurrent || codeAccepted -> true
            byCode -> code.length >= MIN_CODE_LENGTH
            else -> current.isNotEmpty()
        }
        return proven && passwordProblem(new) == null && differs && confirm == new
    }
}

@Composable
private fun PasswordFields(
    form: PasswordForm,
    needsCurrent: Boolean,
    email: String,
    onChange: (PasswordForm) -> Unit,
    onForgot: () -> Unit,
) {
    when {
        !needsCurrent || form.codeAccepted -> Unit
        form.byCode -> {
            Text(stringResource(Res.string.pw_reset_sent, email), style = Kiko.type.caption, color = Kiko.colors.mid)
            KikoTextField(
                value = form.code,
                onValueChange = { onChange(form.copy(code = it.filter(Char::isDigit).take(MAX_CODE_LENGTH))) },
                label = stringResource(Res.string.onb_code_label),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        else -> {
            KikoTextField(
                value = form.current,
                onValueChange = { onChange(form.copy(current = it)) },
                label = stringResource(Res.string.set_password_current),
                placeholder = stringResource(Res.string.set_password_current_placeholder),
                password = true,
            )
            KikoLinkButton(text = stringResource(Res.string.pw_forgot_send_code), onClick = onForgot)
        }
    }
    KikoTextField(
        value = form.new,
        onValueChange = { onChange(form.copy(new = it)) },
        label = stringResource(Res.string.pw_new),
        placeholder = stringResource(Res.string.onb_password_placeholder),
        password = true,
    )
    PasswordRules(form.new)
    if (form.current.isNotEmpty() && form.new.isNotEmpty()) {
        PasswordRule(stringResource(Res.string.pw_rule_different), form.differs)
    }
    KikoTextField(
        value = form.confirm,
        onValueChange = { onChange(form.copy(confirm = it)) },
        label = stringResource(Res.string.pw_confirm),
        placeholder = stringResource(Res.string.pw_confirm_placeholder),
        error = if (form.confirm.isNotEmpty() && form.confirm != form.new) {
            stringResource(Res.string.pw_mismatch)
        } else {
            null
        },
        password = true,
    )
}

/** Le nom des langues, écrit dans leur propre langue : ils ne se traduisent pas. */
private const val FRENCH = "Français"
private const val INDONESIAN = "Bahasa Indonesia"

private val SettingsEmailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")
