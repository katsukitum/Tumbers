package app.muse.mobile.domain

import org.json.JSONArray
import org.json.JSONObject

data class ListenEvent(
    val url:String,
    val title:String,
    val artist:String,
    val listenedMs:Long,
    val timestampMs:Long
)

data class CapsuleStats(
    val periodDays:Int,
    val totalMinutes:Int,
    val playCount:Int,
    val topTracks:List<Pair<String,Int>>,
    val topArtists:List<Pair<String,Int>>,
    val discoveryPercent:Int
)

/**
 * 100% local, privacy-first listening analytics ("Капсула звука").
 * Never sends any data to external servers.
 */
object SoundCapsuleEngine {
    const val MAX_EVENTS = 600

    fun record(events:List<ListenEvent>,entry:Entry,listenedMs:Long,nowMs:Long=System.currentTimeMillis()):List<ListenEvent>{
        if(listenedMs<10_000L)return events
        val artist=Matching.artistOf(entry).ifBlank{entry.by}.ifBlank{"Tumbers"}
        val next=ListenEvent(entry.url,entry.title,artist,listenedMs.coerceAtMost(900_000L),nowMs)
        return (events+next).takeLast(MAX_EVENTS)
    }

    fun compute(events:List<ListenEvent>,days:Int,nowMs:Long=System.currentTimeMillis()):CapsuleStats{
        val cutoff=nowMs-days.toLong()*TasteEngine.DAY_MS
        val inPeriod=events.filter{it.timestampMs>=cutoff}
        val beforePeriodUrls=events.filter{it.timestampMs<cutoff}.map{it.url}.toSet()
        val totalMin=(inPeriod.sumOf{it.listenedMs}/60_000L).toInt()
        val trackCounts=inPeriod.groupingBy{"${it.title} — ${it.artist}"}.eachCount()
            .entries.sortedByDescending{it.value}.take(5).map{it.key to it.value}
        val artistCounts=inPeriod.groupingBy{it.artist}.eachCount()
            .entries.sortedByDescending{it.value}.take(5).map{it.key to it.value}
        val uniqueInPeriod=inPeriod.map{it.url}.toSet()
        val newTracks=uniqueInPeriod.count{it !in beforePeriodUrls}
        val discoveryPct=if(uniqueInPeriod.isEmpty()) 0 else ((newTracks*100f)/uniqueInPeriod.size).toInt().coerceIn(0,100)
        return CapsuleStats(days,totalMin,inPeriod.size,trackCounts,artistCounts,discoveryPct)
    }

    fun toJson(events:List<ListenEvent>):String{
        val arr=JSONArray()
        events.takeLast(MAX_EVENTS).forEach{e->
            arr.put(JSONObject().apply{
                put("u",e.url);put("t",e.title);put("a",e.artist);put("d",e.listenedMs);put("ts",e.timestampMs)
            })
        }
        return arr.toString()
    }

    fun fromJson(raw:String?):List<ListenEvent> = runCatching{
        if(raw.isNullOrBlank())return emptyList()
        val arr=JSONArray(raw)
        List(arr.length()){i->
            val o=arr.getJSONObject(i)
            ListenEvent(o.optString("u"),o.optString("t"),o.optString("a"),o.optLong("d"),o.optLong("ts"))
        }
    }.getOrDefault(emptyList())
}
