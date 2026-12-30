package app.muse.mobile.domain

import org.json.JSONArray
import org.json.JSONObject

data class TasteState(
    val artists:Map<String,Int> = emptyMap(),
    val genres:Map<String,Int> = emptyMap(),
    val rejectedKeys:Set<String> = emptySet(),
    val favoriteGenres:List<String> = emptyList(),
    val favoriteArtists:List<String> = emptyList(),
    val onboarded:Boolean = false
)

object TasteEngine {
    const val LIKE_SCORE = 5
    const val COMPLETE_SCORE = 3
    const val NEGATIVE_SCORE = -10

    val vibeGenres = listOf(
        "Русский рэп",
        "Поп-хиты",
        "Фонк / Электроника",
        "Рок / Альтернатива",
        "Кальянный / Лирика",
        "Зарубежный хип-хоп"
    )

    val vibeArtists = listOf(
        "Miyagi & Эндшпиль",
        "Скриптонит",
        "MACAN",
        "Баста",
        "Zivert",
        "Kizaru",
        "Friendly Thug 52",
        "Три дня дождя",
        "The Weeknd",
        "Travis Scott",
        "Playboi Carti",
        "Billie Eilish",
        "Кино",
        "INSTASAMKA"
    )

    val coldStartQueries = listOf(
        "русский рэп новинки 2026",
        "популярная музыка 2026 чарт",
        "фонк дрифт 2026",
        "зарубежные хиты 2026",
        "lofi chill beats"
    )

    private val genreKeywords = mapOf(
        "Русский рэп" to listOf("рэп","rap","реп","miyagi","скриптонит","macan","kizaru","баста","friendly thug","og buda","oxxxymiron","pharaoh","big baby tape"),
        "Поп-хиты" to listOf("поп","pop","хит","чарт","zivert","instasamka","анна асти","anna asti","jony","моя мишель","billie eilish","the weeknd"),
        "Фонк / Электроника" to listOf("phonk","фонк","drift","дрифт","electro","edm","house","techno","dnb","lofi","chill","synth","hyperpop","club","remix"),
        "Рок / Альтернатива" to listOf("рок","rock","punk","панк","metal","indie","инди","альтернатива","кино","цой","три дня дождя","король и шут","земфира"),
        "Кальянный / Лирика" to listOf("кальян","лирика","грустн","медляк","душевн","hammali","navai","rauf","faik","jah khalib","мота","мот","andrey lenitsky"),
        "Зарубежный хип-хоп" to listOf("hip-hop","hip hop","trap","drill","travis scott","playboi carti","drake","kendrick","yeat","future","21 savage","metro boomin","eminem")
    )

    private val genreSearchTerms = mapOf(
        "Русский рэп" to "русский рэп",
        "Поп-хиты" to "популярная поп музыка",
        "Фонк / Электроника" to "фонк электроника",
        "Рок / Альтернатива" to "русский рок альтернатива",
        "Кальянный / Лирика" to "кальянный рэп лирика",
        "Зарубежный хип-хоп" to "зарубежный хип-хоп рэп"
    )

    fun inferGenres(entry:Entry):List<String>{
        val text="${entry.title} ${entry.by}".lowercase()
        return genreKeywords.entries.filter{(_,words)->words.any{text.contains(it)}}.map{it.key}
    }

    private fun bump(map:Map<String,Int>,key:String,delta:Int):Map<String,Int>{
        val clean=key.trim().lowercase()
        if(clean.isBlank())return map
        val next=((map[clean]?:0)+delta).coerceIn(-40,100)
        return map+(clean to next)
    }

    fun onLike(state:TasteState,entry:Entry):TasteState{
        var artists=bump(state.artists,entry.artistKey(),LIKE_SCORE)
        var genres=state.genres
        for(g in inferGenres(entry))genres=bump(genres,g,LIKE_SCORE)
        return state.copy(
            artists=artists,
            genres=genres,
            rejectedKeys=state.rejectedKeys-entry.songKey()
        )
    }

    fun onCompleted(state:TasteState,entry:Entry):TasteState{
        val artists=bump(state.artists,entry.artistKey(),COMPLETE_SCORE)
        var genres=state.genres
        for(g in inferGenres(entry))genres=bump(genres,g,COMPLETE_SCORE)
        return state.copy(artists=artists,genres=genres)
    }

    fun onSkipOrDislike(state:TasteState,entry:Entry):TasteState{
        val artists=bump(state.artists,entry.artistKey(),NEGATIVE_SCORE)
        return state.copy(
            artists=artists,
            rejectedKeys=(state.rejectedKeys+entry.songKey()).toList().takeLast(200).toSet()
        )
    }

    fun applyOnboarding(state:TasteState,selectedGenres:List<String>,selectedArtists:List<String>):TasteState{
        val cleanGenres=selectedGenres.map{it.trim()}.filter{it.isNotBlank()}.distinct()
        val cleanArtists=selectedArtists.map{it.trim()}.filter{it.isNotBlank()}.distinct().take(8)
        var artists=state.artists
        for(a in cleanArtists)artists=bump(artists,a,8)
        var genres=state.genres
        for(g in cleanGenres)genres=bump(genres,g,6)
        return state.copy(
            artists=artists,
            genres=genres,
            favoriteGenres=cleanGenres,
            favoriteArtists=cleanArtists,
            onboarded=true
        )
    }

