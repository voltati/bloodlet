package it.goccia.voce

import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.inspector.WindowInspector
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class EditorTest {
    @Test fun overlayAndInsertion() {
        val runner=InstrumentationRegistry.getInstrumentation()
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("fixture")=="true")
        org.junit.Assume.assumeTrue(Build.VERSION.SDK_INT>=29)
        val app=runner.targetContext.applicationContext as Goccia
        val pkg=runner.context.packageName
        val id=SystemClock.elapsedRealtimeNanos().toString()
        fun editor(content:String):InsertService.Snapshot {
            val until=SystemClock.uptimeMillis()+6000
            while(SystemClock.uptimeMillis()<until) {
                val snap=app.inserter?.snapshot()
                if(snap!=null && snap.node.packageName==pkg && snap.node.contentDescription==id && snap.content==content)
                    return snap
                SystemClock.sleep(80)
            }
            error("Editor fixture missing, connected=${app.inserter!=null}")
        }
        val activity=runner.startActivitySync(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val originalHold=app.s[4]
        try {
            val deadline=SystemClock.uptimeMillis()+6000
            while(app.inserter==null && SystemClock.uptimeMillis()<deadline) SystemClock.sleep(50)
            assertNotNull(app.inserter)
            runner.runOnMainSync { if(app.s[8]==0f) app.event(37) }
            app.startActivity(Intent().setClassName(pkg,"it.goccia.voce.EditorFixture")
                .putExtra("instance",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            val empty=editor("")
            val service=checkNotNull(app.inserter)
            assertEquals("Messaggio",empty.node.text.toString())
            assertTrue(service.insert(empty,"Questo è un test."))
            val first=editor("Questo è un test.")
            assertFalse(service.insert(empty,"Non sovrascrivere"))
            assertTrue(service.insert(first,"Seconda frase."))
            editor("Questo è un test. Seconda frase.")
            val ready=SystemClock.uptimeMillis()+4000
            var overlay:LiquidButton?=null
            while(overlay==null && SystemClock.uptimeMillis()<ready) {
                SystemClock.sleep(50)
                runner.runOnMainSync {
                    if(app.bubble!=null && app.s[25]==1f && app.s[20]==0f)
                        overlay=WindowInspector.getGlobalWindowViews().filterIsInstance<LiquidButton>()
                            .firstOrNull { it.isAttachedToWindow && it.isShown && it.width>0 && it.height>0 }
                }
            }
            runner.runOnMainSync {
                assertNotNull("Missing floating button on the focused editor",overlay)
                if(app.s[4]==0f) app.event(30)
            }
            val down=SystemClock.uptimeMillis()
            fun pointer(action:Int,dy:Float=0f) {
                runner.runOnMainSync {
                    val view=overlay!!
                    val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,view.width/2f,view.height/2f+dy,0)
                    try { assertTrue(view.dispatchTouchEvent(e)) } finally { e.recycle() }
                }
            }
            fun awaitState(predicate:()->Boolean) {
                val timeout=SystemClock.uptimeMillis()+6000
                while(SystemClock.uptimeMillis()<timeout) {
                    var ready=false
                    runner.runOnMainSync { ready=predicate() }
                    if(ready) return
                    SystemClock.sleep(30)
                }
                fail("Timed out waiting for overlay session")
            }
            pointer(MotionEvent.ACTION_DOWN)
            awaitState { app.s[10]==1f && app.s[21]==1f && app.s[11]>=1f }
            val dy=-80f*app.resources.displayMetrics.density
            pointer(MotionEvent.ACTION_MOVE,dy)
            runner.runOnMainSync { assertEquals(1f,app.s[22]) }
            pointer(MotionEvent.ACTION_UP,dy)
            awaitState { app.s[10]==0f }
            editor("Questo è un test. Seconda frase.")
            runner.runOnMainSync {
                if(app.s[4]!=originalHold) app.event(30)
                assertTrue(overlay!!.performClick())
                assertEquals(1f,app.s[21])
                assertEquals(1f,app.s[10])
            }
            SystemClock.sleep(350)
            runner.runOnMainSync { assertEquals(1f,app.s[10]); assertTrue(overlay!!.performLongClick()) }
        } finally {
            runner.runOnMainSync {
                if(app.s[10]==1f) app.event(52)
                if(app.s[4]!=originalHold) app.event(30)
                app.event(60)
                activity.finish()
            }
        }
    }
}
