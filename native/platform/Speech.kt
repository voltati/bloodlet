package it.goccia.voce

import android.content.Context
import android.app.ActivityManager
import android.media.*
import android.os.*
import com.k2fsa.sherpa.onnx.*
import java.io.File
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicReference

enum class Model { Parakeet, Whisper, ImportedWhisper, ImportedParakeet }
const val RATE=16000
const val LIMIT=120

internal object BloodAudio {
    val available=Core.call(-16,FloatArray(16),Core.empty)==0
    val full=available
    private external fun pcm(input:ShortArray,offset:Int,n:Int,step:Int,out:FloatArray?):Float
    fun amplitude(input:ShortArray,length:Int)=pcm(input,0,length,0,null)
    fun normalize(input:ShortArray,out:FloatArray)=pcm(input,0,out.size,-1,out).toInt()
    fun pause(input:ShortArray,offset:Int,length:Int,step:Int)=pcm(input,offset,length,step,null).toInt()
}

internal object Audio {
    fun amplitude(pcm:ShortArray,n:Int)=BloodAudio.amplitude(pcm,n).also { check(it>=0) }
    fun normalize(pcm:ShortArray,out:FloatArray)=BloodAudio.normalize(pcm,out).also { check(it>=0) }
    fun pause(pcm:ShortArray)=BloodAudio.pause(pcm,0,pcm.size,-2).also { check(it>=0) }
}

internal class AudioSegments(private val emit:AudioSegments.(ShortArray,Int)->Unit) {
    val cursor=FloatArray(16).also { Core.call(-16,it,Core.empty) }
    private var pcm=ShortArray(cursor[6].toInt())
    private val spare=AtomicReference<ShortArray?>()
    fun recycle(input:ShortArray) { if(input.size==cursor[10].toInt()) spare.set(input) }
    fun append(input:ShortArray,count:Int) {
        var cut=Core.block(cursor,input,count,pcm)
        if(cut == -2) {
            pcm=pcm.copyOf(cursor[6].toInt())
            cut=Core.block(cursor,input,count,pcm)
        }
        check(cut>=0)
        if(cut>0) {
            val tail=spare.getAndSet(null) ?: ShortArray(cursor[10].toInt())
            pcm.copyInto(tail,0,cut,cursor[7].toInt())
            emit(pcm,cut)
            pcm=tail
        }
    }
    fun finish() {
        val n=Core.call(-17,cursor,Core.empty)
        if(n>0) emit(pcm,n)
    }
}

private fun Context.prepareModel(p:FloatArray,model:Model,resident:Model?=null,length:Int=-1,available:Int=0):Int {
    p[0]=model.ordinal.toFloat(); p[1]=Runtime.getRuntime().availableProcessors().toFloat()
    p[10]=resident?.ordinal?.toFloat() ?: -1f
    p[11]=length.toFloat(); p[12]=available.toFloat()
    p[13]=(resources.configuration.locales[0].language=="it").bit
    return Core.call(-18,p,Core.empty).also { require(it>=0) }
}

private fun Context.openModel(p:FloatArray,model:Model,dir:File?):OfflineRecognizer {
    val f=Core.process(90,dir?.absolutePath.orEmpty(),model=model.ordinal).split('\u0000')
    if(p[7]==0f) for(path in f) require(File(path).run { isFile && length()>0 })
    val config=OfflineModelConfig(tokens=f[0],modelType=Core.string(p[8].toInt()),numThreads=p[2].toInt())
    if(p[9]==0f) config.transducer=OfflineTransducerModelConfig(encoder=f[1],decoder=f[2],joiner=f[3])
    else config.whisper=OfflineWhisperModelConfig(encoder=f[1],decoder=f[2],language=Core.string(p[9].toInt()))
    return OfflineRecognizer(if(dir==null) assets else null,OfflineRecognizerConfig(modelConfig=config))
}

internal fun validateImportedModel(context:Context,directory:File,ordinal:Int) {
    val model=requireNotNull(Model.entries.getOrNull(ordinal))
    val p=FloatArray(15)
    context.prepareModel(p,model)
    require(p[7]==0f)
    // Sherpa's constructor rejects a null recognizer handle. Exercise it
    // through the public native stream API before publishing the directory.
    val probe=context.openModel(p,model,directory)
    try { probe.createStream().use { check(it.ptr!=0L) } }
    finally { probe.release() }
}

class Recognizer(private val context:Context) {
    private var current:Model?=null
    private var engine:OfflineRecognizer?=null
    private val p=FloatArray(15)
    fun release() { engine?.release(); engine=null; current=null }
    private fun load(model:Model,action:Int):OfflineRecognizer {
        if(action==0) return checkNotNull(engine)
        release()
        val dir=if(p[7]==0f) File(context.filesDir,"model-import")
            else context.modelFiles(model,Core.process(90,model=model.ordinal).split('\u0000'))
        return context.openModel(p,model,dir).also { engine=it; current=model; p[14]=p[9] }
    }
    // Called only on the serial inference worker, never on the audio thread.
    fun preload(model:Model) {
        val memory=context.getSystemService(ActivityManager::class.java).snapshot()
        if(Core.call(-46,memory,Core.empty)==1) load(model,context.prepareModel(p,model,current))
    }
    fun transcribe(audio:ShortArray,length:Int,model:Model):String {
        require(length>=0)
        val action=context.prepareModel(p,model,current,length,audio.size)
        if(action==2) return ""
        val samples=FloatArray(length)
        if(Audio.normalize(audio,samples)<=p[6]) return ""
        val r=load(model,action)
        val stream=r.createStream()
        try {
            stream.acceptWaveform(samples,p[3].toInt())
            r.decode(stream)
            return r.getResult(stream).text.trim()
        } finally { stream.release() }
    }
}

