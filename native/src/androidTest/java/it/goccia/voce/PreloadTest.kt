package it.goccia.voce

import android.content.Intent
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class PreloadTest {
    private val runner=InstrumentationRegistry.getInstrumentation()
    private val app=runner.targetContext.applicationContext as Goccia
    private val args=InstrumentationRegistry.getArguments()
    private fun Any.field(key:String)=javaClass.getDeclaredField(key).let { it.isAccessible=true; it.get(this) }
    private val speech get()=(app.field("speech\$delegate") as Lazy<*>).value as Speech
    private fun until(description:String,condition:()->Boolean) {
        val deadline=SystemClock.uptimeMillis()+6000
        while(SystemClock.uptimeMillis()<deadline) {
            var ready=false
            runner.runOnMainSync { ready=condition() }
            if(ready) return
            SystemClock.sleep(30)
        }
        fail(description)
    }

    private fun verifyLoaded() {
        // A timer tick proves that AudioRecord has supplied a second of samples.
        until("No microphone samples") { app.s[11]>=1f }
        val worker=speech.field("worker") as ExecutorService
        val engine=speech.field("engine") as Recognizer
        val selected=Model.entries[app.s[3].toInt()]
        worker.submit {
            assertEquals(selected,engine.field("current"))
            val initial=engine.field("engine")
            assertNotNull(initial)
            engine.preload(selected)
            assertSame(initial,engine.field("engine"))
        }.get(20,TimeUnit.SECONDS)
        runner.runOnMainSync { assertEquals(1f,app.s[10]) }
    }

    @Test fun microphoneAndPreloadOverlap() {
        assumeTrue(args.getString("fixture")=="true")
        val activity=runner.startActivitySync(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val notes=app.prefs.getString("notes",null)
        try {
            runner.runOnMainSync { app.event(50); assertEquals(1f,app.s[10]) }
            verifyLoaded()
            runner.runOnMainSync { app.event(52) }
            until("Cancel did not finish") { app.s[10]==0f }
            assertEquals(notes,app.prefs.getString("notes",null))
        } finally {
            runner.runOnMainSync { if(app.s[10]==1f) app.event(52); activity.finish() }
        }
    }

    @Test fun holdPreloadsBeforeRelease() {
        assumeTrue(args.getString("fixture")=="true")
        val activity=runner.startActivitySync(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val oldHold=app.s[4]
        val notes=app.prefs.getString("notes",null)
        val point=IntArray(2)
        fun find(v:View):LiquidButton? {
            if(v is LiquidButton) return v
            if(v is ViewGroup) for(i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        var start=0L
        fun send(action:Int,dy:Float=0f) {
            val now=SystemClock.uptimeMillis()
            if(action==MotionEvent.ACTION_DOWN) start=now
            val e=MotionEvent.obtain(start,now,action,point[0].toFloat(),point[1]+dy,0)
            e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
            try { runner.sendPointerSync(e) } finally { e.recycle() }
            runner.waitForIdleSync()
        }
        try {
            runner.runOnMainSync { if(oldHold==0f) app.event(30) }
            until("Missing home button") {
                val v=find(activity.window.decorView) ?: return@until false
                v.getLocationOnScreen(point)
                point[0]+=v.width/2; point[1]+=v.height/2
                v.isShown && v.width>0 && v.height>0
            }
            // Quick taps must not start a hold session or preload a model.
            send(MotionEvent.ACTION_DOWN)
            send(MotionEvent.ACTION_UP)
            SystemClock.sleep(250)
            runner.runOnMainSync { assertEquals(0f,app.s[10]) }
            for(cancel in listOf(true,false)) {
                send(MotionEvent.ACTION_DOWN)
                until("Hold did not start recording") { app.s[10]==1f }
                verifyLoaded()
                val dy=if(cancel) -80f*app.resources.displayMetrics.density else 0f
                if(cancel) {
                    send(MotionEvent.ACTION_MOVE,dy)
                    runner.runOnMainSync { assertEquals(1f,app.s[22]) }
                }
                send(MotionEvent.ACTION_UP,dy)
                until("Hold did not finish") { app.s[10]==0f }
                assertEquals(cancel,speech.cancelled)
                if(cancel) assertEquals(notes,app.prefs.getString("notes",null))
            }
        } finally {
            runner.runOnMainSync {
                if(app.s[10]==1f) app.event(52)
                if(app.s[4]!=oldHold) app.event(30)
                activity.finish()
            }
        }
    }

    // Keep the entire first decode cold apart from the optional concurrent
    // model initialization. No warm-up inference or generated placeholder input.
    @Test fun stopToText() {
        assumeTrue(args.getString("bench")=="true")
        val model=Model.valueOf(args.getString("model")!!)
        val preload=args.getString("preload")=="true"
        val bytes=runner.context.assets.open("italiano.pcm").use { it.readBytes() }
        val pcm=ShortArray(bytes.size/2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
        val executor=Executors.newSingleThreadExecutor()
        val engine=Recognizer(app)
        fun report(key:String,value:Any)=runner.sendStatus(2,Bundle().apply { putString("goccia_$key",value.toString()) })
        try {
            val start=System.nanoTime()
            val preparation=executor.submit<Long> {
                if(preload) engine.preload(model)
                System.nanoTime()-start
            }
            val duration=pcm.size*1000000000L/RATE
            TimeUnit.NANOSECONDS.sleep(duration-(System.nanoTime()-start))
            val stop=System.nanoTime()
            val text=executor.submit<String> { engine.transcribe(pcm,pcm.size,model) }.get(30,TimeUnit.SECONDS)
            val done=System.nanoTime()
            assertTrue(text.isNotBlank())
            report("stop_to_text_ms",(done-stop)/1e6)
            report("recording_ms",(stop-start)/1e6)
            report("preload_ms",if(preload) preparation.get()/1e6 else 0.0)
            report("text_hash",text.hashCode())
            report("loaded_pss_kib",Debug.getPss())
        } finally {
            executor.execute { engine.release() }
            executor.shutdown()
            assertTrue(executor.awaitTermination(30,TimeUnit.SECONDS))
        }
    }
}