    fun score(state:TasteState,entry:Entry):Int{
        if(entry.songKey() in state.rejectedKeys)return -1000
        val artistScore=state.artists[entry.artistKey()]?:0
        val genreScore=inferGenres(entry).sumOf{state.genres[it.lowercase()]?:0}
        return artistScore*4+genreScore*2
    }

    fun topArtists(state:TasteState,likes:List<Entry>,history:List<Entry>,limit:Int=5):List<String>{
        val display=linkedMapOf<String,String>()
        for(a in state.favoriteArtists)display.putIfAbsent(a.lowercase(),a)
        for(e in likes+history){
            val name=Matching.artistOf(e).ifBlank{e.by}.trim()
            if(name.isNotBlank() && !ContentFilter.isBlockedText(name))display.putIfAbsent(name.lowercase(),name)
        }
        val scored=state.artists.entries
            .filter{it.value>0 && !ContentFilter.isBlockedText(it.key)}
            .sortedByDescending{it.value}
            .map{display[it.key]?:it.key}
        return (state.favoriteArtists+scored+display.values).distinctBy{it.lowercase()}
            .filter{(state.artists[it.lowercase()]?:0)>=0}
            .take(limit)
    }

    fun topGenres(state:TasteState,limit:Int=3):List<String>{
        val scored=state.genres.entries
            .filter{it.value>0}
            .sortedByDescending{it.value}
            .map{k->vibeGenres.firstOrNull{it.equals(k.key,true)}?:k.key}
        return (state.favoriteGenres+scored).distinctBy{it.lowercase()}.take(limit)
    }

    fun discoveryQueries(state:TasteState,likes:List<Entry>,history:List<Entry>):List<String>{
        val artists=topArtists(state,likes,history,5)
        val genres=topGenres(state,3)
        if(artists.isEmpty() && genres.isEmpty())return coldStartQueries
        val queries=mutableListOf<String>()
        artists.take(3).forEachIndexed{i,artist->
            queries+=if(i%2==0)"$artist лучшие треки" else "$artist feat"
        }
        genres.take(2).forEach{g->
            val term=genreSearchTerms[g]?:g
            queries+="$term новинки 2026"
        }
        if(queries.size<3)queries+=coldStartQueries.take(3-queries.size)
        return queries.distinct().take(5)
    }

    fun waveQueries(state:TasteState,seed:Entry,likes:List<Entry>,history:List<Entry>):List<String>{
        val seedArtist=Matching.artistOf(seed).ifBlank{seed.by}.trim()
        val artists=topArtists(state,likes,history,5).filterNot{it.equals(seedArtist,true)}
        val genres=topGenres(state,2)
        val queries=mutableListOf<String>()
        if(seedArtist.isNotBlank() && !ContentFilter.isBlockedText(seedArtist)){
            queries+="$seedArtist лучшие треки"
            queries+="$seedArtist feat"
        }
        artists.take(2).forEach{queries+="$it лучшие треки"}
        genres.firstOrNull()?.let{g->
            val term=genreSearchTerms[g]?:g
            queries+="$term новинки 2026"
        }
        if(queries.isEmpty())queries+=coldStartQueries.take(3)
        return queries.distinct().take(4)
    }

    fun toJson(state:TasteState):String{
        val root=JSONObject()
        val a=JSONObject();state.artists.forEach{(k,v)->a.put(k,v)}
        val g=JSONObject();state.genres.forEach{(k,v)->g.put(k,v)}
        root.put("artists",a)
        root.put("genres",g)
        root.put("rejected",JSONArray(state.rejectedKeys.toList()))
        root.put("favGenres",JSONArray(state.favoriteGenres))
        root.put("favArtists",JSONArray(state.favoriteArtists))
        root.put("onboarded",state.onboarded)
        return root.toString()
    }

    fun fromJson(raw:String?):TasteState=runCatching{
        if(raw.isNullOrBlank())return TasteState()
        val root=JSONObject(raw)
        fun mapOf(name:String):Map<String,Int>{
            val obj=root.optJSONObject(name)?:return emptyMap()
            val out=mutableMapOf<String,Int>()
            val keys=obj.keys()
            while(keys.hasNext()){val k=keys.next();out[k]=obj.optInt(k)}
            return out
        }
        fun listOf(name:String):List<String>{
            val arr=root.optJSONArray(name)?:return emptyList()
            return List(arr.length()){arr.optString(it)}.filter{it.isNotBlank()}
        }
        TasteState(
            artists=mapOf("artists"),
            genres=mapOf("genres"),
            rejectedKeys=listOf("rejected").toSet(),
            favoriteGenres=listOf("favGenres"),
            favoriteArtists=listOf("favArtists"),
            onboarded=root.optBoolean("onboarded",false)
        )
    }.getOrDefault(TasteState())
}
