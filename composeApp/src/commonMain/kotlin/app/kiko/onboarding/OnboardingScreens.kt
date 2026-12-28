package app.kiko.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.kiko.CefrLevel
import app.kiko.Languages
import app.kiko.matches
import app.kiko.PRIVACY_POLICY_URL
import app.kiko.chats.MediaFile
import app.kiko.data.AccountException
import app.kiko.data.AccountService
import app.kiko.data.SignUpOutcome
import app.kiko.data.SignedInUser
import app.kiko.data.describe
import app.kiko.i18n.interestLabel
import app.kiko.i18n.text
import app.kiko.media.prepareImage
import app.kiko.media.rememberSelfieCamera
import app.kiko.resources.Res
import app.kiko.resources.common_continue
import app.kiko.resources.common_greet
import app.kiko.resources.common_later
import app.kiko.resources.common_one_moment
import app.kiko.resources.err_missing_answer
import app.kiko.resources.err_photo_unreadable
import app.kiko.resources.gesture_finger_nose
import app.kiko.resources.gesture_hand_cheek
import app.kiko.resources.gesture_hand_up
import app.kiko.resources.gesture_thumb_up
import app.kiko.resources.gesture_v
import app.kiko.resources.home_first_steps
import app.kiko.resources.home_progress
import app.kiko.resources.home_question
import app.kiko.resources.home_step_greet
import app.kiko.resources.home_step_profile
import app.kiko.resources.home_step_question
import app.kiko.resources.home_subtitle
import app.kiko.resources.home_tip
import app.kiko.resources.home_welcome
import app.kiko.resources.level_a1
import app.kiko.resources.level_a2
import app.kiko.resources.level_b1
import app.kiko.resources.level_b2
import app.kiko.resources.level_c1
import app.kiko.resources.me_sign_out
import app.kiko.resources.onb_accept_terms
import app.kiko.resources.onb_account_title
import app.kiko.resources.onb_birth_date
import app.kiko.resources.onb_city
import app.kiko.resources.onb_city_placeholder
import app.kiko.resources.onb_city_subtitle
import app.kiko.resources.onb_city_title
import app.kiko.resources.onb_code_expires
import app.kiko.resources.onb_code_label
import app.kiko.resources.onb_code_resent
import app.kiko.resources.onb_code_subtitle
import app.kiko.resources.onb_code_title
import app.kiko.resources.onb_confirmation
import app.kiko.resources.onb_correction_note
import app.kiko.resources.onb_create_account
import app.kiko.resources.onb_dd
import app.kiko.resources.onb_email
import app.kiko.resources.onb_email_placeholder
import app.kiko.resources.onb_email_private
import app.kiko.resources.onb_finish
import app.kiko.resources.onb_first_name
import app.kiko.resources.onb_first_name_placeholder
import app.kiko.resources.onb_have_account
import app.kiko.resources.onb_identity_subtitle
import app.kiko.resources.onb_identity_title
import app.kiko.resources.onb_interests_done
import app.kiko.resources.onb_interests_left
import app.kiko.resources.onb_interests_subtitle
import app.kiko.resources.onb_interests_title
import app.kiko.resources.onb_language_fallback
import app.kiko.resources.onb_language_search
import app.kiko.resources.onb_level_subtitle
import app.kiko.resources.onb_level_title
import app.kiko.resources.onb_mm
import app.kiko.resources.onb_my_city
import app.kiko.resources.onb_my_city_named
import app.kiko.resources.onb_native_subtitle
import app.kiko.resources.onb_native_title
import app.kiko.resources.onb_only_country
import app.kiko.resources.onb_password
import app.kiko.resources.onb_password_placeholder
import app.kiko.resources.onb_read_privacy
import app.kiko.resources.onb_resend_code
import app.kiko.resources.onb_retake_photo
import app.kiko.resources.onb_security
import app.kiko.resources.onb_selfie_subtitle
import app.kiko.resources.onb_selfie_title
import app.kiko.resources.onb_take_selfie
import app.kiko.resources.onb_target_subtitle
import app.kiko.resources.onb_target_title
import app.kiko.resources.onb_use_location
import app.kiko.resources.onb_validate
import app.kiko.resources.onb_visible_note
import app.kiko.resources.onb_what_others_see
import app.kiko.resources.onb_when_mistake
import app.kiko.resources.onb_your_native
import app.kiko.resources.onb_yyyy
import app.kiko.resources.selfie_do_gesture
import app.kiko.resources.selfie_no_camera
import app.kiko.resources.selfie_step_badge
import app.kiko.resources.selfie_step_gesture
import app.kiko.resources.selfie_step_team
import app.kiko.resources.selfie_taken
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoCheckRow
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoLevelPicker
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoOption
import app.kiko.ui.components.KikoQuestionOfDay
import app.kiko.ui.components.KikoRadioOption
import app.kiko.ui.components.KikoScreenTitle
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSelectRow
import app.kiko.ui.components.KikoStep
import app.kiko.ui.components.KikoStepHeader
import app.kiko.ui.components.KikoStepList
import app.kiko.ui.components.KikoStepState
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoTip
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Parcours d'inscription : un écran par étape, état tenu par l'appelant.
 * Les étapes de compte et la fin du parcours parlent au serveur via [account].
 */
