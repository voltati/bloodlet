package it.goccia.voce

import android.graphics.*
import android.util.SparseArray
import android.widget.Toast

// Android bindings for theme_compile, theme_motion and theme_editor.
internal const val THEME_BYTES = 65536
internal val themeLimits by lazy { FloatArray(6).also { check(Core.call(-77,Core.empty,it)==0) } }
internal val themeLabels by lazy { Core.process(15).split('\u0000') }
internal val effects by lazy { themeLabels[0].split(' ') }
internal val effectNames by lazy { themeLabels[1].split(' ') }
internal val finishNames by lazy { themeLabels.subList(5,11) }

// Only built-in diagnostics have translation keys. Provider errors can contain
// arbitrary filenames and other user text.
internal class ThemeIssue(val label:String,val suffix:String=""):IllegalArgumentException(label+suffix)

private class CanvasMaterial(code:FloatArray,at:Int) {
    val shape=code[at+4].toInt()
    val mode=when(code[at+5].toInt()) {
        1 -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        2 -> PorterDuffXfermode(PorterDuff.Mode.ADD)
        else -> null
    }
    val color=code[at+6].toInt() or Color.BLACK
    val shader:Shader?
    init {
        val n=code[at+8].toInt()
        val colors=IntArray(n) { i->
            code[at+9+i*2].toInt() or (code[at+10+i*2].toInt() shl 24)
        }
        val p=at+9+n*2
        shader=when(code[at+7].toInt()) {
            1 -> LinearGradient(code[p],code[p+1],code[p+2],code[p+3],colors,null,Shader.TileMode.CLAMP)
            2 -> RadialGradient(code[p],code[p+1],code[p+2],colors,null,Shader.TileMode.CLAMP)
            3 -> SweepGradient(code[p],code[p+1],colors,null)
            else -> if(shape==3) RadialGradient(0f,0f,1f,color,color and 0xffffff,Shader.TileMode.CLAMP) else null
        }
    }
}

internal class Skin(val json:String) {
    private val code:FloatArray
    val controls=FloatArray(104)
    private val materials=SparseArray<CanvasMaterial>()
    private val path=Path()
    private val frame by lazy { FloatArray(8192) }
    init {
        val bytes=json.toByteArray()
        val raw=FloatArray(bytes.size) { (bytes[it].toInt() and 255).toFloat() }
        val scratch=FloatArray(128+bytes.size)
        val n=Core.call(-48,raw,scratch)
        if(n<128) throw ThemeIssue("Controlla il tema al byte"," ${-n-1}")
        code=if(n<=scratch.size) scratch.copyOf(n) else FloatArray(n).also { check(Core.call(-48,raw,it)==n) }
        check(Core.call(-51,code,controls)==0)
    }
    val art get()=code[0].toInt()
    val effect get()=code[59].toInt()
    val accent get()=code[99].toInt() or Color.BLACK
    val curve get()=code[102].toInt()
    val material get()=code[110].toInt()
    val controlColor get()=code[115].toInt() or Color.BLACK
    val hasLayers get()=code.size>128
    fun variant(i:Int)=code[112+i].toInt()
    fun sync(s:FloatArray)=Core.call(-52,s,code)
    fun configure(s:FloatArray) = check(Core.call(-71,s,code)==0)
    fun draw(c:Canvas,p:Paint,s:FloatArray) {
        if(!hasLayers) return
        val b=frame
        s.copyInto(b,0,0,128)
        val end=Core.call(-49,code,b)
        if(end<=128) return
        val saved=c.save()
        c.scale(b[109],b[109])
        var k=128
        while(k<end) {
            val id=b[k].toInt()
            if(id<0) { c.restore(); k++; continue }
            val m=materials[id] ?: CanvasMaterial(code,id).also { materials.put(id,it) }
            c.save()
            c.translate(b[k+1],b[k+2])
            c.rotate(b[k+5])
            c.scale(b[k+9],b[k+10])
            val x=b[k+3]; val y=b[k+4]; val radius=b[k+8]
            p.style=if(b[k+7]>0f) Paint.Style.STROKE else Paint.Style.FILL
            p.strokeWidth=b[k+7]; p.color=m.color; p.alpha=b[k+6].toInt()
            k+=11
            if(m.shape==7) continue
            p.shader=m.shader; p.xfermode=m.mode
            when(m.shape) {
                0 -> c.drawRoundRect(-x,-y,x,y,radius,radius,p)
                1 -> c.drawOval(-x,-y,x,y,p)
                2 -> c.drawLine(-x,-y,x,y,p)
                3 -> { p.style=Paint.Style.FILL; c.scale(x,y); c.drawCircle(0f,0f,1f,p) }
                4,5 -> {
                    val image=if(m.shape==4) Core.blood else Core.glass
                    c.scale(2.08f*x/image.width,2.08f*y/image.height)
                    c.translate(-image.width/2f,-image.height/2f)
                    c.drawBitmap(image,0f,0f,p)
                    if(m.shape==4) c.drawBitmap(Core.highlights,0f,0f,p)
                }
                6 -> {
                    path.rewind()
                    repeat(b[k++].toInt()) {
                        when(b[k++].toInt()) {
                            0 -> { path.moveTo(b[k],b[k+1]); k+=2 }
                            1 -> { path.lineTo(b[k],b[k+1]); k+=2 }
                            2 -> { path.quadTo(b[k],b[k+1],b[k+2],b[k+3]); k+=4 }
                            3 -> { path.cubicTo(b[k],b[k+1],b[k+2],b[k+3],b[k+4],b[k+5]); k+=6 }
                            4 -> path.close()
                        }
                    }
                    c.drawPath(path,p)
                }
                8 -> {
                    val alpha=p.alpha
                    repeat(b[k++].toInt()) {
                        p.color=b[k++].toInt() or Color.BLACK
                        p.alpha=alpha
                        path.rewind()
                        path.moveTo(b[k],b[k+1])
                        path.lineTo(b[k+2],b[k+3])
                        path.lineTo(b[k+4],b[k+5])
                        path.close()
                        c.drawPath(path,p)
                        k+=6
                    }
                }
            }
            p.shader=null; p.xfermode=null
            c.restore()
        }
        c.restoreToCount(saved)
    }
}

