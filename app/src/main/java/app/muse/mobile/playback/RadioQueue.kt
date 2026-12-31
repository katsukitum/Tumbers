package app.muse.mobile.playback

import android.content.SharedPreferences
import app.muse.mobile.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import kotlin.random.Random

internal fun SharedPreferences.entries(key:String)=runCatching{
    val rows=JSONArray(getString(key,"[]"))
    List(minOf(if(key=="files")300 else 100,rows.length())){i->
        val r=rows.getJSONArray(i)
        Entry(r.getString(0),r.getString(1),r.getString(2),r.optString(3).ifBlank{null},Source.valueOf(r.getString(4)),seconds=r.optLong(5))
    }.filter{it.inChannel(false) || (it.source==Source.Local && it.seconds in 30..899)}
}.getOrDefault(emptyList())

/** Music identities only. No stream URLs, device file names or artwork in the history. */
internal object WaveMemory{
    private const val key="wave.served"
    private const val age=3L*TasteEngine.DAY_MS
    private fun read(prefs:SharedPreferences,now:Long):List<Pair<String,Long>>{
        val entries=runCatching{JSONArray(prefs.getString(key,"[]"))}.getOrNull()?:return emptyList()
        return buildList{
            for(i in 0 until entries.length()){
                val row=entries.optJSONArray(i)?:continue
                val at=row.optLong(1)
                if(now-at in 0..age)add(row.optString(0) to at)
            }
        }
    }
    fun recent(prefs:SharedPreferences,now:Long=System.currentTimeMillis()):Set<String> =
        read(prefs,now).take(prefs.getInt("wave.window",75).coerceIn(1,150)).mapTo(hashSetOf()){it.first}

    @Synchronized fun remember(prefs:SharedPreferences,rows:List<Entry>,now:Long=System.currentTimeMillis()){
        val added=rows.mapNotNull{if(Matching.query(it).isBlank())null else it.recording() to now}
        if(added.isEmpty())return
        val out=JSONArray()
        (added+read(prefs,now)).distinctBy{it.first}.take(150).forEach{(song,at)->out.put(JSONArray().put(song).put(at))}
        prefs.edit().putString(key,out.toString()).apply()
    }
}

internal fun refillDue(index:Int,size:Int,threshold:Int,station:Boolean):Boolean =
    index in 0 until size && size-index-1<=if(station)threshold.coerceIn(1,6) else 1

internal fun SharedPreferences.waveInputs(queued:List<Entry>,personal:Boolean)=WavePool(
    favorites=entries("liked"),history=entries("history"),queued=queued,served=WaveMemory.recent(this),
    blocked=getStringSet("blocked",emptySet()).orEmpty(),
    rejected=getString("skips","").orEmpty().lines().toSet(),
    profile=TasteEngine.fromJson(getString("taste_profile",null)),
    preset=TroiPreset.byOrdinal(getInt("wave_preset",0)),personal=personal
)

private suspend fun related(catalog:Catalog,entry:Entry):List<Entry> = try{
    withTimeoutOrNull(3500){catalog.related(entry)}.orEmpty()
}catch(cancel:CancellationException){throw cancel}catch(_:Exception){emptyList()}

private suspend fun searchPool(catalog:Catalog,term:String):List<Entry>{
    val batches=mutableMapOf<Source,List<Entry>>()
    try{
        withTimeoutOrNull(5000){
            catalog.search(term,Kind.Track).collect{batch->batches[batch.source]=batch.entries.take(35)}
        }
    }catch(cancel:CancellationException){throw cancel}catch(_:Exception){}
    return batches.values.flatten()
}

internal suspend fun recommendations(
    catalog:Catalog,prefs:SharedPreferences,seed:Entry,played:List<Entry>,
    personal:Boolean=true,random:Random=Random.Default
):List<Entry> = withContext(Dispatchers.Default){
    val p=prefs.waveInputs(played,personal)
    val profile=p.profile
    val offline=prefs.entries("files").filter{it.source==Source.Local}
    // An on-device file never initiates an external search.
    if(seed.source==Source.Local){
        return@withContext WavePlanner.plan(p.copy(search=offline.shuffled(random),favorites=p.favorites.filter{it.source==Source.Local}),random=random)
    }
    val remote=p.favorites.filter{it.source!=Source.Local}
    val history=p.history.filter{it.source!=Source.Local}
    val anchors=(remote+history).distinctBy{it.artistKey()}.filter{
        it.artistKey()!=seed.artistKey() && WavePlanner.eligible(it,profile,p.blocked,p.rejected)
    }.sortedByDescending{TasteEngine.score(profile,it)}.take(6)
    val companion=if(personal)anchors.randomOrNull(random) else null
    val artist=Matching.artistOf(seed).trim()
    val terms=TroiEngine.patchQueries(p.preset,profile,remote,history)
    val query=when{
        !personal -> artist
        p.preset!=TroiPreset.MY_WAVE -> terms.randomOrNull(random)
        profile.favoriteGenres.isNotEmpty() && random.nextBoolean()->profile.favoriteGenres.random(random)
        else -> (TasteEngine.scenePeers(profile,remote,history)+artist).randomOrNull(random)
    }.orEmpty().ifBlank{artist}
    val groups=listOfNotNull(seed,companion).map{async{related(catalog,it)}}
    val results=async{if(query.isBlank())emptyList() else searchPool(catalog,query)}
    val suggestions=groups.awaitAll()
    val hits=results.await()
    val plan=p.copy(suggestions=suggestions,search=hits,favorites=if(personal)remote else emptyList())
    val tracks=WavePlanner.plan(plan,random=random)
    if(tracks.isNotEmpty())return@withContext tracks
    val secondary=(if(personal)terms else listOf(artist+" feat",artist+" audio")).filter{it!=query}.randomOrNull(random)
    val extra=secondary?.let{searchPool(catalog,it)}.orEmpty()
    WavePlanner.plan(plan.copy(search=extra+offline.shuffled(random),favorites=p.favorites),random=random)
}
