package it.goccia.voce

import android.app.Service
import android.content.*
import android.net.Uri
import android.os.*
import android.view.DragAndDropPermissions
import java.io.File
import java.io.InputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.zip.*

private val modelStorage=Core.process(112).split('\u0000')
private val Context.modelDir get() = filesDir.resolve(modelStorage[0])
private val Context.previous get() = filesDir.resolve(modelStorage[1])
private val Context.staging get() = filesDir.resolve(modelStorage[2])

private fun Context.moveModel(op:Int):Boolean =
    Core.process(op,arg=modelDir.exists().bit.toInt(),model=previous.exists().bit.toInt())
        .split('\u0000').dropLast(1).chunked(2).all { (source,target) ->
            filesDir.resolve(source).renameTo(filesDir.resolve(target))
        }

internal fun Context.installedModel():Int {
    moveModel(115)
    return runCatching { modelDir.resolve(modelStorage[3]).readText().toInt() }.getOrDefault(0)
}

private fun InputStream.writeLimited(file:File, limit:Long):Long = file.outputStream().use { out ->
    val block=ByteArray(modelStorage[5].toInt())
    var total=0L
    while(true) {
        val n=read(block)
        if(n<0) break
        total+=n
        require(total<=limit)
        out.write(block,0,n)
    }
    total
}

internal fun ZipFile.extract(entry:ZipEntry,file:File,limit:Long):String =
    CheckedInputStream(getInputStream(entry),CRC32()).use {
        val size=it.writeLimited(file,limit)
        "$size\u0000${it.checksum.value}"
    }

// Paths and sizes come from the validated Blood plan. Never extract to a
// destination constructed from a ZIP entry or a document provider's filename.
private fun Context.unpack(zip:ZipFile):Int {
    val limit=Core.call(-98,floatArrayOf(zip.size().toFloat()),Core.empty)
    require(limit>0)
    val manifest=zip.entries().asSequence().filterNot { it.isDirectory }.joinToString("\u0000") {
        require('\u0000' !in it.name && it.name.length<=limit)
        "${it.name}\u0000${it.size}\u0000${it.crc}"
    }
    val plan=Core.process(91,manifest,time=filesDir.usableSpace).split('\u0000')
    for((source,name,size) in plan.drop(1).chunked(3)) {
        val entry=checkNotNull(zip.getEntry(source))
        val written=zip.extract(entry,staging.resolve(name),size.toLong())
        Core.process(114,"${entry.size}\u0000${entry.crc}",written)
    }
    return plan.first().toInt()
}

// Native loaders can terminate their process on incompatible graphs. Probe
// the staged model in a non-exported secondary process before switching.
class ModelProbe:Service() {
    override fun onBind(intent:Intent):IBinder = object:Binder() {
        override fun onTransact(code:Int,data:Parcel,reply:Parcel?,flags:Int):Boolean {
            if(code!=FIRST_CALL_TRANSACTION) return super.onTransact(code,data,reply,flags)
            val ok=runCatching { validateImportedModel(this@ModelProbe,staging,data.readInt()) }.isSuccess
            reply?.writeInt(if(ok) 1 else 0)
            return true
        }
    }
}

private fun Context.probe(kind:Int) {
    val binder=CompletableFuture<IBinder>()
    val connection=object:ServiceConnection {
        override fun onServiceConnected(name:ComponentName, service:IBinder) { binder.complete(service) }
        override fun onServiceDisconnected(name:ComponentName) { binder.cancel(false) }
    }
    check(bindService(Intent(this,ModelProbe::class.java),connection,Context.BIND_AUTO_CREATE))
    val request=Parcel.obtain()
    val response=Parcel.obtain()
    try {
        request.writeInt(kind)
        check(binder.get(modelStorage[6].toLong(),TimeUnit.SECONDS).transact(IBinder.FIRST_CALL_TRANSACTION,request,response,0))
        check(response.readInt()==1)
    } finally {
        request.recycle()
        response.recycle()
        unbindService(connection)
    }
}

private fun Goccia.modelResult(op:Int,value:Float) {
    val p=floatArrayOf(value)
    main.post { notifyCore(op,p); message(p[0].toInt()) }
}

internal fun Goccia.importModel(uri:Uri, grant:DragAndDropPermissions?=null) {
    if(Core.call(-95,s,floatArrayOf((uri.scheme==ContentResolver.SCHEME_CONTENT).bit))!=29) {
        grant?.release()
        return
    }
    releaseModel()
    refresh()
    io.execute {
        val archive=cacheDir.resolve(modelStorage[4])
        val result=try {
            staging.deleteRecursively()
            check(staging.mkdir())
            archive.delete()
            val limit=Core.process(113,time=filesDir.usableSpace).toLong()
            checkNotNull(contentResolver.openInputStream(uri)).use { it.writeLimited(archive,limit) }
            val kind=ZipFile(archive).use { unpack(it) }
            archive.delete()
            probe(kind)
            staging.resolve(modelStorage[3]).writeText(kind.toString())
            previous.deleteRecursively()
            if(!moveModel(116)) {
                moveModel(115)
                error("Could not install model")
            }
            previous.deleteRecursively()
            kind
        } catch(e:Exception) {
            0
        } finally {
            archive.delete()
            staging.deleteRecursively()
            grant?.release()
        }
        modelResult(-96,result.toFloat())
    }
}

internal fun Goccia.removeModel() {
    io.execute {
        val removed=runCatching {
            previous.deleteRecursively()
            staging.deleteRecursively()
            check(moveModel(117))
            staging.deleteRecursively()
        }.isSuccess
        modelResult(-97,removed.bit)
    }
}
