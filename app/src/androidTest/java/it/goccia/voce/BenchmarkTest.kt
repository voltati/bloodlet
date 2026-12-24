package it.goccia.voce

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import android.os.Debug
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.system.measureNanoTime
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Run each method in a fresh instrumentation process. See benchmark.py. */
class BenchmarkTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val app = runner.targetContext.applicationContext as Goccia

    private fun report(metric: String, value: Any) {
        runner.sendStatus(2,Bundle().apply { putString("goccia_$metric",value.toString()) })
    }

    private fun memory(label:String) {
        val peak = File("/proc/self/status").readLines().first { it.startsWith("VmHWM:") }
        report("${label}_peak_rss_kib",peak.split(Regex("\\s+"))[1])
        report("${label}_pss_kib",Debug.getPss())
        report("${label}_native_kib",Debug.getNativeHeapAllocatedSize()/1024)
    }

    private fun allocated() = Debug.getRuntimeStat("art.gc.bytes-allocated").toLong()

    private fun enabled() {
        assumeTrue(args.getString("bench") == "true")
        if (args.getString("variant") != "original") {
            report("blood", BloodAudio.available)
            report("full", BloodAudio.full)
            assertEquals(args.getString("variant") != "off", BloodAudio.available)
            assertEquals(args.getString("variant") == "full", BloodAudio.full)
        }
    }

    private fun pcm(): ShortArray {
        val bytes = runner.context.assets.open("italiano.pcm").use { it.readBytes() }
        val shorts = ShortArray(bytes.size/2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return shorts
    }

    @Test fun whisper() = speech(Model.Whisper)
    @Test fun parakeet() = speech(Model.Parakeet)

    private fun speech(model: Model) {
        enabled()
        val audio = pcm()
        // Goccia 1.2 accepts AssetManager; run the same harness against the archived APK.
        val engine = if (args.getString("variant") == "original")
            Recognizer::class.java.getConstructor(AssetManager::class.java).newInstance(app.assets)
        else Recognizer(app)
        try {
            val words = "ciao oggi è una bella giornata grazie per il messaggio".split(" ")
            memory("initial")
            repeat(4) { i ->
                val text: String
                val cpu = android.os.Process.getElapsedCpuTime()
                val ns = measureNanoTime { text = engine.transcribe(audio, audio.size, model) }
                report("decode_${i}_cpu_ms",android.os.Process.getElapsedCpuTime()-cpu)
                val actual = Regex("\\p{L}+").findAll(text.lowercase()).map { it.value }.toSet()
                assertTrue(text, words.count { it in actual } >= 7)
                report("decode_${i}_ms",ns/1e6)
                report("text_hash",text.hashCode())
            }
            memory("loaded")
        } finally {
            engine.release()
            memory("released")
        }
    }

    @Test fun drawing() {
        enabled()
        memory("initial")
        runner.runOnMainSync {
            val view = LiquidButton(app,true)
            // Legacy miniatures start completely hidden until first reveal().
            // A zero-scale mesh short-circuits the software rasterizer.
            if (args.getString("visible")=="true" && args.getString("native")!="true") {
                view.javaClass.getDeclaredField("presence").apply { isAccessible=true }.setFloat(view,1f)
            }
            view.layout(0,0,840,204)
            val bitmap=Bitmap.createBitmap(840,204,Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            for (style in listOf(DropStyle.Metal,DropStyle.Pixel)) {
                view.style = style
                bitmap.eraseColor(0)
                runBatch("draw_${style.name}_us", 40) {
                    val saved=canvas.save()
                    try { view.draw(canvas) } finally { canvas.restoreToCount(saved) }
                }
                if(args.getString("visible")=="true") assertTrue(bitmap.getPixel(420,102) ushr 24 !=0)
            }
            if (Build.VERSION.SDK_INT >= 29) {
                val node = RenderNode("bubble")
                node.setPosition(0,0,840,204)
                for (style in DropStyle.entries) {
                    view.style = style
                    runBatch("record_${style.name}_us", 40) {
                        val recording = node.beginRecording()
                        try { view.draw(recording) } finally { node.endRecording() }
                    }
                    memory(style.name)
                }
                node.discardDisplayList()
            }
        }
    }

    private inline fun runBatch(metric:String, count:Int, work:()->Unit) {
        repeat(3*count) { work() }
        val before = allocated()
        val cpu = Debug.threadCpuTimeNanos()
        val samples = List(9) {
            measureNanoTime { repeat(count) { work() } } / (1000.0*count)
        }.sorted()
        report("${metric}_cpu",(Debug.threadCpuTimeNanos()-cpu)/(9000.0*count))
        report("${metric}_allocated_bytes",(allocated()-before)/(9*count))
        report(metric,samples[4])
    }

    @Test fun processing() {
        enabled()
        val clip = pcm()
        val audio = ShortArray(25*RATE) { clip[it%clip.size] }
        val samples = FloatArray(audio.size)
        val block = audio.copyOf(480)
        var checksum = 0L
        memory("initial")
        if (args.getString("variant") == "original") {
            runBatch("normalize_us", 10) {
                val floats = FloatArray(audio.size) { audio[it]/32768f }
                checksum += floats.count { abs(it) > .003f }
            }
            runBatch("pause_us", 20) {
                checksum += (18*RATE..24*RATE step RATE/20).minBy { p ->
                    (p-800 until p+800).sumOf { abs(audio[it].toInt()) }
                }
            }
            runBatch("level_us",500) {
                var power = 0.0
                for (i in block.indices) power += block[i].toDouble()*block[i]
                checksum += (sqrt(power/block.size)/4200).coerceIn(0.0,1.0).toFloat().toRawBits()
            }
        } else {
            runBatch("normalize_us", 10) { checksum += Audio.normalize(audio,FloatArray(samples.size)) }
            runBatch("pause_us", 20) { checksum += Audio.pause(audio) }
            runBatch("level_us", 500) { checksum += Audio.amplitude(block,block.size).toRawBits() }
        }
        report("checksum",checksum)
        memory("processed")
    }

    // Replay 30 ms AudioRecord blocks without microphone or wall-clock sleeps.
    // Consume segments immediately so that recognizer time is counted separately.
    @Test fun recording() {
        enabled()
        val clip = pcm()
        val block = ShortArray(480)
        val original = args.getString("variant") == "original"
        memory("initial")
        for (seconds in listOf(1,5,25,60,120,0)) {
            val label = if (seconds == 0) "silence25" else "clip$seconds"
            val n = (if (seconds == 0) 25 else seconds)*RATE
            var active = 0
            var level = 0f
            var chunks = 0
            val bytes = allocated()
            val cpu = Debug.threadCpuTimeNanos()
            val ns = measureNanoTime {
                val legacy = if (original) ShortArray(RATE*LIMIT) else null
                val segments = if (original) null else AudioSegments { input,count ->
                    if (Audio.normalize(input,FloatArray(count)) > 160) active++
                    chunks++
                    recycle(input)
                }
                var start = 0
                while (start < n) {
                    val count = minOf(n-start,block.size)
                    if (seconds == 0) block.fill(0)
                    else {
                        val pos = start%clip.size
                        val first = minOf(clip.size-pos,count)
                        clip.copyInto(block,0,pos,pos+first)
                        if (count > first) clip.copyInto(block,first,0,count-first)
                    }
                    if (legacy != null) {
                        block.copyInto(legacy,start,0,count)
                        var power = 0.0
                        for (i in start until start+count) power += legacy[i].toDouble()*legacy[i]
                        level += (sqrt(power/count)/4200).coerceIn(0.0,1.0).toFloat()
                    } else {
                        level += segments!!.replay(block,count)
                    }
                    start += count
                }
                if (legacy != null) {
                    start = 0
                    while (start < n) {
                        val end = if (n-start <= 25*RATE) n else
                            (start+18*RATE..start+24*RATE step 800).minBy { p ->
                                (p-800 until p+800).sumOf { abs(legacy[it].toInt()) }
                            }
                        val samples = FloatArray(end-start) { legacy[start+it]/32768f }
                        if (samples.count { abs(it) > .003f } > 160) active++
                        start = end
                        chunks++
                    }
                } else segments!!.finish()
            }
            val cpuNs = Debug.threadCpuTimeNanos()-cpu
            val delta = allocated()-bytes
            assertEquals(if (seconds == 0) 0 else chunks,active)
            report("${label}_ms",ns/1e6)
            report("${label}_cpu_ms",cpuNs/1e6)
            report("${label}_allocated_bytes",delta)
            report("${label}_level",level)
            report("${label}_chunks",chunks)
            memory(label)
        }
    }
}
