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

private val Context.modelDir get() = filesDir.resolve("model-import")
private val Context.previous get() = filesDir.resolve("model-previous")
private val Context.staging get() = filesDir.resolve("model-staging")

internal fun Context.installedModel():Int {
    if(!modelDir.exists() && previous.exists()) previous.renameTo(modelDir)
    return runCatching { modelDir.resolve("kind").readText().toInt() }.getOrDefault(0)
}

private fun InputStream.writeLimited(file:File, limit:Long):Long = file.outputStream().use { out ->
    val block=ByteArray(128*1024)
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

// Paths and sizes come from the validated Blood plan. Never extract to a
// destination constructed from a ZIP entry or a document provider's filename.
private fun Context.unpack(zip:ZipFile):Int {
    require(zip.size()<=32)
    val manifest=zip.entries().asSequence().filterNot { it.isDirectory }.joinToString("\u0000") {
        require('\u0000' !in it.name && it.name.length<=255)
        "${it.name}\u0000${it.size}\u0000${it.crc}"
    }
    val plan=Core.process(91,manifest,time=filesDir.usableSpace).split('\u0000')
    for((source,name,size) in plan.drop(1).chunked(3)) {
        val entry=checkNotNull(zip.getEntry(source))
        CheckedInputStream(zip.getInputStream(entry),CRC32()).use {
            check(it.writeLimited(staging.resolve(name),size.toLong())==entry.size)
            check(it.checksum.value==entry.crc)
        }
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
        check(binder.get(15,TimeUnit.SECONDS).transact(IBinder.FIRST_CALL_TRANSACTION,request,response,0))
        check(response.readInt()==1)
    } finally {
        request.recycle()
        response.recycle()
        unbindService(connection)
    }
}

internal fun Goccia.importModel(uri:Uri, grant:DragAndDropPermissions?=null) {
    if(uri.scheme!="content" || Core.call(75,s,Core.empty)!=29) {
        grant?.release()
        return
    }
    releaseModel()
    refresh()
    io.execute {
        val archive=cacheDir.resolve("import.zip")
        val result=try {
            staging.deleteRecursively()
            check(staging.mkdir())
            archive.delete()
            val limit=minOf(3200L*1024*1024,filesDir.usableSpace-512L*1024*1024)
            checkNotNull(contentResolver.openInputStream(uri)).use { it.writeLimited(archive,limit) }
            val kind=ZipFile(archive).use { unpack(it) }
            archive.delete()
            probe(kind)
            staging.resolve("kind").writeText(kind.toString())
            previous.deleteRecursively()
            if(modelDir.exists()) check(modelDir.renameTo(previous))
            if(!staging.renameTo(modelDir)) {
                previous.renameTo(modelDir)
                error("Could not install model")
            }
            previous.deleteRecursively()
            74+kind
        } catch(e:Exception) {
            78
        } finally {
            archive.delete()
            staging.deleteRecursively()
            grant?.release()
        }
        main.post { event(result); message(if(result==78) 27 else 26) }
    }
}

internal fun Goccia.removeModel() {
    io.execute {
        val removed=runCatching {
            previous.deleteRecursively()
            staging.deleteRecursively()
            check(modelDir.renameTo(staging))
            staging.deleteRecursively()
        }.isSuccess
        main.post { event(if(removed) 79 else 78); message(if(removed) 28 else 29) }
    }
}
