package app.muse.mobile.domain

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow

enum class WaveCharacter(val label:String) { FAVORITE("Любимое"), DISCOVERY("Незнакомое"), POPULAR("Популярное") }
enum class WaveMood(val label:String) { ENERGETIC("Бодрое"), CALM("Спокойное"), SAD("Грустное"), PUMP("Для кача") }
enum class WaveLanguage(val label:String) { ANY("Любой"), RUSSIAN("Русский"), FOREIGN("Иностранный"), INSTRUMENTAL("Без слов") }

data class WaveConfig(
    val character:WaveCharacter = WaveCharacter.FAVORITE,
    val mood:WaveMood? = null,
    val language:WaveLanguage = WaveLanguage.ANY
)

data class TasteState(
    val artists:Map<String,Int> = emptyMap(),
    val artistUpdatedAt:Map<String,Long> = emptyMap(),
    val hotInterests:Map<String,Long> = emptyMap(),
    val featGraph:Map<String,List<String>> = emptyMap(),
    val genres:Map<String,Int> = emptyMap(),
    val rejectedKeys:Set<String> = emptySet(),
    val hiddenArtists:Set<String> = emptySet(),
    val consecutiveSkipsArtist:String = "",
    val consecutiveSkipsCount:Int = 0,
    val energeticLikeStreak:Int = 0,
    val playedAt:Map<String,Long> = emptyMap(),
    val favoriteGenres:List<String> = emptyList(),
    val favoriteArtists:List<String> = emptyList(),
    val waveConfig:WaveConfig = WaveConfig(),
    val onboarded:Boolean = false
)

object TasteEngine {
    const val SEARCH_SCORE = 6
    const val LISTEN_35S_SCORE = 3
    const val COMPLETE_80_SCORE = 5
    const val LIKE_SCORE = 7
    const val REPEAT_REWIND_SCORE = 8
    const val SKIP_ARTIST_PENALTY = -5
    const val SKIP_TRACK_PENALTY = -15
    const val DAY_MS = 86_400_000L

    val waveGenres = listOf(
        "Русский рэп",
        "Поп-хиты",
        "Фонк / Электроника",
        "Рок / Альтернатива",
        "Кальянный / Лирика",
        "Зарубежный хип-хоп"
    )

    val waveArtists = listOf(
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
        "Big Baby Tape"
    )

    val coldStartQueries = listOf(
        "русский рэп хиты 2026",
        "популярная музыка чарт 2026",
        "фонк дрифт 2026",
        "зарубежные хиты 2026",
        "инди поп 2026"
    )

