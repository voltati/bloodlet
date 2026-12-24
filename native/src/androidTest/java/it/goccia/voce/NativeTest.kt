package it.goccia.voce

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class NativeTest {
    private val runner=InstrumentationRegistry.getInstrumentation()
    private val app=runner.targetContext.applicationContext as Goccia

    @Test fun jniChecksBuffers() {
        val s=FloatArray(16)
        val samples=ShortArray(480)
        assertEquals(-1,Core.call(-16,s,s))
        assertEquals(0,Core.call(-16,s,Core.empty))
        assertEquals(-1,Core.block(s,samples,480,samples))
        assertEquals(-1,Core.block(s,samples,481,ShortArray(16000)))
        assertEquals(-1,BloodAudio.normalize(samples,FloatArray(481)))
        assertEquals(-1,BloodAudio.pause(samples,-1,480,10))
        assertEquals(0f,BloodAudio.amplitude(samples,480))
        assertEquals(0f,s[1])
    }

    @Test fun archiveAndSearch() {
        val old="""[{"model":"tiny","date":512,"text":"Prova \"Ciao\"\n⚽"}]"""
        val add=Core.process(1,old,"Caffè e tè",time=1709164800000,model=1)
        val rows=add.split('\u0000')
        assertEquals("Caffè e tè",rows[1])
        assertEquals("Whisper Tiny",rows[2])
        assertEquals("Prova \"Ciao\"\n⚽",rows[4])
        val reduced=Core.process(2,rows[0],arg=1).substringBefore('\u0000')
        assertEquals("Caffè e tè",Core.process(0,reduced).split('\u0000')[1])
        assertEquals("[]",Core.process(3,reduced).substringBefore('\u0000'))
        assertEquals("29 feb · 01:00",Core.process(4,arg=3600000,time=1709164800000))
        val apps=Core.process(11,"Alpha\u0000app.one\u0000Città\u0000app.two")
        assertEquals("app.two\u0000Città\u00001\u0000",Core.process(5,apps,"citta\u0000app.two"))
        assertEquals("",Core.process(12,"app.one","app.one",1))
        assertEquals("L’acqua, grazie.",Core.process(6,"L’\u0000acqua\u0000, grazie."))
    }

    @Test fun surfaces() {
        runner.runOnMainSync {
            for(mini in listOf(false,true)) {
                val bmp=Bitmap.createBitmap(840,if(mini) 204 else 620,Bitmap.Config.ARGB_8888)
                val canvas=Canvas(bmp)
                for(style in DropStyle.entries) {
                    // First frame of a new View, with no pending carousel transition.
                    val view=LiquidButton(app,mini)
                    view.layout(0,0,bmp.width,bmp.height)
                    view.style=style
                    bmp.eraseColor(0)
                    view.draw(canvas)
                    val center=bmp.getPixel(bmp.width/2,bmp.height/2)
                    assertTrue(style.name,center ushr 24 !=0)
                }
            }
        }
    }

    @Test fun carouselSettles() {
        val s=FloatArray(6900)
        val b=FloatArray(12000)
        s[4]=390f; s[5]=240f; s[7]=16f; s[8]=1f
        assertEquals(0,Core.call(-1,s,b))
        assertTrue(Core.call(-2,s,b)>0)
        for(i in 1..4) {
            s[0]=(i%4).toFloat()
            assertTrue(Core.call(-2,s,b)>0)
            assertTrue(s[46]>0)
            repeat(60) { s[6]+=16f; assertTrue(Core.call(-2,s,b)>0) }
            assertEquals(0f,s[46])
            assertEquals(1f,s[54])
        }
    }

    @Test fun screensAndSettings() {
        val state=FloatArray(160)
        val b=FloatArray(32768)
        state[13]=50f; state[19]=96f; state[9]=1f
        for(width in listOf(320f,395f,820f,1024f)) for(page in 0..8) {
            state[0]=page.toFloat(); state[16]=width; state[17]=700f
            state[31]=2.75f; state[32]=if(width==320f) 2f else 1f
            val n=Core.call(0,state,b)
            assertTrue(n in 3..b.size)
            assertTrue(b.take(n).all { it.isFinite() })
            var start=state[33].toInt()
            while(start<n) {
                assertTrue(b[start].toInt() in 11..16)
                assertTrue(b[start+3]>0)
                if(b[start]==16f) {
                    val old=b[start+4]
                    state[36]=start.toFloat(); state[37]=old+50f
                    assertEquals(1,Core.call(-35,state,b))
                    assertTrue(b[start+4]>=old+50f)
                }
                val next=b[start+9].toInt()
                assertTrue(next>start)
                start=next
            }
            assertEquals(n,start)
        }
        state[0]=0f
        assertEquals(2,Core.call(20,state,b))
        assertEquals(3f,state[1])
        assertEquals("Blood",Core.string(111,state))
        assertEquals(22,Core.call(24,state,b))
        assertEquals(0f,state[2])
        assertEquals(2,Core.call(21,state,b))
        assertEquals(0f,state[1])
    }

    @Test fun replayThroughQueue() {
        for(seconds in listOf(0,1,25,26,120)) {
            val s=FloatArray(64)
            val q=FloatArray(16)
            assertEquals(0,Core.call(-20,s,q))
            var expected=0
            val a=AudioSegments { pcm,n->
                q[13]=n.toFloat()
                assertEquals(expected++,Core.call(-31,q,cursor))
                recycle(pcm)
            }
            val block=ShortArray(480)
            for(i in 0 until seconds*RATE step 480) a.append(block,minOf(480,seconds*RATE-i))
            a.finish()
            assertEquals(expected,Core.call(-32,q,a.cursor))
            repeat(expected) { assertEquals(it+1,Core.call(-33,q,Core.empty)) }
            assertEquals(0,Core.call(-33,q,Core.empty))
            assertEquals(56,Core.call(-21,q,Core.empty))
            q[12]=0f
            assertEquals(54,Core.call(-21,q,Core.empty))
            q[5]=1f
            assertEquals(0,Core.call(-34,q,Core.empty))
            assertEquals(57,Core.call(-21,q,Core.empty))
        }
    }

    @Test fun historyLimitAndRecovery() {
        var archive="[]"
        repeat(55) { archive=Core.process(1,archive,"Test $it",time=it.toLong()).substringBefore('\u0000') }
        val notes=Core.process(0,archive).split('\u0000')
        assertEquals(152,notes.size)
        assertEquals("Test 54",notes[1])
        assertEquals("Test 5",notes[148])
        assertTrue(runCatching { Core.process(1,"[","Prova") }.isFailure)
        assertEquals("[]\u0000",Core.process(3,"["))
    }

    @Test fun modelsUseVerifiedCache() {
        for(model in listOf(Model.Parakeet, Model.Whisper)) {
            val paths=(if(model==Model.Parakeet) 40..43 else 45..47).map { Core.string(it) }
            val dir=checkNotNull(app.modelFiles(model,paths))
            assertTrue(paths.all { dir.resolve(it.substringAfter('/')).length()>0 })
            assertEquals(dir,app.modelFiles(model,paths))
        }
    }
}