private fun ActivityManager.snapshot():FloatArray {
    val m=ActivityManager.MemoryInfo().also(::getMemoryInfo)
    return floatArrayOf(m.lowMemory.bit,isLowRamDevice.bit,m.availMem/1048576f,m.threshold/1048576f,m.totalMem/1048576f)
}

internal class Speech(private val app:Goccia) {
    private val worker=Executors.newSingleThreadExecutor()
    private val capture=Executors.newSingleThreadExecutor()
    private val engine=Recognizer(app)
    private val unload=Runnable { worker.execute { engine.release() } }
    @Volatile var stop=false
    @Volatile var cancelled=false
    fun release() { app.main.removeCallbacks(unload); unload.run() }
    private fun schedule() {
        val mem=app.getSystemService(ActivityManager::class.java).snapshot()
        app.main.postDelayed(unload,Core.call(-19,mem,Core.empty).toLong())
    }
    @android.annotation.SuppressLint("MissingPermission")
    fun start() {
        stop=false; cancelled=false
        val p=FloatArray(19)
        p[4]=AudioRecord.getMinBufferSize(16000,16,2).toFloat()
        Core.call(-20,app.s,p)
        val model=Model.entries[p[0].toInt()]
        val service=app.inserter?.takeIf { p[5]==1f }
        val initial=service?.focusedEditor()
        val target=when(val action=Core.call(-90,p,floatArrayOf(0f,(initial!=null).bit))) {
            0 -> null
            1 -> app.io.submit<InsertService.Snapshot?> { service?.snapshot() }
            else -> { app.event(action); return }
        }
        app.main.removeCallbacks(unload)
        capture.execute {
            val parts=mutableListOf<Future<String>>()
            var preload:Future<*>?=null
            var text=""
            try {
                val segments=AudioSegments { pcm,n ->
                    p[13]=n.toFloat(); p[16]=parts.size.toFloat()
                    check(Core.call(-91,p,cursor)>=0)
                    parts.add(worker.submit<String> { try { engine.transcribe(pcm,n,model) } finally { recycle(pcm) } })
                }
                val mic=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,p[2].toInt(),16,2,p[4].toInt())
                try {
                    mic.startRecording()
                    check(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                    preload=worker.submit {
                        try { engine.preload(model) }
                        catch(e:Exception) { android.util.Log.w("Goccia","Precaricamento rinviato",e) }
                    }
                    val block=ShortArray(p[3].toInt())
                    val c=segments.cursor
                    while(!stop && c[5]>0) {
                        val read=mic.read(block,0,c[5].toInt())
                        check(read>0)
                        segments.append(block,read)
                        app.amplitude=c[2]
                        if(c[4]==1f) {
                            val elapsed=c[3]
                            app.main.post { app.notifyCore(-90,floatArrayOf(5f,elapsed)); app.refresh() }
                        }
                    }
                } finally { mic.release(); app.amplitude=0f }
                val transition=Core.call(-90,p,floatArrayOf(1f,stop.bit,cancelled.bit,segments.cursor[5]))
                check(transition>=0)
                if(transition>0) {
                    app.main.post { app.event(transition) }
                    segments.finish()
                    p[13]=0f; p[16]=parts.size.toFloat()
                    check(Core.call(-91,p,segments.cursor)>=0)
                    val results=ArrayList<String>(parts.size)
                    while(true) {
                        val next=Core.call(-90,p,floatArrayOf(2f,cancelled.bit))
                        check(next>=0)
                        if(next==0) break
                        results.add(parts[next-1].get())
                    }
                    text=Core.process(6,results.joinToString("\u0000"))
                    val before=runCatching { target?.get() }.getOrNull()
                    val current=service?.takeIf { app.inserter===it }
                    val focused=current?.focusedEditor()
                    val insert=Core.call(-90,p,floatArrayOf(3f,cancelled.bit,text.isBlank().bit,
                        (current!=null).bit,(focused==initial).bit,(before!=null).bit,(before?.node==initial).bit))
                    if(insert==1 && Core.call(-90,p,floatArrayOf(4f,cancelled.bit))==1)
                        p[17]=runCatching { service!!.insert(before!!,text) }.getOrDefault(false).bit
                }
            } catch(e:Exception) {
                android.util.Log.e("Goccia","Dettatura",e); p[11]=1f
            } finally {
                preload?.cancel(false)
                parts.forEach { it.cancel(false) }
            }
            app.main.post {
                p[18]=cancelled.bit
                app.event(Core.call(-92,app.s,p),text)
                schedule()
            }
        }
    }
}
