package app.kiko.data

import app.kiko.device.CrashReport
import app.kiko.platformName
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** La réponse à « Comment s'est passé l'appel ? ». */
enum class CallFeeling(val wire: String) { Good("good"), Ok("ok"), Bad("bad") }

/** Ce qui aide à réparer Ziko : les plantages (anonymes, avec accord) et le ressenti des appels. */
interface FeedbackService {
    suspend fun reportCrash(report: CrashReport)

    suspend fun rateCall(callId: String, feeling: CallFeeling)
}

class SupabaseFeedbackService(private val client: SupabaseClient) : FeedbackService {
    override suspend fun reportCrash(report: CrashReport): Unit = guard {
        // « Android 16 », « iOS 26.1 », « iPadOS 26.1 »
        val system = platformName()
        client.postgrest.rpc(
            "report_crash",
            buildJsonObject {
                put("p_platform", if (system.startsWith("Android")) "android" else "ios")
                put("p_app_version", report.version)
                put("p_os_version", system.substringAfter(' ', ""))
                put("p_stack", report.stack)
            },
        )
    }

    override suspend fun rateCall(callId: String, feeling: CallFeeling): Unit = guard {
        client.postgrest.rpc(
            "rate_call",
            buildJsonObject {
                put("p_call", callId)
                put("p_feeling", feeling.wire)
            },
        )
    }

    @Suppress("TooGenericExceptionCaught") // supabase-kt lève des types variés selon la panne
    private inline fun guard(block: () -> Unit) = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw AccountException(friendlyMessage(e), e)
    }
}

class DemoFeedbackService : FeedbackService {
    override suspend fun reportCrash(report: CrashReport) = delay(DEMO_DELAY)

    override suspend fun rateCall(callId: String, feeling: CallFeeling) = delay(DEMO_DELAY)

    private companion object {
        const val DEMO_DELAY = 200L
    }
}