@Suppress("CyclomaticComplexMethod") // Un cas par étape du parcours, chacun court.
@Composable
fun OnboardingFlow(
    state: OnboardingState,
    today: LocalDate,
    account: AccountService,
    onChange: (OnboardingState) -> Unit,
    onExit: () -> Unit,
    onSignIn: () -> Unit,
    /** Connexion Apple ou Google depuis le formulaire de compte : l'appelant choisit l'écran suivant. */
    onSignedIn: (SignedInUser) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var serverError by remember(state.step) { mutableStateOf<String?>(null) }
    var notice by remember(state.step) { mutableStateOf<String?>(null) }
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        serverError = null
        notice = null
        scope.launch {
            try {
                block()
            } catch (e: AccountException) {
                serverError = e.describe()
            } finally {
                busy = false
            }
        }
    }
    val back = { onChange(state.back()) }
    val next = { onChange(state.next()) }

    // Le selfie est pris avant que le profil existe ; il part à la fin du parcours, une fois le profil créé.
    val gesture = remember { SelfieGestures.random() }
    var selfie by remember { mutableStateOf<MediaFile?>(null) }
    val openCamera = rememberSelfieCamera { file ->
        if (file != null) {
            run {
                selfie = prepareImage(file) ?: throw AccountException(Res.string.err_photo_unreadable)
            }
        }
    }

    when (state.step) {
        OnboardingStep.Account -> StepScaffold(
            state, today, onBack = onExit, busy = busy,
            title = stringResource(Res.string.onb_account_title),
            subtitle = stringResource(Res.string.onb_visible_note),
            primaryLabel = stringResource(Res.string.onb_create_account),
            onPrimary = {
                run {
                    val birth = state.birthDate() ?: return@run
                    val outcome = account.signUp(state.email, state.password, state.firstName, birth)
                    onChange(
                        if (outcome == SignUpOutcome.NeedsCode) state.copy(step = OnboardingStep.EmailCode, code = "")
                        else state.copy(step = OnboardingStep.Selfie, accountCreated = true, password = ""),
                    )
                }
            },
            secondaryLabel = stringResource(Res.string.onb_have_account),
            onSecondary = onSignIn,
            problem = serverError ?: state.accountProblem(today).takeIf { state.hasStartedAccount() }?.text(),
        ) {
            SocialButtons(
                account = account,
                busy = busy,
                onBusy = { busy = it },
                onSignedIn = onSignedIn,
                onError = { serverError = it },
            )
            AccountForm(state, onChange)
        }

        OnboardingStep.EmailCode -> StepScaffold(
            state, today, onBack = back, busy = busy,
            title = stringResource(Res.string.onb_code_title),
            subtitle = stringResource(Res.string.onb_code_subtitle, state.email.trim()),
            primaryLabel = stringResource(Res.string.onb_validate),
            onPrimary = {
                run {
                    account.confirmCode(state.email, state.code)
                    val user = account.restore()
                    onChange(
                        if (user != null) state.resumeFor(
                            user,
                        ) else state.copy(
                            step = OnboardingStep.Selfie,
                            accountCreated = true,
                            password = "",
                            code = "",
                        ),
                    )
                }
            },
            secondaryLabel = stringResource(Res.string.onb_resend_code),
            onSecondary = { run { account.resendCode(state.email); notice = getString(Res.string.onb_code_resent) } },
            headerLabel = stringResource(Res.string.onb_confirmation),
            problem = serverError,
            notice = notice,
        ) {
            KikoTextField(
                value = state.code,
                onValueChange = { onChange(state.copy(code = it.filter(Char::isDigit).take(8))) },
                label = stringResource(Res.string.onb_code_label),
                placeholder = "123456",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            KikoMascotNote(stringResource(Res.string.onb_code_expires))
        }

        OnboardingStep.Identity -> StepScaffold(
            state, today, onBack = back, busy = busy, onPrimary = next,
            title = stringResource(Res.string.onb_identity_title),
            subtitle = stringResource(Res.string.onb_identity_subtitle),
            problem = state.identityProblem(today).takeIf { state.hasStartedIdentity() }?.text(),
            secondaryLabel = stringResource(Res.string.me_sign_out),
            onSecondary = { run { account.signOut(); onExit() } },
        ) { IdentityForm(state, onChange) }

        OnboardingStep.Selfie -> StepScaffold(
            state, today, onBack = back, busy = busy,
            title = stringResource(Res.string.onb_selfie_title),
            subtitle = stringResource(Res.string.onb_selfie_subtitle),
            primaryLabel = when {
                openCamera == null || selfie != null -> stringResource(Res.string.common_continue)
                else -> stringResource(Res.string.onb_take_selfie)
            },
            onPrimary = if (openCamera == null || selfie != null) next else openCamera,
            secondaryLabel = when {
                openCamera == null -> null
                selfie != null -> stringResource(Res.string.onb_retake_photo)
                else -> stringResource(Res.string.common_later)
            },
            onSecondary = if (selfie != null && openCamera != null) openCamera else next,
            headerLabel = stringResource(Res.string.onb_security),
            problem = serverError,
        ) { SelfieExplainer(gesture = gesture, taken = selfie != null, hasCamera = openCamera != null) }

        OnboardingStep.NativeLanguage -> StepScaffold(
            state, today, onBack = back, busy = busy, onPrimary = next,
            title = stringResource(Res.string.onb_native_title),
            subtitle = stringResource(Res.string.onb_native_subtitle),
        ) {
            MultiLanguageChoices(selected = state.nativeLanguages) { code ->
                val nextSet = if (code in state.nativeLanguages) {
                    state.nativeLanguages - code
                } else {
                    state.nativeLanguages + code
                }
                onChange(
                    state.copy(
                        nativeLanguages = nextSet,
                        targetLanguage = state.targetLanguage?.takeUnless { it in nextSet },
                    ),
                )
            }
        }

        OnboardingStep.TargetLanguage -> StepScaffold(
            state, today, onBack = back, busy = busy, onPrimary = next,
            title = stringResource(Res.string.onb_target_title),
            subtitle = stringResource(Res.string.onb_target_subtitle),
        ) {
            LanguageChoices(selected = state.targetLanguage, disabled = state.nativeLanguages) {
                onChange(state.copy(targetLanguage = it))
            }
        }

        OnboardingStep.Level -> StepScaffold(
            state, today, onBack = back, busy = busy, onPrimary = next,
            title = stringResource(Res.string.onb_level_title, languageName(state.targetLanguage)),
            subtitle = stringResource(Res.string.onb_level_subtitle),
        ) { LevelForm(state, onChange) }

        OnboardingStep.City -> StepScaffold(
            state, today, onBack = back, busy = busy, onPrimary = next,
            title = stringResource(Res.string.onb_city_title),
            subtitle = stringResource(Res.string.onb_city_subtitle),
        ) { CityForm(state, onChange) }

        OnboardingStep.Interests -> StepScaffold(
            state, today, onBack = back, busy = busy,
            title = stringResource(Res.string.onb_interests_title),
            subtitle = stringResource(Res.string.onb_interests_subtitle, MinInterests),
            primaryLabel = stringResource(Res.string.onb_finish),
            onPrimary = {
                run {
                    val profile = state.toNewProfile(TimeZone.currentSystemDefault().id)
                        ?: throw AccountException(Res.string.err_missing_answer)
                    account.saveProfile(profile)
                    // Le selfie ne bloque pas l'inscription : s'il ne part pas, le profil reste « non vérifié ».
                    selfie?.let { photo ->
                        runCatching { account.submitSelfie(photo, gesture) }.onSuccess { selfie = null }
                    }
                    onChange(state.next())
                }
            },
            problem = serverError,
        ) { InterestsForm(state, onChange) }

        OnboardingStep.Done -> HomeScreen(
            firstName = state.firstName,
            onSignOut = { run { account.signOut(); onExit() } },
        )
    }
}

