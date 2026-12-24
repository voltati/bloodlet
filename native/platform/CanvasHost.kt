package it.goccia.voce

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.SystemClock
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo

internal object Core {
    init { System.loadLibrary("goccia_jni") }
    external fun call(op: Int, state: FloatArray, buffer: FloatArray): Int
    external fun block(cursor:FloatArray,input:ShortArray,n:Int,pcm:ShortArray):Int
    private external fun data(op:Int,arg:Int,time:Long,model:Int,input:ByteArray,other:ByteArray,out:ByteArray):Int
    fun process(op:Int,raw:String="",extra:String="",arg:Int=0,time:Long=0,model:Int=0):String {
        val a=raw.toByteArray(); val b=extra.toByteArray()
        var out=ByteArray(maxOf(128,(a.size+b.size)*2+128))
        var n=data(op,arg,time,model,a,b,out)
        if(n < -1) { out=ByteArray(-n); n=data(op,arg,time,model,a,b,out) }
        require(n>=0)
        return String(out,0,n,Charsets.UTF_8)
    }
    fun string(key:Int,state:FloatArray=empty):String {
        val bytes=FloatArray(256)
        val n=call(-100-key,state,bytes)
        return String(ByteArray(n){ bytes[it].toInt().toByte() },Charsets.UTF_8)
    }
    private external fun texture(pixels:IntArray,width:Int,material:Int):Boolean
    private fun material(id:Int):Bitmap {
        val n=640
        val pixels=IntArray(n*n)
        check(texture(pixels,n,id))
        return Bitmap.createBitmap(pixels,n,n,Bitmap.Config.ARGB_8888)
    }
    val blood by lazy { material(1) }
    val glass by lazy { material(2) }
    val highlights by lazy { material(3) }
    val empty = FloatArray(1)
}

enum class DropStyle { Metal, Pixel, Glass, Blood }

// Canvas only consumes the primitive stream. A separate layer handles text,
// focus and accessibility so platform services see real Android controls.
internal class CanvasHost(private val app: Goccia) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private val tile = Shader.TileMode.CLAMP
    private val gradients = HashMap<Int, Shader>()
    private var last = 0
    private var filter: ColorFilter? = null
    // Some HWUI versions apply a nonzero vertex offset twice.
    private val mesh=FloatArray(2*41*41)
    private val path=Path()
    private fun chrome(rgb:Int) {
        if (last != rgb) {
            last = rgb
            val m = FloatArray(20)
            Core.call(-30,floatArrayOf((rgb and 0xffffff).toFloat()),m)
            filter=ColorMatrixColorFilter(m)
        }
        p.colorFilter=filter
    }

    fun draw(c:Canvas, b:FloatArray, skin:Skin?=null, state:FloatArray?=null) {
        c.save()
        val d = app.resources.displayMetrics.density
        c.scale(d,d)
        var k=2
        while (k<b[0].toInt()) {
            val op=b[k].toInt()
            val x=b[k+1]; val y=b[k+2]; val w=b[k+3]; val h=b[k+4]
            val v=b[k+5]; val rgb=b[k+6].toInt() or Color.BLACK
            val a=b[k+7]; val z=b[k+8]
            k+=9
            p.style=Paint.Style.FILL
            p.color=rgb
            p.alpha=(255*a).toInt().coerceIn(0,255)
            when (op) {
                1 -> { p.strokeWidth=v; c.drawLine(x,y,w,h,p) }
                2,3 -> {
                    if (op==3) { p.style=Paint.Style.STROKE; p.strokeWidth=z }
                    c.drawRoundRect(x,y,x+w,y+h,v,v,p)
                }
                4,5 -> {
                    if (op==5) { p.style=Paint.Style.STROKE; p.strokeWidth=v }
                    c.drawCircle(x,y,w,p)
                }
                6,7 -> {
                    c.save(); c.translate(x,y); c.scale(w,if(op==7) w else h)
                    p.shader=gradients.getOrPut(if(op==6) rgb else rgb and 0xffffff) {
                        if (op==6) RadialGradient(0f,0f,1f,rgb,rgb and 0xffffff,tile)
                        else RadialGradient(-.36f,-.45f,1.6f,intArrayOf(Color.WHITE,rgb,Color.BLACK),null,tile)
                    }
                    c.drawCircle(0f,0f,1f,p); c.restore(); p.shader=null
                }
                8 -> {
                    if(v==0f) chrome(rgb)
                    val cells=x.toInt()
                    b.copyInto(mesh,0,y.toInt(),y.toInt()+2*(cells+1)*(cells+1))
                    val bitmap=when(v){ 0f->app.chrome; 1f->Core.blood; 3f->Core.highlights; else->Core.glass }
                    c.drawBitmapMesh(bitmap,cells,cells,mesh,0,null,0,p)
                    p.colorFilter=null
                }
                9 -> {
                    chrome(rgb)
                    c.save(); c.translate(x,y); c.rotate(h)
                    val bitmap=app.chrome
                    c.scale(w/bitmap.width,w/bitmap.height)
                    c.drawBitmap(bitmap,-bitmap.width/2f,-bitmap.height/2f,p)
                    c.restore(); p.colorFilter=null
                }
                17 -> { c.translate(x,y); c.scale(w,h) }
                18 -> { p.strokeWidth=v; c.drawPoints(b,x.toInt(),y.toInt(),p) }
                19 -> { p.strokeWidth=v; c.drawLines(b,x.toInt(),y.toInt(),p) }
                20 -> {
                    p.style=Paint.Style.STROKE; p.strokeWidth=v
                    c.save(); c.rotate(z,x,y)
                    c.drawOval(x-w,y-h,x+w,y+h,p)
                    c.restore()
                }
                21,22 -> {
                    if(op==21) { p.style=Paint.Style.STROKE; p.strokeWidth=v }
                    val start=x.toInt()
                    path.rewind()
                    path.moveTo(b[start],b[start+1])
                    for(i in start+2 until start+y.toInt() step 2) path.lineTo(b[i],b[i+1])
                    c.drawPath(path,p)
                }
                23 -> {
                    c.save(); c.translate(x,y)
                    val bitmap=Core.blood
                    c.scale(w*2.08f/bitmap.width,h*2.08f/bitmap.height)
                    c.translate(-bitmap.width/2f,-bitmap.height/2f)
                    c.drawBitmap(bitmap,0f,0f,p)
                    c.drawBitmap(Core.highlights,0f,0f,p)
                    c.restore()
                }
                24 -> if(skin!=null && state!=null) skin.draw(c,p,state)
            }
        }
        c.restore()
    }
}

