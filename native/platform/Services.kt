package it.goccia.voce

import android.accessibilityservice.*
import android.app.*
import android.content.*
import android.graphics.*
import android.os.*
import android.view.*
import android.view.WindowManager.LayoutParams
import android.view.accessibility.*
import android.view.accessibility.AccessibilityNodeInfo.*

class InsertService:AccessibilityService() {
    private val app get()=application as Goccia
    private val check=Runnable {
        val node=focusedEditor()
        val keys=windows.firstOrNull { it.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        val keyboard=Rect().also { keys?.getBoundsInScreen(it) }
        val field=Rect().also { node?.getBoundsInScreen(it) }
        app.notifyCore(-62,floatArrayOf(keyboard.top.toFloat(),field.top.toFloat(),field.bottom.toFloat(),
            resources.displayMetrics.density,(node!=null).bit))
        app.bubble?.sync()
    }
    override fun onServiceConnected() { app.inserter=this; app.refresh(); resumeOverlay() }
    override fun onDestroy() {
        app.main.removeCallbacks(check); app.inserter=null; app.notifyCore(-42); app.refresh()
        super.onDestroy()
    }
    override fun onInterrupt() {}
    override fun onAccessibilityEvent(e:AccessibilityEvent?) {
        if(e!=null) resumeOverlay(e)
    }
    fun resumeOverlay(event:AccessibilityEvent?=null) {
        val p=floatArrayOf((app.bubble!=null).bit,app.s[23],(event!=null).bit,(event?.packageName==packageName).bit,0f,
            if(Build.VERSION.SDK_INT>=29) app.main.hasCallbacks(check).bit else -1f)
        if(event==null) p[1]=(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0).bit
        when(Core.call(-88,app.s,p)) {
            1 -> runCatching { startForegroundService(Intent(this,BubbleService::class.java)) }.onFailure { app.message(24) }
            2 -> app.main.postDelayed(check,p[4].toLong())
            4 -> { app.main.removeCallbacks(check); app.main.postDelayed(check,p[4].toLong()) }
            0 -> { app.main.removeCallbacks(check); app.bubble?.sync() }
        }
    }
    private fun field(n:AccessibilityNodeInfo,ready:Boolean):Int {
        val id=n.packageName?.toString().orEmpty()
        return Core.call(-86,floatArrayOf(id.isNotEmpty().bit,n.isEditable.bit,n.isEnabled.bit,n.isPassword.bit,
            n.isVisibleToUser.bit,n.isFocused.bit,app.s[9],(id in app.selected).bit,(id==packageName).bit,
            n.isShowingHintText.bit,ready.bit),Core.empty)
    }
    fun focusedEditor():AccessibilityNodeInfo?=runCatching {
        findFocus(FOCUS_INPUT)?.takeIf { field(it,true)>0 }
    }.getOrNull()
    @android.annotation.TargetApi(33)
    private fun connection(n:AccessibilityNodeInfo):InputMethod.AccessibilityInputConnection? {
        val ime=inputMethod ?: return null
        val info=ime.currentInputEditorInfo ?: return null
        val p=floatArrayOf(ime.currentInputStarted.bit,(info.packageName==n.packageName.toString()).bit,
            n.isPassword.bit,(info.inputType and 0xfff).toFloat())
        return ime.currentInputConnection?.takeIf { Core.call(-23,p,Core.empty)==1 }
    }
    @android.annotation.TargetApi(33)
    private fun InputMethod.AccessibilityInputConnection?.probe(stage:Float,selection:FloatArray=Core.empty):Int {
        val reply=this?.getSurroundingText(1,1,0)
        return Core.call(-87,floatArrayOf(stage,(reply!=null).bit,reply?.text?.isEmpty()?.bit ?: 0f,
            reply?.offset?.toFloat() ?: 0f),selection)
    }
    data class Snapshot(val node:AccessibilityNodeInfo,val content:String,val start:Int,val end:Int)
    fun snapshot():Snapshot? {
        val n=focusedEditor() ?: return null
        val old=when(field(n,n.refresh())) {
            1 -> n.text?.toString().orEmpty()
            2 -> ""
            else -> return null
        }
        val p=floatArrayOf(old.length.toFloat(),n.textSelectionStart.toFloat(),n.textSelectionEnd.toFloat(),
            (old==n.hintText?.toString()).bit,(Build.VERSION.SDK_INT>=33).bit,-2f)
        var result=Core.call(-24,p,Core.empty)
        if(result==2 && Build.VERSION.SDK_INT>=33) {
            result=connection(n).probe(0f,p)
        }
        return when(result) { 1->Snapshot(n,old,p[1].toInt(),p[2].toInt()); 3->Snapshot(n,"",0,0); else->null }
    }
    fun insert(before:Snapshot,text:String):Boolean {
        val now=snapshot() ?: return false
        val (n,old,a,b)=now
        val phrase=text.trim()
        fun String.unitAt(i:Int)=getOrNull(i)?.code?.toFloat() ?: 0f
        val p=floatArrayOf((before==now).bit,old.length.toFloat(),a.toFloat(),b.toFloat(),phrase.length.toFloat(),
            n.maxTextLength.toFloat(),(Build.VERSION.SDK_INT>=33).bit,old.unitAt(a-1),old.unitAt(a-2),
            phrase.unitAt(0),phrase.unitAt(1),phrase.unitAt(phrase.lastIndex),phrase.unitAt(phrase.lastIndex-1),
            old.unitAt(b),old.unitAt(b+1))
        val mode=Core.call(-25,p,Core.empty)
        if(mode !in 1..2) return false
        if(mode==2 && Build.VERSION.SDK_INT>=33) connection(n)?.let {
            if(it.probe(1f)!=1) return false
            it.commitText(phrase,1,null)
            when(it.probe(2f)) {
                2 -> return true
                1 -> {
                    val after=snapshot()
                    if(Core.call(-87,floatArrayOf(3f,(after?.node==before.node).bit,(after?.content==before.content).bit,
                        (after?.start==before.start).bit,(after?.end==before.end).bit),Core.empty)!=1) return false
                }
                else -> return false
            }
        }
        val next=old.replaceRange(a,b," ".repeat(p[0].toInt())+phrase+" ".repeat(p[1].toInt()))
        if(!n.performAction(ACTION_SET_TEXT,Bundle().apply { putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,next) })) return false
        if(p[2]>=0) runCatching { n.performAction(ACTION_SET_SELECTION,Bundle().apply {
            putInt(ACTION_ARGUMENT_SELECTION_START_INT,p[2].toInt())
            putInt(ACTION_ARGUMENT_SELECTION_END_INT,p[2].toInt())
        }) }
        return true
    }
}