private fun OnboardingState.hasStartedIdentity(): Boolean =
    firstName.isNotEmpty() || birthYear.isNotEmpty() || acceptedTerms

private fun OnboardingState.hasStartedAccount(): Boolean =
    firstName.isNotEmpty() || birthYear.isNotEmpty() || email.isNotEmpty() || acceptedTerms

@Composable
private fun languageName(code: String?): String =
    code?.let { Languages.byCode(it)?.inSentence() } ?: stringResource(Res.string.onb_language_fallback)

@Composable
private fun StepScaffold(
    state: OnboardingState,
    today: LocalDate,
    onBack: () -> Unit,
    busy: Boolean,
    title: String,
    subtitle: String,
    onPrimary: () -> Unit,
    primaryLabel: String = stringResource(Res.string.common_continue),
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    headerLabel: String? = null,
    problem: String? = null,
    notice: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .kikoFormFrame()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        KikoStepHeader(
            current = state.step.number,
            total = OnboardingStep.COUNTED_STEPS,
            onBack = onBack,
            label = headerLabel,
        )
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            KikoScreenTitle(title, subtitle = subtitle)
            content()
        }
        if (problem != null) {
            Text(
                problem,
                style = Kiko.type.captionStrong,
                color = Kiko.colors.error,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        } else if (notice != null) {
            Text(
                notice,
                style = Kiko.type.captionStrong,
                color = Kiko.colors.ok,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        KikoButton(
            if (busy) stringResource(Res.string.common_one_moment) else primaryLabel,
            onClick = onPrimary,
            enabled = state.canContinue(today) && !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (secondaryLabel != null) {
            KikoLinkButton(
                secondaryLabel,
                { if (!busy) onSecondary() },
                Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun AccountForm(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    NameAndBirthFields(state, onChange)
    KikoTextField(
        value = state.email,
        onValueChange = { onChange(state.copy(email = it.trim())) },
        label = stringResource(Res.string.onb_email),
        placeholder = stringResource(Res.string.onb_email_placeholder),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    KikoTextField(
        value = state.password,
        onValueChange = { onChange(state.copy(password = it.take(72))) },
        label = stringResource(Res.string.onb_password),
        placeholder = stringResource(Res.string.onb_password_placeholder),
        password = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    TermsRow(state, onChange)
}

/** Comptes Apple et Google : seulement ce que le fournisseur ne donne pas (et qu'on ne lui demande pas). */
@Composable
private fun IdentityForm(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    NameAndBirthFields(state, onChange)
    TermsRow(state, onChange)
    KikoMascotNote(stringResource(Res.string.onb_email_private))
}

@Composable
private fun TermsRow(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    KikoCheckRow(
        checked = state.acceptedTerms,
        onCheckedChange = { onChange(state.copy(acceptedTerms = it)) },
        text = stringResource(Res.string.onb_accept_terms),
    )
    val links = LocalUriHandler.current
    KikoLinkButton(stringResource(Res.string.onb_read_privacy), { links.openUri(PRIVACY_POLICY_URL) })
}

@Composable
private fun NameAndBirthFields(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    KikoTextField(
        value = state.firstName,
        onValueChange = { onChange(state.copy(firstName = it.take(40))) },
        label = stringResource(Res.string.onb_first_name),
        placeholder = stringResource(Res.string.onb_first_name_placeholder),
        modifier = Modifier.fillMaxWidth(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(stringResource(Res.string.onb_birth_date), style = Kiko.type.captionStrong, color = Kiko.colors.mid)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DigitsField(
                state.birthDay,
                stringResource(Res.string.onb_dd),
                2,
                Modifier.weight(1f),
            ) { onChange(state.copy(birthDay = it)) }
            DigitsField(
                state.birthMonth,
                stringResource(Res.string.onb_mm),
                2,
                Modifier.weight(1f),
            ) { onChange(state.copy(birthMonth = it)) }
            DigitsField(
                state.birthYear,
                stringResource(Res.string.onb_yyyy),
                4,
                Modifier.weight(1.6f),
            ) { onChange(state.copy(birthYear = it)) }
        }
    }
}

@Composable
private fun DigitsField(value: String, placeholder: String, max: Int, modifier: Modifier, onValue: (String) -> Unit) {
    KikoTextField(
        value = value,
        onValueChange = { onValue(it.filter(Char::isDigit).take(max)) },
        placeholder = placeholder,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

/**
 * Gestes demandés pour le selfie, tirés au hasard : une photo trouvée ailleurs ne les montre pas.
 * La clé (en français) part au serveur pour l'équipe de vérification ; l'écran montre sa traduction.
 */
private val SelfieGestureNames = mapOf(
    "main levée" to Res.string.gesture_hand_up,
    "pouce levé" to Res.string.gesture_thumb_up,
    "deux doigts en V" to Res.string.gesture_v,
    "main sur la joue" to Res.string.gesture_hand_cheek,
    "index sur le nez" to Res.string.gesture_finger_nose,
)
private val SelfieGestures = SelfieGestureNames.keys.toList()

@Composable
private fun SelfieExplainer(gesture: String, taken: Boolean, hasCamera: Boolean) {
    KikoStepList(
        listOf(
            KikoStep(
                stringResource(
                    Res.string.selfie_step_gesture,
                    SelfieGestureNames[gesture]?.let { stringResource(it) } ?: gesture,
                ),
                if (taken) KikoStepState.Done else KikoStepState.Current,
            ),
            KikoStep(
                stringResource(Res.string.selfie_step_team),
                if (taken) KikoStepState.Current else KikoStepState.Todo,
            ),
            KikoStep(stringResource(Res.string.selfie_step_badge), KikoStepState.Todo),
        ),
    )
    when {
        !hasCamera -> KikoTip(
            stringResource(Res.string.selfie_no_camera),
        )
        taken -> KikoTip(
            stringResource(Res.string.selfie_taken),
        )
        else -> KikoTip(stringResource(Res.string.selfie_do_gesture))
    }
}

@Composable
private fun LanguageChoices(selected: String?, disabled: Set<String>, onSelect: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    KikoSearchField(
        query,
        { query = it },
        Modifier.fillMaxWidth(),
        placeholder = stringResource(Res.string.onb_language_search),
    )
    // Toutes les langues et dialectes : français et indonésien d'abord, puis par nom.
    val shown = Languages.sorted().filter { it.matches(query) }
    Column {
        shown.forEach { language ->
            val isDisabled = language.code in disabled
            KikoSelectRow(
                text = language.displayName(),
                detail = if (isDisabled) stringResource(Res.string.onb_your_native) else language.nativeName,
                flag = language.code,
                selected = language.code == selected,
                enabled = !isDisabled,
                onClick = { onSelect(language.code) },
            )
        }
    }
}

@Composable
private fun MultiLanguageChoices(selected: Set<String>, onToggle: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    KikoSearchField(
        query,
        { query = it },
        Modifier.fillMaxWidth(),
        placeholder = stringResource(Res.string.onb_language_search),
    )
    val shown = Languages.sorted().filter { it.matches(query) }
    Column {
        shown.forEach { language ->
            KikoSelectRow(
                text = language.displayName(),
                detail = language.nativeName,
                flag = language.code,
                selected = language.code in selected,
                onClick = { onToggle(language.code) },
            )
        }
    }
}

@Composable
private fun LevelForm(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    val levels = listOf(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1, CefrLevel.B2, CefrLevel.C1)
    KikoLevelPicker(
        levels = levels.map { it.name },
        selected = state.level.name,
        onSelect = { name -> onChange(state.copy(level = CefrLevel.valueOf(name))) },
    )
    Text(stringResource(levelDescription(state.level)), style = Kiko.type.body, color = Kiko.colors.mid)
    KikoSectionLabel(stringResource(Res.string.onb_when_mistake), Modifier.padding(top = 8.dp))
    CorrectionPreference.entries.forEach { pref ->
        KikoRadioOption(
            text = stringResource(pref.label),
            detail = stringResource(pref.detail),
            selected = state.correction == pref,
            onClick = { onChange(state.copy(correction = pref)) },
        )
    }
    KikoMascotNote(stringResource(Res.string.onb_correction_note))
}

private fun levelDescription(level: CefrLevel): StringResource = when (level) {
    CefrLevel.A1 -> Res.string.level_a1
    CefrLevel.A2 -> Res.string.level_a2
    CefrLevel.B1 -> Res.string.level_b1
    CefrLevel.B2 -> Res.string.level_b2
    CefrLevel.C1, CefrLevel.C2 -> Res.string.level_c1
}

@Composable
private fun CityForm(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    KikoButton(
        stringResource(Res.string.onb_use_location),
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
        style = KikoButtonStyle.Soft,
    )
    KikoTextField(
        value = state.city,
        onValueChange = { onChange(state.copy(city = it.take(60))) },
        label = stringResource(Res.string.onb_city),
        placeholder = stringResource(Res.string.onb_city_placeholder),
        modifier = Modifier.fillMaxWidth(),
    )
    KikoSectionLabel(stringResource(Res.string.onb_what_others_see), Modifier.padding(top = 8.dp))
    KikoRadioOption(
        text = state.city.trim().let {
            if (it.isEmpty()) stringResource(
                Res.string.onb_my_city,
            ) else stringResource(Res.string.onb_my_city_named, it)
        },
        selected = state.showCity,
        onClick = { onChange(state.copy(showCity = true)) },
    )
    KikoRadioOption(
        text = stringResource(Res.string.onb_only_country),
        selected = !state.showCity,
        onClick = { onChange(state.copy(showCity = false)) },
    )
}

@Composable
private fun InterestsForm(state: OnboardingState, onChange: (OnboardingState) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InterestChoices.forEach { interest ->
            KikoChip(
                text = interestLabel(interest),
                selected = interest in state.interests,
                onClick = { onChange(state.toggleInterest(interest)) },
            )
        }
    }
    val n = state.interests.size
    KikoMascotNote(
        if (n < MinInterests) {
            pluralStringResource(Res.plurals.onb_interests_left, n, n, MinInterests - n)
        } else {
            stringResource(Res.string.onb_interests_done, n)
        },
    )
}

/** Accueil après l'inscription ou la connexion, en attendant les écrans Partenaires et Discussions. */
@Composable
fun HomeScreen(
    firstName: String,
    onSignOut: (() -> Unit)? = null,
    onGreet: () -> Unit = {},
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val c = Kiko.colors
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(
            rememberScrollState(),
        ).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp + bottomPadding),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        KikoScreenTitle(
            stringResource(Res.string.home_welcome, firstName.trim()),
            subtitle = stringResource(Res.string.home_subtitle),
        )
        KikoCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KikoMascot(size = 52.dp)
                Column {
                    Text(
                        stringResource(Res.string.home_first_steps),
                        style = Kiko.type.name.copy(fontWeight = FontWeight.ExtraBold),
                        color = c.ink,
                    )
                    Text(stringResource(Res.string.home_progress), style = Kiko.type.micro, color = c.mid)
                }
            }
            KikoStepList(
                listOf(
                    KikoStep(stringResource(Res.string.home_step_profile), KikoStepState.Done),
                    KikoStep(stringResource(Res.string.home_step_greet), KikoStepState.Current),
                    KikoStep(stringResource(Res.string.home_step_question), KikoStepState.Todo),
                ),
                trailing = { i -> if (i == 1) KikoButton(
                    stringResource(Res.string.common_greet),
                    onGreet,
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.Sun,
                ) },
            )
        }
        KikoQuestionOfDay(stringResource(Res.string.home_question), onAnswer = {})
        KikoTip(stringResource(Res.string.home_tip))
        if (onSignOut != null) KikoLinkButton(
            stringResource(Res.string.me_sign_out),
            onSignOut,
            Modifier.align(Alignment.CenterHorizontally),
            color = c.mid,
        )
    }
}
