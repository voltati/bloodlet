package it.goccia.voce

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.zip.*

internal fun Context.modelFiles(model:Model,paths:List<String>):File? = try {
    ZipFile(applicationInfo.sourceDir).use { zip ->
        val entries=paths.map { zip.getEntry("assets/$it") ?: return null }
        val manifest=entries.joinToString("\u0000") { "${it.name}\u0000${it.size}\u0000${it.crc}" }
        fun step(op:Int,data:String="")=Core.process(op,manifest,data,time=cacheDir.usableSpace,model=model.ordinal)
        val plan=step(7).split('\u0000')
        val dir=File(cacheDir,plan[0])
        val ready=File(dir,plan[1])
        val tmp=File(dir,plan[2])
        val names=plan.drop(3).dropLast(1)
        if(step(8,names.joinToString("\u0000") { File(ready,it).length().toString() })=="ready") return ready
        dir.deleteRecursively()
        if(step(9)!="extract" || !tmp.mkdirs()) return null
        try {
            val written=entries.mapIndexed { i,entry ->
                CheckedInputStream(zip.getInputStream(entry),CRC32()).use { input ->
                    val size=File(tmp,names[i]).outputStream().use { input.copyTo(it,128*1024) }
                    "$size\u0000${input.checksum.value}"
                }
            }
            ready.takeIf { step(10,written.joinToString("\u0000"))=="publish" && tmp.renameTo(ready) }
        } finally { tmp.deleteRecursively() }
    }
} catch(e:IOException) { null } catch(e:IllegalArgumentException) { null }
