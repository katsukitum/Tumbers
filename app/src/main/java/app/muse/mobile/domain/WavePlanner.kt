package app.muse.mobile.domain

import kotlin.random.Random

/** Stable across the presentation labels used by the two catalogues. */
private val edition=Regex("""(?i)\b(?:official|audio|visuali[sz]er|video|lyric[s]?|аудио|официальное аудио|текст песни|премьера трека|премьера песни|explicit|remastered(?: \d{4})?)\b""")
private val separators=Regex("""[^\p{L}\p{N}]+""")
private val edits=Regex("""(?iu)\b(?:8d|reaction|review|concert|interview|karaoke|cover|mix compilation|snippet|тизер|кавер|нарезка|сниппет|обзор|реакция|интервью|караоке)\b""")
private val altered=Regex("""(?iu)\b(?:slowed|reverb|sped up|nightcore|bass boosted|speed up|ускоренная|замедленная|type beat)\b""")

fun Entry.recording():String {
    val name=Matching.query(this)
    if(name.isBlank())return url
    val normalized=name.replace(edition," ").lowercase().replace('ё','е').replace(separators," ").trim()
    return normalized.ifEmpty{songKey()}
}

data class WavePool(
    val suggestions:List<List<Entry>> = emptyList(),
    val search:List<Entry> = emptyList(),
    val favorites:List<Entry> = emptyList(),
    val history:List<Entry> = emptyList(),
    val queued:List<Entry> = emptyList(),
    val served:Set<String> = emptySet(),
    val blocked:Set<String> = emptySet(),
    val rejected:Set<String> = emptySet(),
    val profile:TasteState=TasteState(),
    val preset:TroiPreset=TroiPreset.MY_WAVE,
    val personal:Boolean=true
)

/** Metadata-only radio. Each input group is one independently selected seed. */
object WavePlanner {
    private data class Candidate(
        val entry:Entry, val artist:String, val fresh:Boolean, val known:Boolean,
        val value:Int, val language:Boolean
    )

    fun eligible(e:Entry,profile:TasteState,blocked:Set<String>,skips:Set<String>):Boolean =
        e.kind==Kind.Track && e.url !in blocked && e.title.isNotBlank() &&
            (if(e.source==Source.Local)e.seconds in 30..899 else e.inChannel(false)) &&
            ContentFilter.isAllowed(e) && e.artistKey() !in profile.hiddenArtists &&
            e.songKey() !in skips && e.songKey() !in profile.rejectedKeys && !edits.containsMatchIn(e.title)