    private val genreKeywords = mapOf(
        "Русский рэп" to listOf("рэп","rap","реп","miyagi","скриптонит","macan","kizaru","баста","friendly thug","og buda","oxxxymiron","pharaoh","big baby tape","madk1d","медкид","toxi","кишлак"),
        "Поп-хиты" to listOf("поп","pop","хит","чарт","zivert","instasamka","анна асти","anna asti","jony","моя мишель","billie eilish","the weeknd"),
        "Фонк / Электроника" to listOf("phonk","фонк","drift","дрифт","electro","edm","house","techno","dnb","lofi","chill","synth","hyperpop","club","remix"),
        "Рок / Альтернатива" to listOf("рок","rock","punk","панк","metal","indie","инди","альтернатива","кино","цой","три дня дождя","король и шут","земфира"),
        "Кальянный / Лирика" to listOf("кальян","лирика","грустн","медляк","душевн","hammali","navai","rauf","faik","jah khalib","мот"),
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

    private val energeticKeywords = listOf("phonk","фонк","drift","дрифт","trap","drill","club","remix","edm","house","techno","dnb","rock","рок","punk","turbo","кач","rap","рэп")
    private val featRegex = Regex("""(?i)(?:\bfeat\.?|\bft\.?|\bfeaturing|\bx\b|&|,)\s*([^(\[\]\)\-,&]+)""")

    fun isEnergetic(entry:Entry):Boolean{
        val t="${entry.title} ${entry.by}".lowercase()
        return energeticKeywords.any{t.contains(it)}
    }

    /** Parses collaborated artists from track title & artist field (feat., ft., x, &, ,). */
    fun extractFeatArtists(entry:Entry):List<String>{
        val primary=entry.artistKey()
        val found=mutableListOf<String>()
        for(source in listOf(entry.title,entry.by)){
            featRegex.findAll(source).forEach{m->
                val raw=m.groupValues.getOrNull(1).orEmpty()
                    .replace(Regex("""(?i)\b(official|audio|video|prod\.?.*|remix|slowed|reverb)\b"""),"")
                    .trim()
                if(raw.length in 2..40 && !raw.equals(primary,true) && !ContentFilter.isBlockedText(raw)){
                    found+=raw
                }
            }
        }
        return found.distinctBy{it.lowercase()}.take(5)
    }

    fun inferGenres(entry:Entry):List<String>{
        val text="${entry.title} ${entry.by}".lowercase()
        return genreKeywords.entries.filter{(_,words)->words.any{text.contains(it)}}.map{it.key}
    }

    private fun bump(map:Map<String,Int>,key:String,delta:Int):Map<String,Int>{
        val clean=key.trim().lowercase()
        if(clean.isBlank())return map
        val next=((map[clean]?:0)+delta).coerceIn(-60,150)
        return map+(clean to next)
    }

    private fun recordFeatEdges(state:TasteState,entry:Entry):Map<String,List<String>>{
        val primary=entry.artistKey()
        if(primary.isBlank())return state.featGraph
        val feats=extractFeatArtists(entry)
        if(feats.isEmpty())return state.featGraph
        val merged=((state.featGraph[primary].orEmpty())+feats).distinctBy{it.lowercase()}.take(12)
        return state.featGraph+(primary to merged)
    }

    /** Positive signal: search query (+6, 24h hot interest). */
    fun onSearch(state:TasteState,query:String,nowMs:Long=System.currentTimeMillis()):TasteState{
        val clean=query.trim().lowercase()
        if(clean.length<2 || ContentFilter.isBlockedText(clean))return state
        return state.copy(
            artists=bump(state.artists,clean,SEARCH_SCORE),
            artistUpdatedAt=state.artistUpdatedAt+(clean to nowMs),
            hotInterests=state.hotInterests.filterValues{nowMs-it<=DAY_MS}+(clean to nowMs)
        )
    }

    /** Positive signal: listened >35s (+3). */
    fun onListened35s(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):TasteState{
        val a=entry.artistKey()
        return state.copy(
            artists=bump(state.artists,a,LISTEN_35S_SCORE),
            artistUpdatedAt=if(a.isNotBlank()) state.artistUpdatedAt+(a to nowMs) else state.artistUpdatedAt,
            featGraph=recordFeatEdges(state,entry),
            playedAt=(state.playedAt+(entry.songKey() to nowMs)).filterValues{nowMs-it<=2*DAY_MS}
        )
    }

    /** Positive signal: completed >80% (+5 to artist & genre cluster). */
    fun onCompleted(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):TasteState{
        val a=entry.artistKey()
        var genres=state.genres
        for(g in inferGenres(entry))genres=bump(genres,g,COMPLETE_80_SCORE)
        return state.copy(
            artists=bump(state.artists,a,COMPLETE_80_SCORE),
            artistUpdatedAt=if(a.isNotBlank()) state.artistUpdatedAt+(a to nowMs) else state.artistUpdatedAt,
            featGraph=recordFeatEdges(state,entry),
            genres=genres,
            playedAt=(state.playedAt+(entry.songKey() to nowMs)).filterValues{nowMs-it<=2*DAY_MS}
        )
    }

    /** Positive signal: like (+7 to artist & genres, updates energetic streak). */
    fun onLike(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):TasteState{
        val a=entry.artistKey()
        var genres=state.genres
        for(g in inferGenres(entry))genres=bump(genres,g,LIKE_SCORE)
        val streak=if(isEnergetic(entry)) state.energeticLikeStreak+1 else 0
        return state.copy(
            artists=bump(state.artists,a,LIKE_SCORE),
            artistUpdatedAt=if(a.isNotBlank()) state.artistUpdatedAt+(a to nowMs) else state.artistUpdatedAt,
            featGraph=recordFeatEdges(state,entry),
            genres=genres,
            rejectedKeys=state.rejectedKeys-entry.songKey(),
            energeticLikeStreak=streak
        )
    }

    /** Positive signal: track repeat or rewind to chorus (+8). */
    fun onRepeatOrRewind(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):TasteState{
        val a=entry.artistKey()
        return state.copy(
            artists=bump(state.artists,a,REPEAT_REWIND_SCORE),
            artistUpdatedAt=if(a.isNotBlank()) state.artistUpdatedAt+(a to nowMs) else state.artistUpdatedAt,
            featGraph=recordFeatEdges(state,entry)
        )
    }

    /**
     * Negative signal: skip within first 12s or dislike.
     * -15 to track (eternal ban), -5 to artist.
     * 2 consecutive skips of the same artist -> auto-hide artist permanently.
     */
    // A quick skip should influence this session without permanently hiding the artist.
    fun onQuickSkip(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):TasteState{
        val artist=entry.artistKey()
        if(artist.isBlank())return state
        return state.copy(artists=bump(state.artists,artist,-2),artistUpdatedAt=state.artistUpdatedAt+(artist to nowMs))
    }

    fun onSkipOrDislike(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):TasteState{
        val a=entry.artistKey()
        val sameArtist=a.isNotBlank() && a==state.consecutiveSkipsArtist
        val count=if(sameArtist) state.consecutiveSkipsCount+1 else if(a.isNotBlank()) 1 else 0
        val hidden=if(count>=2 && a.isNotBlank()) state.hiddenArtists+a else state.hiddenArtists
        return state.copy(
            artists=bump(state.artists,a,SKIP_ARTIST_PENALTY),
            artistUpdatedAt=if(a.isNotBlank()) state.artistUpdatedAt+(a to nowMs) else state.artistUpdatedAt,
            rejectedKeys=(state.rejectedKeys+entry.songKey()).toList().takeLast(300).toSet(),
            hiddenArtists=hidden,
            consecutiveSkipsArtist=a,
            consecutiveSkipsCount=count
        )
    }

    /** Explicit menu action: hide artist forever. */
    fun hideArtist(state:TasteState,artistName:String):TasteState{
        val key=artistName.trim().lowercase()
        if(key.isBlank())return state
        return state.copy(
            hiddenArtists=state.hiddenArtists+key,
            artists=state.artists-key,
            favoriteArtists=state.favoriteArtists.filterNot{it.equals(artistName,true)}
        )
    }

    /** Time Decay: interests older than 7 days decay by x0.85 every 24 hours. */
    fun decayedScore(raw:Int,updatedAt:Long,nowMs:Long=System.currentTimeMillis()):Int{
        if(raw<=0 || updatedAt<=0L)return raw
        val ageDays=((nowMs-updatedAt).coerceAtLeast(0L))/DAY_MS
        if(ageDays<=7L)return raw
        val extra=(ageDays-7L).toInt().coerceAtMost(30)
        return (raw*0.85.pow(extra)).toInt()
    }

    fun applyOnboarding(
        state:TasteState,
        selectedGenres:List<String>,
        selectedArtists:List<String>,
        config:WaveConfig=state.waveConfig,
        nowMs:Long=System.currentTimeMillis()
    ):TasteState{
        val cleanGenres=selectedGenres.map{it.trim()}.filter{it.isNotBlank()}.distinct()
        val cleanArtists=selectedArtists.map{it.trim()}.filter{it.isNotBlank()}.distinct().take(8)
        var artists=state.artists
        var updated=state.artistUpdatedAt
        for(a in cleanArtists){
            artists=bump(artists,a,8)
            updated=updated+(a.lowercase() to nowMs)
        }
        var genres=state.genres
        for(g in cleanGenres)genres=bump(genres,g,6)
        return state.copy(
            artists=artists,
            artistUpdatedAt=updated,
            genres=genres,
            favoriteGenres=cleanGenres,
            favoriteArtists=cleanArtists,
            waveConfig=config,
            onboarded=true
        )
    }

    fun score(state:TasteState,entry:Entry,nowMs:Long=System.currentTimeMillis()):Int{
        val a=entry.artistKey()
        if(entry.songKey() in state.rejectedKeys || a in state.hiddenArtists)return -1000
        val rawArtist=state.artists[a]?:0
        val decayedArtist=decayedScore(rawArtist,state.artistUpdatedAt[a]?:0L,nowMs)
        val hotBonus=if(state.hotInterests[a]?.let{nowMs-it<=DAY_MS}==true) 18 else 0
        val genreScore=inferGenres(entry).sumOf{state.genres[it.lowercase()]?:0}
        val energyHold=if(state.energeticLikeStreak>=2 && isEnergetic(entry)) 16 else 0
        return decayedArtist*4+genreScore*2+hotBonus+energyHold
    }

    fun topArtists(state:TasteState,likes:List<Entry>,history:List<Entry>,limit:Int=5,nowMs:Long=System.currentTimeMillis()):List<String>{
        val display=linkedMapOf<String,String>()
        for(a in state.favoriteArtists)if(a.lowercase() !in state.hiddenArtists)display.putIfAbsent(a.lowercase(),a)
        for(e in likes+history){
            val name=Matching.artistOf(e).ifBlank{e.by}.trim()
            if(name.isNotBlank() && name.lowercase() !in state.hiddenArtists && !ContentFilter.isBlockedText(name))
                display.putIfAbsent(name.lowercase(),name)
        }
        val hot=state.hotInterests.filterValues{nowMs-it<=DAY_MS}.keys.filter{it !in state.hiddenArtists}
        val scored=state.artists.entries
            .filter{it.key !in state.hiddenArtists && !ContentFilter.isBlockedText(it.key)}
            .map{it.key to decayedScore(it.value,state.artistUpdatedAt[it.key]?:0L,nowMs)}
            .filter{it.second>0}
            .sortedByDescending{it.second}
            .map{display[it.first]?:it.first}
        return (hot.map{display[it]?:it}+state.favoriteArtists+scored+display.values)
            .distinctBy{it.lowercase()}
            .filter{it.lowercase() !in state.hiddenArtists && (state.artists[it.lowercase()]?:0)>=0}
            .take(limit)
    }

    fun scenePeers(state:TasteState,likes:List<Entry>,history:List<Entry>):List<String>{
        val core=topArtists(state,likes,history,5).map{it.lowercase()}.toSet()
        val peers=mutableListOf<String>()
        for(a in core)peers+=state.featGraph[a].orEmpty()
        for(e in (likes+history).take(15))peers+=extractFeatArtists(e)
        return peers.distinctBy{it.lowercase()}
            .filter{it.lowercase() !in core && it.lowercase() !in state.hiddenArtists && !ContentFilter.isBlockedText(it)}
            .take(6)
    }

    fun topGenres(state:TasteState,limit:Int=3):List<String>{
        val scored=state.genres.entries
            .filter{it.value>0}
            .sortedByDescending{it.value}
            .map{k->waveGenres.firstOrNull{it.equals(k.key,true)}?:k.key}
        return (state.favoriteGenres+scored).distinctBy{it.lowercase()}.take(limit)
    }

    fun discoveryQueries(state:TasteState,likes:List<Entry>,history:List<Entry>):List<String>{
        val artists=topArtists(state,likes,history,5)
        val peers=scenePeers(state,likes,history)
        val genres=topGenres(state,3)
        if(artists.isEmpty() && genres.isEmpty())return coldStartQueries
        val queries=mutableListOf<String>()
        artists.take(2).forEach{artist->
            queries+="$artist feat"
            queries+="похожие на $artist"
        }
        peers.firstOrNull()?.let{queries+="$it лучшие треки"}
        genres.take(2).forEach{g->
            val term=genreSearchTerms[g]?:g
            queries+="$term новинки 2026"
        }
        if(queries.size<3)queries+=coldStartQueries.take(3-queries.size)
        return queries.distinct().take(6)
    }

    fun toJson(state:TasteState):String{
        val root=JSONObject()
        val a=JSONObject();state.artists.forEach{(k,v)->a.put(k,v)}
        val u=JSONObject();state.artistUpdatedAt.forEach{(k,v)->u.put(k,v)}
        val h=JSONObject();state.hotInterests.forEach{(k,v)->h.put(k,v)}
        val fg=JSONObject();state.featGraph.forEach{(k,v)->fg.put(k,JSONArray(v))}
        val g=JSONObject();state.genres.forEach{(k,v)->g.put(k,v)}
        val p=JSONObject();state.playedAt.forEach{(k,v)->p.put(k,v)}
        root.put("artists",a)
        root.put("updated",u)
        root.put("hot",h)
        root.put("feats",fg)
        root.put("genres",g)
        root.put("rejected",JSONArray(state.rejectedKeys.toList()))
        root.put("hidden",JSONArray(state.hiddenArtists.toList()))
        root.put("skipArtist",state.consecutiveSkipsArtist)
        root.put("skipCount",state.consecutiveSkipsCount)
        root.put("energyStreak",state.energeticLikeStreak)
        root.put("playedAt",p)
        root.put("favGenres",JSONArray(state.favoriteGenres))
        root.put("favArtists",JSONArray(state.favoriteArtists))
        root.put("waveChar",state.waveConfig.character.ordinal)
        root.put("waveMood",state.waveConfig.mood?.ordinal?:-1)
        root.put("waveLang",state.waveConfig.language.ordinal)
        root.put("onboarded",state.onboarded)
        return root.toString()
    }

    fun fromJson(raw:String?):TasteState=runCatching{
        if(raw.isNullOrBlank())return TasteState()
        val root=JSONObject(raw)
        fun intMap(name:String):Map<String,Int>{
            val obj=root.optJSONObject(name)?:return emptyMap()
            val out=mutableMapOf<String,Int>()
            val keys=obj.keys()
            while(keys.hasNext()){val k=keys.next();out[k]=obj.optInt(k)}
            return out
        }
        fun longMap(name:String):Map<String,Long>{
            val obj=root.optJSONObject(name)?:return emptyMap()
            val out=mutableMapOf<String,Long>()
            val keys=obj.keys()
            while(keys.hasNext()){val k=keys.next();out[k]=obj.optLong(k)}
            return out
        }
        fun strList(name:String):List<String>{
            val arr=root.optJSONArray(name)?:return emptyList()
            return List(arr.length()){arr.optString(it)}.filter{it.isNotBlank()}
        }
        fun featsMap():Map<String,List<String>>{
            val obj=root.optJSONObject("feats")?:return emptyMap()
            val out=mutableMapOf<String,List<String>>()
            val keys=obj.keys()
            while(keys.hasNext()){
                val k=keys.next()
                val arr=obj.optJSONArray(k)?:continue
                out[k]=List(arr.length()){arr.optString(it)}.filter{it.isNotBlank()}
            }
            return out
        }
        val ch=WaveCharacter.entries.getOrElse(root.optInt("waveChar",0)){WaveCharacter.FAVORITE}
        val mIdx=root.optInt("waveMood",-1)
        val mood=if(mIdx in WaveMood.entries.indices) WaveMood.entries[mIdx] else null
        val lang=WaveLanguage.entries.getOrElse(root.optInt("waveLang",0)){WaveLanguage.ANY}
        TasteState(
            artists=intMap("artists"),
            artistUpdatedAt=longMap("updated"),
            hotInterests=longMap("hot"),
            featGraph=featsMap(),
            genres=intMap("genres"),
            rejectedKeys=strList("rejected").toSet(),
            hiddenArtists=strList("hidden").toSet(),
            consecutiveSkipsArtist=root.optString("skipArtist",""),
            consecutiveSkipsCount=root.optInt("skipCount",0),
            energeticLikeStreak=root.optInt("energyStreak",0),
            playedAt=longMap("playedAt"),
            favoriteGenres=strList("favGenres"),
            favoriteArtists=strList("favArtists"),
            waveConfig=WaveConfig(ch,mood,lang),
            onboarded=root.optBoolean("onboarded",false)
        )
    }.getOrDefault(TasteState())
}
