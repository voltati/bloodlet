package it.goccia.voce

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.SystemClock
import android.text.InputFilter
import android.view.*
import android.widget.*
import kotlin.math.*

// Purely visual playback: the same JNI and Canvas path as LiquidButton,
// with a simulated level. No recording, session events or overlay service.
internal class ThemePreview(private val app:Goccia):View(app) {
    private val renderer=CanvasHost(app)
    private val state=FloatArray(6900)
    private val commands=FloatArray(12000)
    private val frame=FloatArray(7)
    private var start=0L
    private lateinit var skin:Skin
    fun setSkin(value:Skin, floating:Boolean, restart:Boolean=true) {
        skin=value
        skin.configure(state)
        state[3]=floating.bit; frame[0]=restart.bit
        if(Core.call(-72,state,frame)==1) start=SystemClock.uptimeMillis()
        invalidate()
    }
    override fun onDraw(canvas:Canvas) {
        val now=drawingTime
        frame[0]=width.toFloat(); frame[1]=height.toFloat(); frame[2]=resources.displayMetrics.density
        frame[3]=(now-start).toFloat(); frame[4]=(now%60000).toFloat()
        frame[5]=ValueAnimator.areAnimatorsEnabled().bit; frame[6]=isShown.bit
        when(Core.call(-73,state,frame)) {
            -1 -> return
            1 -> start=SystemClock.uptimeMillis()
        }
        canvas.save()
        canvas.translate(frame[0],frame[1])
        canvas.clipRect(0f,0f,frame[2],frame[3])
        check(Core.call(-2,state,commands)>0)
        renderer.draw(canvas,commands,skin,state)
        canvas.restore()
        if(frame[4]==1f) postInvalidateOnAnimation()
    }
}

