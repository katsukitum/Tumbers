package app.muse.mobile.playback

import android.content.SharedPreferences
import app.muse.mobile.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray

private fun SharedPreferences.entries(key:String)=runCatching{
    val rows=JSONArray(getString(key,"[]"))
    List(minOf(60,rows.length())){i->
        val r=rows.getJSONArray(i)
        Entry(r.getString(0),r.getString(1),r.getString(2),r.optString(3),Source.valueOf(r.getString(4)),seconds=r.optLong(5))
    }.filter{it.inChannel(false) && it.source!=Source.Local}
}.getOrDefault(emptyList())

suspend fun recommendations(catalog:Catalog,prefs:SharedPreferences,seed:Entry,played:List<Entry>)=withContext(Dispatchers.Default){
    val likes=prefs.entries("liked")
    val recent=prefs.entries("history").take(22)
    val taste=TasteEngine.fromJson(prefs.getString("taste_profile",null))
    val preset=TroiPreset.byOrdinal(prefs.getInt("wave_preset",0))
    val terms=TroiEngine.patchQueries(preset,taste,likes,recent,seed)
    val hits=terms.map{q->async{
        val rows=mutableListOf<Entry>()
        try{withTimeoutOrNull(5500){catalog.search(q,Kind.Track).collect{rows+=ContentFilter.filter(it.entries)}}}
        catch(x:CancellationException){throw x}catch(_:Exception){}
        rows
    }}.awaitAll().flatten()
    val blocked=prefs.getStringSet("blocked",emptySet()).orEmpty()
    val skipped=prefs.getString("skips","").orEmpty().lines().toSet()+taste.rejectedKeys
    fun choose(history:List<Entry>)=Radio.select(seed,hits+likes,history,likes,skipped,blocked,taste,preset)
    choose(played.takeLast(40)+recent).ifEmpty{choose(played.takeLast(6)+recent.take(6))}
}
