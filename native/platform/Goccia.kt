package it.goccia.voce

import android.Manifest.permission.RECORD_AUDIO
import android.app.Application
import android.content.*
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.*
import java.util.*
import java.util.concurrent.Executors

internal val Boolean.bit get()=if(this) 1f else 0f

class Goccia:Application() {
    val main=Handler(Looper.getMainLooper())
    val io=Executors.newSingleThreadExecutor()
    private val storage=Core.process(111).split('\u0000')
    val prefs by lazy { getSharedPreferences(storage[0],MODE_PRIVATE) }
    val chrome by lazy { BitmapFactory.decodeResource(resources,R.drawable.chrome) }
    var activity:MainActivity?=null
    @Volatile var inserter:InsertService?=null
    var bubble:BubbleService?=null
    @Volatile var amplitude=0f
    private val speech by lazy { Speech(this) }
    internal fun releaseModel() = speech.release()
    internal val themes by lazy { ThemeLibrary(this) }
    var s=FloatArray(64)
        private set
    private val keys=storage.drop(5).chunked(3)
    private var notes=listOf<List<String>>()
    private var result=listOf<String>()
    private var archive=storage[2]
    private var catalog=""
    private var matches=listOf<List<String>>()
    private var query=""
    private val selectionKey get()=Core.string(119,s)
    val selected get()=prefs.getStringSet(selectionKey,emptySet()).orEmpty()
    override fun onCreate() {
        super.onCreate()
        if(Application.getProcessName().endsWith(":model_probe")) return
        val saved=prefs.all
        val values=FloatArray(storage[4].toInt())
        var k=0
        for((key,_,_) in keys) {
            val v=saved[key]?.toString().orEmpty().take(storage[3].toInt())
            values[k++]=v.length.toFloat()
            v.forEach { values[k++]=it.code.toFloat() }
        }
        Core.call(-10,s,values)
        Core.call(-70,s,floatArrayOf(installedModel().toFloat()))
        val glassFirst=themes.current.home.art==2
        io.execute {
            if(glassFirst) Core.glass.prepareToDraw()
            Core.blood.prepareToDraw()
            Core.highlights.prepareToDraw()
            if(!glassFirst) Core.glass.prepareToDraw()
        }
        archive=prefs.getString(storage[1],storage[2]) ?: storage[2]
        store(0)
    }
    private fun save() {
        val edit=prefs.edit()
        for((key,type,id) in keys) {
            val v=Core.string(id.toInt(),s)
            if(type=="boolean") edit.putBoolean(key,v.toBoolean()) else edit.putString(key,v)
        }
        edit.apply()
    }
    private fun store(op:Int,phrase:String="",now:Long=0) {
        val raw=runCatching { Core.process(op,archive,phrase,s[27].toInt(),now,s[3].toInt()) }
            .getOrElse { message(Core.call(-38,s,Core.empty)); return }
        val values=raw.split('\u0000')
        notes=values.drop(1).dropLast(1).chunked(3)
        if(Core.call(-66,s,floatArrayOf(op.toFloat(),notes.size.toFloat()))==1) {
            archive=values.first(); prefs.edit().putString(storage[1],archive).apply()
        }
    }
    private fun info(n:List<String>):String {
        val time=n[2].toLong()
        return ui(Core.process(100,n[1],arg=TimeZone.getDefault().getOffset(time),time=time))
    }
    fun text(id:Int):String=when(id) {
        9 -> themes.current.name
        in 10..12 -> ui(effectNames[themes.current.home.variant(id-10)])
        13 -> ui(Core.process(101,arg=themes.finish))
        1 -> info(result)
        2 -> result[0]
        3 -> listOf(R.raw.whisper_license,R.raw.ort_license,R.raw.sherpa_license,R.raw.dmsans_license,R.raw.blood_license)
            .joinToString("\n\n") { resources.openRawResource(it).bufferedReader().use { r->r.readText() } }
        in 100..149 -> notes[id-100][0]
        in 150..199 -> info(notes[id-150])
        else -> matches[id-200][1]
    }
    fun message(id:Int)=Toast.makeText(this,ui(Core.string(id)),Toast.LENGTH_SHORT).show()
    private fun copy(text:String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(Core.string(0),text))
        if(Build.VERSION.SDK_INT<33) message(9)
    }
    private fun loadApps() {
        query=""
        io.execute {
            val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val names=packageManager.queryIntentActivities(intent,0).joinToString("\u0000") {
                it.loadLabel(packageManager).toString().replace('\u0000',' ')+"\u0000"+it.activityInfo.packageName
            }
            val index=Core.process(11,names,packageName)
            main.post { catalog=index; filter(query,true) }
        }
    }
    fun filter(term:String,loaded:Boolean=false) {
        query=term.replace('\u0000',' ')
        matches=Core.process(5,catalog,query+"\u0000"+selected.joinToString("\u0000")).split('\u0000').dropLast(1).chunked(3)
        if(s.size<matches.size+64) s=s.copyOf(matches.size+64)
        Core.call(-94,s,floatArrayOf(loaded.bit)+FloatArray(matches.size){matches[it][2].toFloat()})
        refresh()
    }
    fun icon(view:ImageView,index:Int) {
        val id=matches[index][0]
        io.execute {
            val icon=runCatching { packageManager.getApplicationIcon(id) }.getOrNull()
            main.post { if(view.parent!=null) view.setImageDrawable(icon) }
        }
    }
    fun refresh() {
        if(Core.call(-61,s,floatArrayOf((inserter!=null).bit,selected.size.toFloat()))==0) result=emptyList()
        activity?.render()
        bubble?.sync()
    }
    fun notifyCore(op:Int,data:FloatArray=Core.empty) {
        val next=Core.call(op,s,data)
        if(next>0) event(next)
    }
    fun event(action:Int,text:String="") {
        val p=floatArrayOf(action.toFloat(),(checkSelfPermission(RECORD_AUDIO)==0).bit,(inserter!=null).bit,0f)
        val effect=Core.call(-93,s,p)
        val index=s[18].toInt()
        if(effect==25) themes.update(action)
        if(p[3]==1f) save()
        when(effect) {
            1 -> activity?.finish()
            26 -> { activity?.openThemes(); return }
            27 -> { activity?.chooseColor(); return }
            28 -> { activity?.pickModel(); return }
            30 -> { speech.release(); removeModel() }
            3 -> activity?.requestPermissions(arrayOf(RECORD_AUDIO),1)
            4 -> speech.start()
            5,6 -> { speech.cancelled=effect==6; speech.stop=true }
            7 -> activity?.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            8 -> inserter?.resumeOverlay()
            9 -> stopService(Intent(this,BubbleService::class.java))
            10 -> result=notes[index]
            11 -> copy(this.text(index))
            12 -> store(2)
            13 -> store(3)
            14 -> loadApps()
            15 -> {
                val next=Core.process(12,selected.joinToString("\u0000"),matches[index][0],s[9].toInt())
                prefs.edit().putStringSet(selectionKey,next.split('\u0000').dropLast(1).toSet()).apply()
                filter(query); return
            }
            16,17,18,20 -> message(effect)
            19 -> {
                val now=System.currentTimeMillis()
                result=listOf(text,Core.string(p[0].toInt()),now.toString())
                if(p[1]==1f) store(1,text,now)
                if(p[2]==1f) copy(text)
            }
            21 -> { message(21); activity?.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))) }
            22 -> return
            23 -> message(22)
            24 -> { filter(query); return }
        }
        refresh()
    }
    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        if(Core.call(-40,s,floatArrayOf(level.toFloat()))==1) speech.release()
    }
}
