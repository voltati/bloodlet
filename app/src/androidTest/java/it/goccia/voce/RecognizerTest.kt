package it.goccia.voce

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RecognizerTest {
    @Test fun italianParakeet() = italianSpeech(Model.Parakeet)
    @Test fun italianWhisper() = italianSpeech(Model.Whisper)

    private fun italianSpeech(model: Model) {
        val test = InstrumentationRegistry.getInstrumentation()
        val engine = Recognizer(test.targetContext)
        val bytes = test.context.assets.open("italiano.pcm").use { it.readBytes() }
        val pcm = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
        try {
            val text = engine.transcribe(pcm, pcm.size, model)
            Log.i("GocciaTest", "$model: $text")
            // Smoke test for the decoder and language detection; synthetic speech is imperfect.
            val words = "ciao oggi è una bella giornata grazie per il messaggio".split(" ")
            val actual = Regex("\\p{L}+").findAll(text.lowercase()).map { it.value }.toSet()
            assertTrue(text, words.count { it in actual } >= 7)
        } finally {
            engine.release()
        }
    }
}