class BubbleService:Service() {
    private val app get()=application as Goccia
    private val view by lazy { LiquidButton(this,true) }
    private lateinit var wm:WindowManager
    private val p=FloatArray(23)
    private val window=LayoutParams(LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT).apply { gravity=Gravity.TOP or Gravity.LEFT }
    override fun onBind(intent:Intent?)=null
    override fun onCreate() {
        super.onCreate()
        wm=app.inserter?.getSystemService(WindowManager::class.java) ?: return stopSelf()
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("bubble",ui(Core.string(1)),NotificationManager.IMPORTANCE_LOW))
        val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val launch=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),flags)
        val close=PendingIntent.getService(this,1,Intent(this,BubbleService::class.java).setAction("close"),flags)
        val notification=Notification.Builder(this,"bubble").setContentIntent(launch).setSmallIcon(R.drawable.wave)
            .setOngoing(true).setContentTitle(ui(Core.string(2))).setContentText(ui(Core.string(3)))
            .addAction(Notification.Action.Builder(null,ui(Core.string(4)),close).build()).build()
        try { startForeground(1,notification) } catch(e:SecurityException) { app.message(23); return stopSelf() }
        p[6]=app.prefs.getFloat("x",1f); p[7]=app.prefs.getFloat("y",.47f)
        view.drag={ dx,dy->
            p[8]=window.y.toFloat(); p[9]=dx; p[10]=dy
            if(Core.call(-28,app.s,p)==1) app.prefs.edit().putBoolean("follow",false).apply()
            sync()
        }
        app.bubble=this
        sync()
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="close") app.event(60)
        return START_NOT_STICKY
    }
    private fun windowEvent(stage:Float,active:Boolean):Int {
        p[21]=stage; p[22]=active.bit
        return Core.call(-89,app.s,p)
    }
    private fun detach(current:Boolean=true) {
        if(windowEvent(1f,current)!=1) return
        if(view.parent!=null) wm.removeViewImmediate(view)
        app.prefs.edit().putFloat("x",p[6]).putFloat("y",p[7]).apply()
    }
    fun sync() {
        val screen=resources.displayMetrics
        p[0]=screen.widthPixels.toFloat(); p[1]=screen.heightPixels.toFloat(); p[2]=screen.density
        p[5]=(Build.VERSION.SDK_INT>=33).bit
        if(Build.VERSION.SDK_INT>=30) p[3]=wm.currentWindowMetrics.windowInsets.getInsets(
            WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top.toFloat()
        val layout=windowEvent(0f,view.parent!=null)
        when(layout) {
            0 -> return stopSelf()
            1 -> {
                if(Build.VERSION.SDK_INT>=33) view.rootSurfaceControl?.setTouchableRegion(Region())
                view.hide { detach(app.bubble===this) }
                return
            }
            2,3 -> Unit
            else -> return
        }
        window.width=p[11].toInt(); window.height=p[12].toInt()
        window.x=p[13].toInt(); window.y=p[14].toInt()
        view.anchor=p[15]; view.sync()
        view.collapsed=if(layout==3) {
            { if(windowEvent(2f,app.bubble===this)==1) sync() }
        } else null
        try {
            val first=view.parent==null
            if(first) wm.addView(view,window) else wm.updateViewLayout(view,window)
            view.reveal(first)
            if(Build.VERSION.SDK_INT>=33) view.post {
                when(windowEvent(3f,view.isEnabled)) {
                    1 -> view.rootSurfaceControl?.setTouchableRegion(
                        Region(p[16].toInt(),p[17].toInt(),p[18].toInt(),p[19].toInt()))
                    2 -> view.rootSurfaceControl?.setTouchableRegion(null)
                }
            }
        } catch(e:WindowManager.BadTokenException) { stopSelf() } catch(e:SecurityException) { stopSelf() }
    }
    override fun onConfigurationChanged(c:android.content.res.Configuration) { super.onConfigurationChanged(c); sync() }
    override fun onDestroy() {
        app.bubble=null
        app.notifyCore(-65)
        if(::wm.isInitialized) detach()
        super.onDestroy()
    }
}
