package app.kiko

import app.kiko.calls.SentenceAssembler
import app.kiko.calls.SpeechmaticsStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LiveTranscriptionTest {
    @Test
    fun cutsSentencesOnPunctuation() {
        val a = SentenceAssembler()
        assertEquals(emptyList(), a.addFinal("Wah"))
        assertEquals(listOf("Wah!"), a.addFinal("!"))
        assertEquals(listOf("Di Jogja kamu harus coba gudeg."), a.addFinal("Di Jogja kamu harus coba gudeg. Enak"))
        assertEquals("Enak banget", a.pending("banget"))
        assertEquals("Enak", a.flush())
        assertNull(a.flush())
    }

    @Test
    fun startRecognitionCarriesSettings() {
        val msg = SpeechmaticsStream.startRecognition("id", 48000, listOf("Ayu", "gudeg"))
        val config = msg["transcription_config"]!!.jsonObject
        assertEquals("id", config["language"]!!.jsonPrimitive.content)
        assertEquals("true", config["enable_partials"]!!.jsonPrimitive.content)
        assertEquals(2, config["additional_vocab"]!!.jsonArray.size)
        assertEquals("48000", msg["audio_format"]!!.jsonObject["sample_rate"]!!.jsonPrimitive.content)
    }
}