    fun plan(p:WavePool,limit:Int=8,random:Random=Random.Default,now:Long=System.currentTimeMillis()):List<Entry>{
        if(limit<=0)return emptyList()
        val cfg=p.profile.waveConfig
        val preset=if(p.personal)p.preset else TroiPreset.MY_WAVE
        val anchor=p.queued.lastOrNull()
        val current=anchor?.artistKey()
        val queued=p.queued.mapTo(hashSetOf()){it.recording()}
        val played=p.history.take(35).mapTo(hashSetOf()){it.recording()}
        val liked=p.favorites.mapTo(hashSetOf()){it.recording()}
        val knownArtists=(p.favorites+p.history).mapTo(hashSetOf()){it.artistKey()}
        knownArtists+=p.profile.favoriteArtists.map{it.lowercase()}
        knownArtists+=p.profile.artists.filterValues{it>0}.keys
        val discover=p.personal && (cfg.character==WaveCharacter.DISCOVERY || preset==TroiPreset.DISCOVERY)
        val keywords=preset.keywords.ifEmpty{when(if(p.personal)cfg.mood else null){
            WaveMood.ENERGETIC, WaveMood.PUMP -> TroiPreset.ENERGETIC.keywords
            WaveMood.CALM -> TroiPreset.CALM.keywords
            WaveMood.SAD -> listOf("sad","груст","лирик","меланх","дожд","blues")
            null -> emptyList()
        }}
        val votes=p.suggestions.flatMap{group->group.map{it.artistKey()}.distinct()}.groupingBy{it}.eachCount()
        val related=p.suggestions.flatten().mapTo(hashSetOf()){it.recording()}
        val sameScene=anchor?.let{TasteEngine.inferGenres(it).toSet()}.orEmpty()
        val seen=hashSetOf<String>()
        val ranked=mutableListOf<Candidate>()
        val rows=p.suggestions.flatten()+p.search+p.favorites.shuffled(random)
        for((index,e) in rows.withIndex()){
            if(!eligible(e,p.profile,p.blocked,p.rejected))continue
            val key=e.recording()
            if(key in queued || key in seen)continue
            if(altered.containsMatchIn(e.title) && preset!=TroiPreset.NIGHT_DRIVE &&
                anchor?.title?.let(altered::containsMatchIn)!=true && key !in liked)continue
            val artist=e.artistKey()
            if(artist.isBlank() && e.source!=Source.Local)continue
            seen+=key
            val fresh=key !in p.served && key !in played &&
                now-(p.profile.playedAt[e.songKey()]?:0L)>2*TasteEngine.DAY_MS
            val known=artist in knownArtists
            val text=(e.title+" "+e.by).lowercase()
            val fit=keywords.count{text.contains(it)}.coerceAtMost(3)
            val preference=TasteEngine.score(p.profile,e,now).coerceIn(-55,95)
            var value=random.nextInt(14)+if(p.personal)preference else preference/4
            if(key in related)value+=if(p.personal)46 else 116
            if((votes[artist]?:0)>1)value+=38
            if(artist==current)value+=if(p.personal)7 else 38
            if(sameScene.isNotEmpty() && TasteEngine.inferGenres(e).any{it in sameScene})value+=24
            if(key in liked)value+=if(p.personal && !discover)22 else 1
            if(discover && !known)value+=80
            if(p.personal && cfg.character==WaveCharacter.POPULAR)value+=(30-index).coerceAtLeast(0)
            if(fit>0)value+=56+fit*19
            if(key in p.served)value-=60
            ranked+=Candidate(e,artist,fresh,known,value,TroiEngine.matchesLanguage(e,cfg.language))
        }
        // Keep a strict exclusion for the queue. If the catalogue is tiny, only relax
        // recency after exhausting fresh recordings. Never relax explicit dislikes.
        val languagePool=ranked.filter{it.language}.ifEmpty{ranked}
        val fresh=languagePool.filter{it.fresh}
        val candidates=fresh.ifEmpty{languagePool}.toMutableList()
        val result=mutableListOf<Entry>()
        val tail=p.queued.takeLast(4).map{it.artistKey()}.toMutableList()
        val counts=mutableMapOf<String,Int>()
        val variety=candidates.map{it.artist}.distinct().size
        while(result.size<limit && candidates.isNotEmpty()){
            val space=candidates.filter{it.artist.isBlank() || it.artist !in tail}
                .ifEmpty{candidates.filter{it.artist.isBlank() || it.artist!=tail.lastOrNull()}}
                .ifEmpty{if(variety<=1)candidates else emptyList()}
            if(space.isEmpty())break
            val balanced=space.filter{(counts[it.artist]?:0)<2}.ifEmpty{space}
            val explore=p.personal && (discover || result.size%5==3)
            val pick=balanced.maxBy{
                val bonus=when{
                    !p.personal -> 0
                    explore && !it.known -> 68
                    !explore && it.known -> 28
                    else -> 0
                }
                it.value + bonus - (counts[it.artist]?:0)*14
            }
            result+=pick.entry
            counts[pick.artist]=(counts[pick.artist]?:0)+1
            tail+=pick.artist
            if(tail.size>4)tail.removeAt(0)
            candidates.remove(pick)
        }
        return result
    }
}
