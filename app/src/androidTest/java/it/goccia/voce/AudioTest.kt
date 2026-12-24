package it.goccia.voce

import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test

class AudioTest {
    @Test fun completedSegmentsReuseTwoBuffers() {
        var index = 0
        val buffers = mutableSetOf<ShortArray>()
        val segments = AudioSegments { pcm,count ->
            buffers.add(pcm)
            for (i in 0 until count) {
                if (pcm[i] != (index+i).toShort()) fail("Reordered sample at ${index+i}")
            }
            index += count
            recycle(pcm)
        }
        for (second in 0 until LIMIT) {
            appendSecond(segments,second)
        }
        segments.finish()
        assertEquals(RATE*LIMIT,index)
        assertEquals(2,buffers.size)
    }

    private fun appendSecond(segments: AudioSegments,second:Int) {
        segments.append(ShortArray(RATE) { (it+second*RATE).toShort() },RATE)
    }

    @Test fun thresholdsAndExtremes() {
        val pcm = ShortArray(65536) { (it-32768).toShort() }
        val out = FloatArray(pcm.size)
        assertEquals(65536-197, Audio.normalize(pcm,out))
        assertArrayEquals(FloatArray(pcm.size) { pcm[it]/32768f },out,0f)
        val low = shortArrayOf(-99,-98,98,99,0)
        val expected = (sqrt(low.sumOf { it.toDouble()*it }/low.size)/4200).toFloat()
        assertEquals(expected,Audio.amplitude(low,low.size),.000001f)
        if (BloodAudio.available) {
            assertEquals(65536-197,BloodAudio.normalize(pcm,out))
            assertEquals(expected,BloodAudio.amplitude(low,low.size),.000001f)
        }
    }

    @Test fun segmentationPreservesEverySample() {
        val original = ShortArray(RATE*LIMIT) { (it*4837).toShort() }
        original.fill(0,20*RATE-800,20*RATE+800)
        val chunks = mutableListOf<Pair<ShortArray,Int>>()
        val segments = AudioSegments { a,n -> chunks.add(a to n) }
        val block = ShortArray(480)
        for (i in original.indices step 480) {
            original.copyInto(block,0,i,i+480)
            segments.append(block,480)
        }
        assertTrue(chunks.isNotEmpty())
        segments.finish()
        assertEquals(20*RATE,chunks.first().second)
        var start = 0
        for ((pcm,n) in chunks) {
            val expected = if (original.size-start <= 25*RATE) original.size else
                (start+18*RATE..start+24*RATE step 800).minBy { p ->
                    (p-800 until p+800).sumOf { abs(original[it].toInt()) }
                }
            assertEquals(expected-start,n)
            assertArrayEquals(original.copyOfRange(start,expected),pcm.copyOf(n))
            start = expected
        }
        assertEquals(original.size,start)
        if (BloodAudio.available) {
            val offset = 18*RATE-800
            assertEquals(20*RATE-offset,BloodAudio.pause(original,offset,6*RATE+1600,800))
        }
    }

    @Test fun shortAndSilentInput() {
        val lengths = mutableListOf<Int>()
        for (n in listOf(3999,4000,25*RATE,25*RATE+1)) {
            val segments = AudioSegments { _,count -> lengths.add(count) }
            for (i in 0 until n step RATE) segments.append(ShortArray(RATE),minOf(RATE,n-i))
            segments.finish()
        }
        assertEquals(listOf(4000,25*RATE,18*RATE,7*RATE+1),lengths)
    }
}