class LiquidButton(context:Context, private val mini:Boolean): View(context) {
    private val app=context.applicationContext as Goccia
    private val painter=CanvasHost(app)
    private val d=resources.displayMetrics.density
    private val data=FloatArray(6900)
    private val commands=FloatArray(12000)
    private var skin=if(mini) app.themes.current.floating else app.themes.current.home
    var style=DropStyle.entries[skin.art]
    var drag: ((Float,Float)->Unit)?=null
    var anchor=0f
    var collapsed:(()->Unit)?=null
    private var onHidden:(()->Unit)?=null
    val expanded get()=data[15]>0f
    fun reveal(first:Boolean) {
        if(!first && onHidden==null) return
        onHidden=null
        isEnabled=true
        if(first) data[14]=0f
        Core.call(-9,data,Core.empty)
        invalidate()
    }
    fun hide(finished:()->Unit) {
        if(onHidden!=null) return
        removeCallbacks(hold)
        isEnabled=false
        collapsed=null
        onHidden=finished
        Core.call(-47,data,Core.empty)
        invalidate()
    }
    private val hold=Runnable { input(-7) }
    init {
        isClickable=true; isFocusable=true
        data[0]=style.ordinal.toFloat(); data[1]=app.s[2]
        skin.configure(data)
        data[3]=if(mini) 1f else 0f
        Core.call(-1,data,Core.empty)
        sync()
    }
    fun sync() {
        skin=if(mini) app.themes.current.floating else app.themes.current.home
        skin.configure(data)
        data[62]=app.s[42]; data[63]=app.s[41]
        style=DropStyle.entries[skin.art]
        contentDescription=app.ui(Core.string(if(app.s[10]==0f && app.s[4]==1f) 16 else 5+app.s[10].toInt()))
        isLongClickable=app.s[10]==1f
        invalidate()
    }
    override fun onInitializeAccessibilityNodeInfo(info:AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info); info.className="android.widget.Button"
    }
    override fun performLongClick():Boolean { app.event(52); return true }
    override fun performClick():Boolean { super.performClick(); return input(-8) }
    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        onHidden=null
        collapsed=null
        if(data[12]==1f) input(-6)
        super.onDetachedFromWindow()
    }
    private fun input(op:Int):Boolean {
        if(!isEnabled) return false
        data[2]=app.s[10]; data[37]=app.s[4]
        val action=Core.call(op,data,Core.empty)
        when(action) {
            -1 -> return false
            -2 -> drag?.invoke(data[41],data[42])
            -3 -> { performHapticFeedback(4); app.s[22]=data[13]; app.refresh() }
            -4 -> parent?.requestDisallowInterceptTouchEvent(true)
            in 1..100 -> {
                if(op == -7) { parent?.requestDisallowInterceptTouchEvent(true); performHapticFeedback(0) }
                app.event(action)
                if(app.s[10]!=1f) data[12]=0f
            }
        }
        invalidate()
        return true
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(e.actionMasked !in 0..3) return true
        data[33]=e.x/d; data[34]=e.y/d; data[35]=e.rawX/d; data[36]=e.rawY/d
        data[49]=(e.eventTime%60000).toFloat()
        val handled=input(-3-e.actionMasked)
        if(e.actionMasked==0 && data[43]>0) postDelayed(hold,data[43].toLong())
        if(e.actionMasked==1 || e.actionMasked==3) removeCallbacks(hold)
        return handled
    }
    override fun onDraw(canvas:Canvas) {
        val now=if(isAttachedToWindow) drawingTime else SystemClock.uptimeMillis()
        data[0]=style.ordinal.toFloat(); data[1]=app.s[2]; data[2]=if(onHidden!=null) 0f else app.s[10]
        data[4]=width/d; data[5]=height/d; data[6]=(now%60000).toFloat()
        data[8]=if(ValueAnimator.areAnimatorsEnabled()) 1f else 0f
        data[9]=app.amplitude; data[10]=anchor
        check(Core.call(-2,data,commands)>0)
        painter.draw(canvas,commands,skin,data)
        if(onHidden!=null && data[14]==0f && data[58]==1f) {
            post { onHidden?.invoke() }
            return
        }
        if(data[58]==1f) collapsed?.let { collapsed=null; post(it) }
        if(isShown && data[31]>=0f) {
            if(data[31]==0f) postInvalidateOnAnimation() else postInvalidateDelayed(data[31].toLong())
        }
    }
}
