package app.muse.mobile.data

import app.muse.mobile.domain.*
import java.io.IOException
import javax.inject.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import app.tumbers.pipe.Pipe

@Singleton
class AudioExtractorRepository @Inject constructor(private val http: OkHttpClient):Catalog {
    private val links=LinkCache()
    private fun Pipe.Hit.entryOf(source:Source,kind:Kind)=
        Entry(url,title,by.orEmpty(),art,source,kind,seconds.coerceAtLeast(0))

    override fun search(query:String,kind:Kind)=channelFlow {
        fun request(source:Source,term:String)=launch(Dispatchers.IO){
            val result=try {
                Batch(source,ContentFilter.filter(Pipe.search(source==Source.YouTube,term,kind.name).map{it.entryOf(source,kind)}))
            } catch(e:CancellationException){throw e}
              catch(e:Exception){Batch(source,emptyList(),e.explain())}
            send(result)
        }
        request(Source.SoundCloud,query)
        request(Source.YouTube,query)
        if(kind==Kind.Track)request(Source.YouTube,Matching.refined(query))
    }.runningFold(emptyList<Batch>()){batches,batch->batches+batch}
        .drop(1).map{batches->
            val last=batches.last()
            val same=batches.filter{it.source==last.source}
            val entries=same.flatMap{it.entries}
            Batch(last.source,if(kind==Kind.Track)Matching.rank(query,entries) else entries,
                if(entries.isEmpty())last.error else null)
        }.flowOn(Dispatchers.Default)

    override suspend fun soundCloud(query:String)=withContext(Dispatchers.IO){
        ContentFilter.filter(Pipe.search(false,query,Kind.Track.name).map{it.entryOf(Source.SoundCloud,Kind.Track)})
    }
    private val suggestions=object:LinkedHashMap<String,Pair<Long,List<Entry>>>(24,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Pair<Long,List<Entry>>>)=size>32
    }
    override suspend fun related(entry:Entry):List<Entry>{
        if(entry.source==Source.Local)return emptyList()
        val now=android.os.SystemClock.elapsedRealtime()
        synchronized(suggestions){suggestions[entry.url]}?.let{(whenFetched,rows)->
            if(now-whenFetched in 0..120000)return rows
        }
        val clean=runInterruptible(Dispatchers.IO){
            ContentFilter.filter(Pipe.related(entry.url).take(45).map{it.entryOf(entry.source,Kind.Track)})
        }
        if(clean.isNotEmpty())synchronized(suggestions){suggestions[entry.url]=now to clean}
        return clean
    }
    override suspend fun expand(entry:Entry)=withContext(Dispatchers.IO){
        if(entry.kind==Kind.Track)return@withContext listOf(entry)
        ContentFilter.filter(Pipe.expand(entry.url,entry.kind==Kind.Artist).map{it.entryOf(entry.source,Kind.Track)})
    }
    override fun invalidate(url:String){links.invalidate(url)}
    // Called on Media3 loader threads. Never persist temporary URLs.
    override fun resolve(url:String):Link=variants(url).first()
    override fun variants(url:String):List<Link> = links.variants(url){
        try{
            val now=System.currentTimeMillis()
            Pipe.audio(url).distinctBy{it.url}.mapNotNull{audio->
                val uri=audio.url.toHttpUrlOrNull()?.takeIf{it.isHttps}?:return@mapNotNull null
                val expiry=uri.queryParameter("expire")?.toLongOrNull()?.times(1000)
                if(expiry!=null && expiry<=now)return@mapNotNull null
                Link(audio.url,minOf(expiry?:Long.MAX_VALUE,now+600000),audio.bitrate,
                    Delivery.valueOf(audio.delivery))
            }.sortedWith(compareByDescending<Link>{url.contains("soundcloud.com/") && it.delivery==Delivery.HLS}
                .thenByDescending{it.bitrate})
        }catch(e:Exception){throw IOException(e.explain(),e)}
    }
    override suspend fun alternate(entry:Entry):Entry?{
        if(entry.source!=Source.SoundCloud)return super.alternate(entry)
        val query=Matching.query(entry).ifBlank{return null}
        return withContext(Dispatchers.IO){
            val hits=Pipe.search(true,query,Kind.Track.name).map{it.entryOf(Source.YouTube,Kind.Track)}
            Matching.fallback(entry,ContentFilter.filter(hits))
        }
    }
    override suspend fun segments(url:String):List<Segment> = withContext(Dispatchers.IO){
        val id=url.toHttpUrlOrNull()?.queryParameter("v")?:return@withContext emptyList()
        if(!id.matches(Regex("[a-zA-Z0-9_-]{11}")))return@withContext emptyList()
        val endpoint=okhttp3.HttpUrl.Builder().scheme("https").host("sponsor.ajay.app")
            .addPathSegments("api/skipSegments").addQueryParameter("videoID",id)
            .addQueryParameter("categories","[\"sponsor\",\"music_offtopic\"]").build()
        http.newCall(okhttp3.Request.Builder().url(endpoint).build()).execute().use{r->
            if(!r.isSuccessful)return@withContext emptyList()
            val list=JSONArray(r.body?.string()?:"[]")
            (0 until list.length()).mapNotNull{ i->
                val obj=list.getJSONObject(i)
                if(obj.optString("actionType")!="skip")return@mapNotNull null
                val range=obj.getJSONArray("segment")
                Segment((range.getDouble(0)*1000).toLong(),(range.getDouble(1)*1000).toLong())
            }
        }
    }
}