internal class ThemePack private constructor(fields:List<String>) {
    val name=fields[0]
    val home=Skin(fields[1])
    val floating=Skin(fields[2])
    val json=fields[3]
    fun edit(mini:Boolean,action:Int,value:Int=0,text:String="")=
        ThemePack(Core.process(73,json,text,action,mini.bit.toLong(),value).split('\u0000'))
    companion object {
        fun parse(source:String):ThemePack=parse(source,-1)
        fun parse(source:String,revision:Int):ThemePack {
            if(source.toByteArray().size>THEME_BYTES) throw ThemeIssue("Limite: 64 KiB")
            val fields=runCatching { Core.process(13,source,arg=revision) }.getOrNull()
                ?: throw ThemeIssue("Verifica sintassi, nome, versione e superfici")
            return ThemePack(fields.split('\u0000'))
        }
    }
}

internal class ThemeLibrary(private val app:Goccia) {
    val presets=Core.process(16).split(' ').map {
        val id=app.resources.getIdentifier(it,"raw",app.packageName)
        app.resources.openRawResource(id).bufferedReader().use { r->ThemePack.parse(r.readText()) }
    }
    val items=mutableListOf<ThemePack>()
    val selected get()=app.s[42].toInt()
    val current get()=items[selected]
    var finish=-1
        private set
    init {
        val stored=app.prefs.getString("themeFiles","").orEmpty()
        val revision=app.prefs.getInt("themeCatalog",0)
        stored.lineSequence().filter { it.isNotBlank() }.mapNotNull { file->
            runCatching { ThemePack.parse(file,revision) }.getOrNull()
        }.take(themeLimits[1].toInt()).toCollection(items)
        val additions=Core.process(17,items.joinToString("\u0000"){it.name},
            presets.joinToString("\u0000"){it.name},revision)
        for(id in additions) items.add(presets[id-'0'])
        check(command(0,app.prefs.getInt("themeIndex",0))==0)
        sync()
    }
    fun command(op:Int,value:Int)=Core.call(-74,app.s,floatArrayOf(op.toFloat(),items.size.toFloat(),value.toFloat()))
    private fun sync() {
        finish=current.home.sync(app.s)
        check(command(4,current.floating.art)==0)
    }
    fun select(index:Int) {
        if(command(1,index)==0) save()
    }
    fun save() {
        sync()
        app.prefs.edit().putInt("themeIndex",selected)
            .putInt("themeCatalog",Core.process(18).toInt())
            .putString("themeFiles",items.joinToString("\n") { it.json }).apply()
    }
    fun update(action:Int) {
        val edit=command(5,action)
        if(edit<0) return
        try {
            if(edit>0) items[selected]=current.edit(false,edit,action)
        } catch(_:IllegalArgumentException) {
            Toast.makeText(app,app.ui("Impossibile aggiornare il tema"),Toast.LENGTH_LONG).show()
        }
        save()
    }
}