internal class ThemeEditor(private val activity:Activity,private val app:Goccia) {
    private val lib=app.themes
    private val font=activity.resources.getFont(R.font.dmsans)
    private val density=activity.resources.displayMetrics.density
    private val muted=0xffb8baca.toInt()
    private val panel=0xff1a1b22.toInt()
    private var dialog:Dialog?=null
    private lateinit var draft:ThemePack
    private val form=FloatArray(5)
    private val index get()=form[0].toInt()
    private val floating get()=form[1]==1f
    private fun draftEvent(op:Int,value:Int=0)=
        Core.call(-75,form,floatArrayOf(op.toFloat(),lib.items.size.toFloat(),value.toFloat()))
    private fun dp(value:Int)=(value*density).roundToInt()
    private fun background(rgb:Int,round:Int)=GradientDrawable().apply {
        setColor(rgb); cornerRadius=dp(round).toFloat()
    }
    private fun column()=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
    private fun LinearLayout.row()=LinearLayout(activity).also { addView(it,-1,-2) }
    private fun LinearLayout.text(label:String,size:Int=15,color:Int=Color.WHITE,weight:Int=600,
                                  height:Int=48,action:(()->Unit)?=null):TextView {
        val horizontal=orientation==LinearLayout.HORIZONTAL
        val view=TextView(activity).apply {
            text=label; textSize=size.toFloat()
            typeface=Typeface.create(font,weight,false)
            setTextColor(color)
            gravity=if(horizontal) Gravity.CENTER else Gravity.CENTER_VERTICAL
            setPadding(dp(6),0,dp(6),0)
            if(action!=null) {
                background=background(panel,16)
                isFocusable=true
                setOnClickListener { action() }
            }
        }
        addView(view,LinearLayout.LayoutParams(if(horizontal) 0 else -1,dp(height),if(horizontal) 1f else 0f).apply {
            setMargins(dp(3),dp(3),dp(3),dp(3))
        })
        return view
    }
    private fun show(title:String,back:()->Unit,build:LinearLayout.()->Unit) {
        dialog?.dismiss()
        val sheet=Dialog(activity,android.R.style.Theme_Material_NoActionBar)
        dialog=sheet
        val root=column()
        root.setBackgroundColor(0xff08090e.toInt())
        root.setOnApplyWindowInsetsListener { v,i->
            v.setPadding(i.systemWindowInsetLeft+dp(14),i.systemWindowInsetTop+dp(6),
                i.systemWindowInsetRight+dp(14),i.systemWindowInsetBottom+dp(8))
            i
        }
        root.text("‹   ${activity.ui(title)}",23,Color.WHITE,750,54,back).background=null
        val content=column()
        root.addView(ScrollView(activity).apply { addView(content); isVerticalScrollBarEnabled=false },-1,-1)
        content.build()
        sheet.setContentView(root)
        sheet.setOnCancelListener { back() }
        sheet.show()
    }
    private fun message(text:String) = Toast.makeText(activity,text,Toast.LENGTH_LONG).show()
    private fun Throwable.detail()=if(this is ThemeIssue) activity.ui(label)+suffix else message.orEmpty()
    fun chooseColor() {
        val content=column()
        val picker=AlertDialog.Builder(activity).setTitle(activity.ui("Colore")).setView(content).create()
        finishNames.forEachIndexed { i,name->
            content.text("    ●    ${activity.ui(name)}",16,lib.current.home.controls[i].toInt() or Color.BLACK) {
                picker.dismiss(); app.event(22+i)
            }
        }
        picker.show()
    }
    private fun apply(pack:ThemePack,at:Int) {
        when(lib.command(2,at)) {
            1 -> lib.items[at]=pack
            2 -> lib.items.add(pack)
            0 -> return message(activity.ui("Limite di 24 temi. Rimuovi prima un tema."))
            else -> return
        }
        lib.save()
        dialog?.dismiss()
        app.refresh()
    }
    fun library()=show("Temi",{dialog?.dismiss()}) {
        text(activity.ui("I tuoi temi"),16,muted,height=36)
        val editLabel=activity.ui("Modifica")
        for((i,pack) in lib.items.withIndex()) {
            val r=row()
            val active=i==lib.selected
            val label=if(active) "✓  ${pack.name}" else pack.name
            r.text(label,15,if(active) Color.WHITE else muted) {
                lib.select(i); dialog?.dismiss(); app.refresh()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).weight=2.2f
                isSelected=active
                if(isSelected) background=background(0xff4b2834.toInt(),16)
            }
            r.text(editLabel,14) { edit(pack,i) }
        }
        text(activity.ui("Aggiungi un tema"),16,muted,height=40)
        val choices=row()
        choices.text("+  "+activity.ui("Crea"),15) {
            val template=app.resources.openRawResource(R.raw.custom_theme).bufferedReader().use { ThemePack.parse(it.readText()) }
            edit(template,lib.items.size)
        }
        choices.text(activity.ui("Importa .goccia"),15) {
            activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT)
        }
        text(activity.ui("Dalla raccolta"),16,muted,height=40)
        for(pack in lib.presets) {
            text("   ＋   ${pack.name}",16,Color.WHITE,600,54) { edit(pack,lib.items.size) }
        }
    }
    private fun edit(pack:ThemePack,at:Int) {
        if(draftEvent(0,at)!=1) return
        draft=pack
        editor()
    }
    private fun change(action:Int,value:Int=0,text:String="",after:()->Unit=::editor) {
        draft=runCatching { draft.edit(floating,action,value,text) }.getOrElse {
            message(activity.ui("Modifica non valida. Controlla il nome e il limite di 64 KiB.")); return
        }
        after()
    }
    private fun editor() {
        fun current()=if(floating) draft.floating else draft.home
        val skin=current()
        val controls=skin.controls
        val preview=ThemePreview(app)
        fun update()=preview.setSkin(current(),floating,false)
        show(if(form[2]==0f) "Nuovo tema" else "Modifica tema",::library) {
            val actions=row()
            actions.text(draft.name+"  ✎",15) { rename() }.apply {
                (layoutParams as LinearLayout.LayoutParams).weight=2f
            }
            actions.text(activity.ui("Salva"),15,Color.BLACK,700) { apply(draft,index) }
                .background=background(0xffebeef8.toInt(),18)
            val tabs=row()
            for(i in 0..1) {
                val active=form[1]==i.toFloat()
                tabs.text(activity.ui(if(i==0) "Nell’app" else "Nelle altre app"),14,if(active) Color.WHITE else muted) {
                    if(draftEvent(1,i)==1) editor()
                }.apply {
                    isSelected=active
                    if(active) background=background(0xff353846.toInt(),16)
                }
            }
            addView(preview,-1,dp(form[4].toInt()))
            preview.setSkin(skin,floating)
            text(activity.ui("Anteprima automatica · microfono spento"),13,muted,500,24).gravity=Gravity.CENTER
            val tools=row()
            tools.text(activity.ui("Modifica codice"),14) { source() }
            tools.text(activity.ui("Esporta .goccia"),14) { export() }
            fun choice(label:String,names:List<String>,select:(Int)->Unit) {
                AlertDialog.Builder(activity).setTitle(label)
                    .setItems(names.map { activity.ui(it) }.toTypedArray()) { _,i->select(i) }.show()
            }
            val menus=Core.process(72,skin.json,arg=form[1].toInt()).split('\u0000')
            val names=menus[0].split('|')
            val material=activity.ui("Materiale")
            text("   $material   ·   ${activity.ui(names[skin.material])}") {
                choice(material,names) { change(3,it) }
            }
            val animation=activity.ui("Animazione")
            text("   $animation   ·   ${activity.ui(effectNames[skin.effect])}") {
                choice(animation,menus[1].split('|')) { change(4,it) }
            }
            val colors=row()
            for(i in 0 until themeLimits[0].toInt()) {
                colors.text("●",26,controls[i].toInt() or Color.BLACK) { change(5,i,after=::update) }.background=null
            }
            val easing=themeLabels[3].split('|')
            text("   ${activity.ui("Curva")}   ·   ${activity.ui(easing[skin.curve])}") {
                choice(activity.ui("Apertura e chiusura"),easing) { change(6,it) }
            }
            val titles=menus[2].split('|').map { activity.ui(it) }
            for((i,selected) in menus[5].split('|').withIndex()) {
                text("   ${titles[4+i]}   ·   ${activity.ui(selected)}") {
                    choice(titles[4+i],menus[6+i].split('|')) { change(24+i,it) }
                }
            }
            text("   ${activity.ui("Sfondo")}   ·   ${activity.ui(menus[3])}") { change(7) }
            for((i,title) in titles.withIndex()) {
                if(title.isEmpty()) continue
                val label=text("",14,muted,550,28)
                val control=floatArrayOf(i.toFloat(),-1f,0f,0f,0f)
                fun display(progress:Int) {
                    control[1]=progress.toFloat()
                    val value=Core.call(-76,controls,control)
                    val unit=if(control[3]==1f) " ms" else "%"
                    label.text="$title   ·   $value$unit"
                }
                val slider=SeekBar(activity)
                display(-1)
                slider.max=control[2].toInt()
                slider.progress=control[1].toInt()
                slider.contentDescription=title
                slider.progressTintList=ColorStateList.valueOf(skin.controlColor)
                slider.thumbTintList=ColorStateList.valueOf(skin.controlColor)
                slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(view:SeekBar,progress:Int,user:Boolean) {
                        if(!user) return
                        display(progress)
                        change(control[4].toInt(),progress,after=::update)
                    }
                    override fun onStartTrackingTouch(view:SeekBar) {}
                    override fun onStopTrackingTouch(view:SeekBar) {}
                })
                addView(slider,-1,dp(48))
            }
            text("   "+activity.ui(menus[4])) { change(2) { message(activity.ui("Configurazione copiata nella bozza")) } }
            text("   "+activity.ui("Salva modifiche"),16) { apply(draft,index) }
            if(form[2]==1f) {
                text("   "+activity.ui("Duplica tema")) {
                    change(1) { if(draftEvent(2)==1) editor() }
                }
                if(form[3]==1f) text("   "+activity.ui("Rimuovi tema"),15,0xffff8395.toInt()) {
                    AlertDialog.Builder(activity).setMessage("${activity.ui("Rimuovere")} ${lib.items[index].name}?")
                        .setNegativeButton(activity.ui("Annulla"),null).setPositiveButton(activity.ui("Rimuovi")) { _,_->
                            if(lib.command(3,index)==1) {
                                lib.items.removeAt(index)
                                lib.save()
                                app.refresh(); library()
                            }
                        }.show()
                }
            }
        }
    }
    private fun rename() {
        val field=EditText(activity).apply {
            setSingleLine(); filters=arrayOf(InputFilter.LengthFilter(themeLimits[2].toInt()))
            setText(draft.name)
        }
        AlertDialog.Builder(activity).setTitle(activity.ui("Nome del tema")).setView(field)
            .setPositiveButton(activity.ui("Applica")) { _,_->
                if(field.text.isNotBlank()) change(0,text=field.text.toString())
            }.setNegativeButton(activity.ui("Annulla"),null).show()
    }
    private fun source() {
        val field=EditText(activity).apply {
            typeface=Typeface.MONOSPACE; textSize=13f
            setText(Core.process(70,draft.json))
            setHorizontallyScrolling(true); maxLines=themeLimits[3].toInt()
        }
        val window=AlertDialog.Builder(activity).setTitle(activity.ui("Codice del tema")).setView(field)
            .setNegativeButton(activity.ui("Annulla"),null).setPositiveButton(activity.ui("Anteprima"),null).show()
        window.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            validate(field.text.toString()) { draft=it; window.dismiss(); editor() }
        }
    }
    private fun validate(text:String,success:(ThemePack)->Unit) {
        val pack=runCatching { ThemePack.parse(text) }.getOrElse {
            message(activity.ui("Tema non valido")+": "+it.detail().take(themeLimits[4].toInt())); return
        }
        success(pack)
    }
    private fun export() {
        draft.let {
            activity.getSharedPreferences("theme_export",0).edit().putString("draft",it.json).apply()
            activity.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/vnd.goccia.theme+json")
                .putExtra(Intent.EXTRA_TITLE,Core.process(71,it.name)),EXPORT)
        }
    }
    fun open(intent:Intent) {
        val uri=intent.data ?: return
        if(Core.call(-78,app.s,floatArrayOf((intent.action==Intent.ACTION_VIEW).bit,(uri.scheme=="content").bit))==1) {
            fileResult(IMPORT,uri)
        }
    }
    fun fileResult(request:Int,uri:Uri) {
        if(request!=EXPORT && request!=IMPORT) return
        app.io.execute {
            val result=runCatching {
                if(request==EXPORT) {
                    val prefs=activity.getSharedPreferences("theme_export",0)
                    val content=checkNotNull(prefs.getString("draft",null))
                    checkNotNull(activity.contentResolver.openOutputStream(uri,"wt")).use { it.write(content.toByteArray()) }
                    prefs.edit().clear().apply()
                    null
                } else {
                    checkNotNull(activity.contentResolver.openInputStream(uri)).use { input->
                        val buf=ByteArray(THEME_BYTES+1)
                        var n=0
                        while(n<buf.size) {
                            val count=input.read(buf,n,buf.size-n)
                            if(count<=0) break
                            n+=count
                        }
                        if(n>THEME_BYTES) throw ThemeIssue("Limite: 64 KiB")
                        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(buf,0,n)).toString()
                    }
                }
            }
            app.main.post {
                if(activity.isDestroyed || activity.isFinishing) return@post
                result.onFailure { message(activity.ui("File non disponibile")+": "+it.detail().take(themeLimits[5].toInt())) }
                    .onSuccess { data->
                        if(data==null) message(activity.ui("Tema esportato"))
                        else validate(data) { edit(it,lib.items.size) }
                    }
            }
        }
    }
    companion object { const val IMPORT=201; const val EXPORT=202 }
}
