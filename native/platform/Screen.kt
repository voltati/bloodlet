package it.goccia.voce

import android.app.Activity
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.text.TextUtils
import android.text.TextWatcher
import android.text.Editable
import android.view.*
import android.widget.*

internal fun android.content.Context.ui(text:String):String =
    if(resources.configuration.locales[0].language=="it" || text.isEmpty()) text else Core.process(110,text)

class MainActivity: Activity() {
    private val app get()=application as Goccia
    private val d get()=resources.displayMetrics.density
    private val scroll:ScrollView by lazy { object:ScrollView(this) {
        override fun onMeasure(w:Int,h:Int) {
            val x=MeasureSpec.getSize(w)-paddingLeft-paddingRight
            val y=MeasureSpec.getSize(h)-paddingTop-paddingBottom
            if(x>0 && y>0 && (app.s[16]!=x/d || app.s[17]!=y/d || page<0)) render(x,y)
            super.onMeasure(w,h)
        }
    } }
    private val button by lazy { LiquidButton(this,false) }
    private val scene by lazy { CanvasHost(app) }
    private val font by lazy { resources.getFont(R.font.dmsans) }
    private var buffer=FloatArray(16384)
    private val root by lazy { object:FrameLayout(this) {
        override fun onDraw(canvas:Canvas) { scene.draw(canvas,buffer) }
    } }
    private var page=-1
    private var search:EditText?=null
    private val themeEditor by lazy { ThemeEditor(this,app) }
    fun openThemes()=themeEditor.library()
    fun chooseColor()=themeEditor.chooseColor()
    fun pickModel() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type="*/*"
        },701)
    }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        themeEditor.open(intent)
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode==RESULT_OK) data?.data?.let {
            if(requestCode==701) app.importModel(it) else themeEditor.fileResult(requestCode,it)
        }
    }
    override fun onCreate(saved:Bundle?) {
        super.onCreate(saved)
        root.setWillNotDraw(false)
        scroll.addView(root)
        scroll.setOnDragListener { _,e ->
            when(e.action) {
                DragEvent.ACTION_DRAG_STARTED -> page==2 && app.s[47]==0f
                DragEvent.ACTION_DROP -> {
                    val uri=e.clipData?.takeIf { it.itemCount==1 }?.getItemAt(0)?.uri
                    if(uri?.scheme!="content") false else {
                        app.importModel(uri,requestDragAndDropPermissions(e))
                        true
                    }
                }
                else -> true
            }
        }
        scroll.setOnApplyWindowInsetsListener { v,insets ->
            v.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,
                insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
            insets
        }
        setContentView(scroll)
        if(saved==null && intent.action==Intent.ACTION_VIEW) themeEditor.open(intent)
    }
    override fun onStart() { super.onStart(); app.activity=this; app.notifyCore(-43); app.refresh() }
    override fun onResume() { super.onResume(); app.inserter?.resumeOverlay() }
    override fun onStop() {
        if(app.activity===this) {
            app.activity=null
            app.notifyCore(-44,floatArrayOf(isChangingConfigurations.bit))
            app.inserter?.resumeOverlay()
        }
        super.onStop()
    }
    override fun onBackPressed()=app.event(1)
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        app.notifyCore(-45,floatArrayOf((results.firstOrNull()==0).bit,
            shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO).bit))
    }

    fun render(x:Int=scroll.width-scroll.paddingLeft-scroll.paddingRight,
               y:Int=scroll.height-scroll.paddingTop-scroll.paddingBottom) {
        if(x<=0 || y<=0 || app.activity!==this) return
        val s=app.s
        // A successful transcription selects Result immediately. Keep the
        // existing surface attached until the last frame of its contraction.
        if(page==0 && s[0]==5f && button.expanded && button.isShown) {
            button.isEnabled=false
            button.collapsed={ render() }
            button.sync()
            return
        }
        button.collapsed=null
        button.isEnabled=true
        s[16]=x/d
        s[17]=y/d
        s[31]=d; s[32]=resources.configuration.fontScale
        val changed=page!=s[0].toInt()
        page=s[0].toInt()
        if(changed) {
            search?.let { getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken,0) }
            scroll.scrollTo(0,0); search=null
        }
        if(buffer.size<16384+s[19]*102) buffer=FloatArray(16384+s[19].toInt()*102)
        val b=buffer
        val end=Core.call(0,s,b)
        check(end>0)
        for(i in root.childCount-1 downTo 0) {
            val v=root.getChildAt(i)
            if(changed || (v!==button && v!==search)) root.removeViewAt(i)
        }
        var start=s[33].toInt()
        while(start<end) {
            val op=b[start].toInt()
            val n=b[start+8].toInt()
            val k=start+16
            val value=b[start+5].toInt()
            val color=b[start+6].toInt() or Color.BLACK
            val attr=b[start+7].toInt()
            val title=if(n<0) app.text(-n) else ui(String(ByteArray(n){ b[k+it].toInt().toByte() },Charsets.UTF_8))
            val v:View=when(op) {
                12 -> View(this).apply {
                    contentDescription=title
                    isFocusable=true
                    isSelected=attr==1
                    setOnClickListener { app.event(value) }
                }
                13 -> button.also { it.sync() }
                14 -> search ?: EditText(this).apply {
                    setSingleLine(); hint=ui(Core.string(8)); background=null
                    setTextColor(color); typeface=font; textSize=value.toFloat()
                    addTextChangedListener(object:TextWatcher {
                        override fun beforeTextChanged(t:CharSequence?,a:Int,b:Int,c:Int) {}
                        override fun onTextChanged(t:CharSequence?,a:Int,b:Int,c:Int) {}
                        override fun afterTextChanged(t:Editable?) { app.filter(t.toString()) }
                    })
                    search=this
                }
                15 -> ImageView(this).also { app.icon(it,value) }
                else -> TextView(this).apply {
                    text=title; setTextColor(color); includeFontPadding=false
                    typeface=Typeface.create(font,b[start+10].toInt(),false)
                    gravity=b[start+11].toInt()
                    textSize=value.toFloat()
                    letterSpacing=b[start+12]; isAccessibilityHeading=b[start+15]==1f
                    val lines=b[start+13].toInt()
                    if(lines<0) setTextIsSelectable(true)
                    else if(lines>0) {
                        maxLines=lines
                        ellipsize=TextUtils.TruncateAt.END
                        setAutoSizeTextTypeUniformWithConfiguration(b[start+14].toInt(),value,1,2)
                    }
                }
            }
            if(op==16) {
                v.measure(View.MeasureSpec.makeMeasureSpec(b[start+3].toInt(),View.MeasureSpec.EXACTLY),0)
                s[36]=start.toFloat(); s[37]=v.measuredHeight.toFloat()
                check(Core.call(-35,s,b)>=0)
            }
            val params=FrameLayout.LayoutParams(b[start+3].toInt(),b[start+4].toInt())
            params.leftMargin=b[start+1].toInt(); params.topMargin=b[start+2].toInt()
            if(v.parent==null) root.addView(v,params) else v.layoutParams=params
            start=b[start+9].toInt()
        }
        if(search!=null && s[34]==0f) { root.removeView(search); search=null }
        root.minimumHeight=b[1].toInt()
        root.invalidate()
    }
}
