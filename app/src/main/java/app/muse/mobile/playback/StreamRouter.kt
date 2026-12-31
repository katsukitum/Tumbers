package app.muse.mobile.playback

import androidx.media3.common.MediaItem
import app.muse.mobile.domain.*
import java.io.IOException
import kotlinx.coroutines.*

internal val MediaItem.queueKey:String get()=mediaMetadata.extras?.getString("queueId")?:mediaId

/** Prefer a different transport before trying another bitrate of the same transport. */
internal fun orderStreams(links:List<Link>,economy:Boolean):List<Link>{
    val unique=links.distinctBy{it.url}
    val ranked=if(economy)unique.sortedBy{if(it.bitrate>0)it.bitrate else Int.MAX_VALUE} else unique
    return (ranked.distinctBy{it.delivery}+ranked).distinctBy{it.url}.take(3)
}

internal data class Route(
    val source:Entry,
    val remaining:List<Link> = emptyList(),
    val failed:Set<String> = emptySet(),
    val renewed:Boolean=false,
    val switched:Boolean=false,
    val selected:Link?=null,
    val personalCopy:Boolean=false
)

/**
 * The durable queue item is never replaced with an expiring media URL.
 * Attempts belong to a queue occurrence, including when a song appears twice.
 */
internal class StreamRouter(
    private val catalog:Catalog,
    private val scope:CoroutineScope,
    private val economy:()->Boolean
){
    private val routes=object:LinkedHashMap<String,Route>(24,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Route>)=size>48
    }
    private fun get(key:String)=synchronized(routes){routes[key]}
    private fun put(key:String,route:Route)=synchronized(routes){routes[key]=route}
    fun source(item:MediaItem)=get(item.queueKey)?.source?:item.entry()
    fun reset(key:String){synchronized(routes){routes.remove(key)}}

    private suspend fun alternate(song:Entry,ms:Long):Entry?{
        if(Matching.query(song).isBlank())return null
        // A slow blocking metadata request must not hold up the original recording.
        val lookup=scope.async(Dispatchers.IO){
            try{catalog.alternate(song)}catch(e:CancellationException){throw e}catch(_:Exception){null}
        }
        return try{withTimeoutOrNull(ms){lookup.await()}}finally{lookup.cancel()}
    }

    suspend fun open(item:MediaItem,copy:java.io.File?=null):Link{
        val key=item.queueKey
        val song=item.entry()
        val previous=get(key)
        if(previous==null && copy?.isFile==true){
            val local=Link(android.net.Uri.fromFile(copy).toString(),Long.MAX_VALUE,0,Delivery.PROGRESSIVE_HTTP)
            put(key,Route(song,selected=local,personalCopy=true))
            return local
        }
        val preferred=if(previous==null && song.source==Source.YouTube &&
            item.mediaMetadata.extras?.getBoolean("direct")!=true)alternate(song,1050) else null
        var route=previous?:Route(preferred?:song)
        currentCoroutineContext().ensureActive()
        put(key,route)
        route.selected?.takeIf{it.expires>System.currentTimeMillis()+5000}?.let{return it}
        val valid=route.remaining.filter{it.expires>System.currentTimeMillis()+5000}
        val fresh=if(valid.isNotEmpty())valid else withContext(Dispatchers.IO){
            try{orderStreams(catalog.variants(route.source.url),economy())}
            catch(e:IOException){
                if(preferred==null)throw e
                route=Route(song,switched=true)
                orderStreams(catalog.variants(song.url),economy())
            }
        }
        currentCoroutineContext().ensureActive()
        val choices=fresh.filterNot{it.url in route.failed}
        val link=choices.firstOrNull()?:throw IOException("Нет доступных аудиодорожек")
        put(key,route.copy(remaining=choices.drop(1),selected=link))
        return link
    }

    suspend fun advance(item:MediaItem,http:Int?,transient:Boolean):Boolean{
        val key=item.queueKey
        val original=item.entry()
        val route=get(key)?:return false
        if(route.personalCopy && original.source!=Source.Local){
            // A missing or unreadable personal copy must not mask a working catalogue item.
            put(key,Route(original))
            return true
        }
        if(route.remaining.any{it.expires>System.currentTimeMillis()+5000} && http!=401 && http!=403){
            put(key,route.copy(selected=null,failed=route.failed+listOfNotNull(route.selected?.url)))
            return true
        }
        if(!route.renewed && (http==410 || transient)){
            catalog.invalidate(route.source.url)
            put(key,route.copy(renewed=true,selected=null,remaining=emptyList(),failed=emptySet()))
            delay(350)
            return true
        }
        if(route.switched || item.mediaMetadata.extras?.getBoolean("direct")==true)return false
        val replacement=if(route.source.url!=original.url)original else alternate(original,5200)
        currentCoroutineContext().ensureActive()
        if(replacement==null || replacement.url==route.source.url)return false
        put(key,Route(replacement,switched=true))
        return true
    }
}
