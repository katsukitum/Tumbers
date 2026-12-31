package app.muse.mobile.playback

import java.io.File

/**
 * SmartOfflineManager: manages offline audio cache quota (1 GB / 3 GB / 5 GB / Unlimited),
 * LRU cleanup, and full cache clearing.
 */
object SmartOfflineManager {
    val limitOptionsMb = listOf(1024L, 3072L, 5120L, 0L)
    val limitLabels = listOf("1 ГБ", "3 ГБ", "5 ГБ", "Без лимита")

    fun offlineDir(cacheDir:File):File = File(cacheDir,"offline")

    fun sizeBytes(cacheDir:File):Long =
        offlineDir(cacheDir).listFiles()?.filter{it.isFile}?.sumOf{it.length()} ?: 0L

    fun enforceLimit(cacheDir:File,maxMb:Long):Int{
        if(maxMb<=0L)return 0
        val maxBytes=maxMb*1024L*1024L
        val files=offlineDir(cacheDir).listFiles()?.filter{it.isFile}?.sortedBy{it.lastModified()} ?: return 0
        var total=files.sumOf{it.length()}
        var removed=0
        for(f in files){
            if(total<=maxBytes)break
            val len=f.length()
            if(f.delete()){
                total-=len
                removed++
            }
        }
        return removed
    }

    fun clearAll(cacheDir:File):Int{
        val files=offlineDir(cacheDir).listFiles()?.filter{it.isFile} ?: return 0
        var removed=0
        for(f in files)if(f.delete())removed++
        return removed
    }
}
