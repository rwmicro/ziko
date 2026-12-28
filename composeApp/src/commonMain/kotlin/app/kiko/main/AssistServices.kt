package app.kiko.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import app.kiko.data.BalanceService
import app.kiko.data.CallAssistService
import app.kiko.data.DemoBalanceService
import app.kiko.data.DemoCallAssistService
import app.kiko.data.DemoGoldenSlotService
import app.kiko.data.DemoThreeRegistersService
import app.kiko.data.DemoToneTranslateService
import app.kiko.data.DemoTranslator
import app.kiko.data.GoldenSlotService
import app.kiko.data.LocalBalance
import app.kiko.data.LocalCallAssist
import app.kiko.data.LocalGoldenSlot
import app.kiko.data.LocalThreeRegisters
import app.kiko.data.LocalToneTranslate
import app.kiko.data.SupabaseBalanceService
import app.kiko.data.SupabaseCallAssistService
import app.kiko.data.SupabaseGoldenSlotService
import app.kiko.data.SupabaseThreeRegistersService
import app.kiko.data.SupabaseToneTranslateService
import app.kiko.data.SupabaseTranslator
import app.kiko.data.ThreeRegistersService
import app.kiko.data.ToneTranslateService
import app.kiko.feed.LocalRemoteTranslator
import app.kiko.feed.Translator
import io.github.jan.supabase.SupabaseClient

/** Les aides à l'écriture et à l'appel, lues loin dans les écrans par des CompositionLocal. */
@Immutable
class AssistServices(
    /** Traduire par le serveur quand le téléphone ne sait pas (voir HybridTranslator). */
    val translator: Translator,
    val registers: ThreeRegistersService,
    val goldenSlot: GoldenSlotService,
    val callAssist: CallAssistService,
    val balance: BalanceService,
    val tone: ToneTranslateService,
) {
    companion object {
        fun supabase(client: SupabaseClient): AssistServices =
            AssistServices(
                translator = SupabaseTranslator(client),
                registers = SupabaseThreeRegistersService(client),
                goldenSlot = SupabaseGoldenSlotService(client),
                callAssist = SupabaseCallAssistService(client),
                balance = SupabaseBalanceService(client),
                tone = SupabaseToneTranslateService(client),
            )

        fun demo(): AssistServices =
            AssistServices(
                translator = DemoTranslator(),
                registers = DemoThreeRegistersService(),
                goldenSlot = DemoGoldenSlotService(),
                callAssist = DemoCallAssistService(),
                balance = DemoBalanceService(),
                tone = DemoToneTranslateService(),
            )
    }
}

@Composable
fun ProvideAssist(services: AssistServices, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalRemoteTranslator provides services.translator,
        LocalThreeRegisters provides services.registers,
        LocalGoldenSlot provides services.goldenSlot,
        LocalCallAssist provides services.callAssist,
        LocalBalance provides services.balance,
        LocalToneTranslate provides services.tone,
        content = content,
    )
}
