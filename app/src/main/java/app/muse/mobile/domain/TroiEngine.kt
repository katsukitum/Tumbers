package app.muse.mobile.domain

import kotlin.math.*

/**
 * Composable recommendation pipeline combining MetaBrainz Troi
 * (https://github.com/metabrainz/troi-recommendation-playground)
 * with 65/25/10 queue balancing, DJ spacing rules, and acoustic vector similarity.
 */
enum class TroiMode { EASY, MEDIUM, HARD }

enum class TroiPreset(
    val label:String,
    val mode:TroiMode,
    val queries:List<String>,
    val keywords:List<String>
){
    MY_WAVE(
        label="Моя волна",
        mode=TroiMode.MEDIUM,
        queries=listOf("русский рэп хиты 2026","популярная музыка чарт 2026","фонк дрифт 2026"),
        keywords=emptyList()
    ),
    ENERGETIC(
        label="Бодрое",
        mode=TroiMode.MEDIUM,
        queries=listOf("фонк дрифт 2026","энергичная музыка тренировка 2026","хиты электроника 2026","бодрый рэп 2026"),
        keywords=listOf("phonk","фонк","drift","дрифт","edm","house","techno","dnb","club","remix","hyperpop","trap","drill","turbo","energy","gym","rock","рок","punk","rap","рэп")
    ),
    CALM(
        label="Спокойное",
        mode=TroiMode.MEDIUM,
        queries=listOf("lofi chill beats","спокойная музыка лирика 2026","акустика инди чилл","ambient relax music"),
        keywords=listOf("lofi","lo-fi","chill","ambient","calm","acoustic","piano","sleep","study","relax","лирика","спокойн","медляк","грустн","indie","инди","soft")
    ),
    NIGHT_DRIVE(
        label="Ночной драйв",
        mode=TroiMode.MEDIUM,
        queries=listOf("ночной фонк 2026","night drive deep house","slowed reverb атмосфера","ночной драйв музыка"),
        keywords=listOf("night","ноч","slowed","reverb","deep","dark","synth","phonk","фонк","drive","дрифт","atmosphere","атмосфер","midnight","after hours")
    ),
    DISCOVERY(
        label="Незнакомое",
        mode=TroiMode.HARD,
        queries=listOf("новая сцена инди 2026","андеграунд рэп новинки 2026","свежие релизы музыка 2026","альтернатива новинки 2026"),
        keywords=emptyList()
    );

    companion object {
        fun byOrdinal(index:Int)=entries.getOrElse(index){MY_WAVE}
    }
}

interface TroiElement {
    fun run(inputs:List<Entry>,context:TroiContext):List<Entry>
}

data class TroiContext(
    val preset:TroiPreset=TroiPreset.MY_WAVE,
    val seed:Entry?=null,
    val taste:TasteState=TasteState(),
    val likes:List<Entry> = emptyList(),
    val recent:List<Entry> = emptyList(),
    val blocked:Set<String> = emptySet(),
    val skips:Set<String> = emptySet(),
    val limit:Int=8,
    val nowMs:Long=System.currentTimeMillis()
)

enum class Bucket { CORE, SCENE, DISCOVERY }

object TroiEngine {
    private val cyrillic=Regex("[а-яА-ЯёЁ]")
    private val instrumental=Regex("""(?i)\b(instrumental|type beat|beat|lofi|ambient|phonk|ost|soundtrack|piano|guitar|минус|инструментал)\b""")
    private val sadKeywords=listOf("грустн","sad","лирика","боль","одиноч","дождь","слёз","слез","ночь","slowed","reverb","медляк","депресс")
    private val pumpKeywords=listOf("phonk","фонк","drift","дрифт","trap","drill","bass","club","remix","кач","turbo","gym","hardstyle","edm","rap","рэп")

    /** Compact acoustic vector [energy, brightness, bass, warmth] in [-1, 1] for 25% acoustic-twin matching. */
    fun acousticVector(entry:Entry):FloatArray{
        val t="${entry.title} ${entry.by}".lowercase()
        var energy=0f;var bright=0f;var bass=0f;var warmth=0f
        if(pumpKeywords.any{t.contains(it)}){energy+=0.8f;bass+=0.85f;bright+=0.35f;warmth-=0.2f}
        if(TroiPreset.CALM.keywords.any{t.contains(it)}){energy-=0.75f;bright-=0.45f;warmth+=0.8f}
        if(sadKeywords.any{t.contains(it)}){energy-=0.45f;warmth+=0.45f;bright-=0.35f}
        if(TroiPreset.NIGHT_DRIVE.keywords.any{t.contains(it)}){bass+=0.5f;bright-=0.25f;energy+=0.15f}
        return floatArrayOf(energy.coerceIn(-1f,1f),bright.coerceIn(-1f,1f),bass.coerceIn(-1f,1f),warmth.coerceIn(-1f,1f))
    }

    fun acousticDistance(a:FloatArray,b:FloatArray):Float{
        var s=0f
        for(i in 0 until minOf(a.size,b.size)){val d=a[i]-b[i];s+=d*d}
        return sqrt(s)
    }

    fun matchesLanguage(entry:Entry,lang:WaveLanguage):Boolean{
        val text="${entry.title} ${entry.by}"
        return when(lang){
            WaveLanguage.ANY->true
            WaveLanguage.RUSSIAN->cyrillic.containsMatchIn(text)
            WaveLanguage.FOREIGN->!cyrillic.containsMatchIn(text)
            WaveLanguage.INSTRUMENTAL->instrumental.containsMatchIn(text)
        }
    }

    fun patchQueries(
        preset:TroiPreset,
        taste:TasteState,
        likes:List<Entry>,
        history:List<Entry>,
        seed:Entry?=null
    ):List<String>{
        val queries=mutableListOf<String>()
        val seedArtist=seed?.let{Matching.artistOf(it).ifBlank{it.by}.trim()}.orEmpty()
        val topArtists=TasteEngine.topArtists(taste,likes,history,5)
        val peers=TasteEngine.scenePeers(taste,likes,history)
        val cfg=taste.waveConfig

        val langSuffix=when(cfg.language){
            WaveLanguage.RUSSIAN->" русский"
            WaveLanguage.FOREIGN->" english"
            WaveLanguage.INSTRUMENTAL->" instrumental"
            WaveLanguage.ANY->""
        }

        when{
            preset==TroiPreset.DISCOVERY || cfg.character==WaveCharacter.DISCOVERY->{
                TasteEngine.topGenres(taste,2).forEach{queries+="$it новинки 2026$langSuffix".trim()}
                queries+=TroiPreset.DISCOVERY.queries
                topArtists.firstOrNull()?.let{queries+="похожие на $it"}
            }
            preset==TroiPreset.MY_WAVE->{
                if(seedArtist.isNotBlank() && !ContentFilter.isBlockedText(seedArtist)){
                    queries+="$seedArtist feat"
                    queries+="похожие на $seedArtist"
                    queries+="$seedArtist type beat"
                }
                queries+=TasteEngine.discoveryQueries(taste,likes,history)
                peers.firstOrNull()?.let{queries+="$it лучшие треки"}
                if(cfg.mood!=null)queries+="${cfg.mood.label.lowercase()} музыка 2026$langSuffix".trim()
            }
            else->{
                queries+=preset.queries.map{if(langSuffix.isBlank()) it else "$it$langSuffix"}
                val anchor=seedArtist.ifBlank{topArtists.firstOrNull().orEmpty()}
                if(anchor.isNotBlank() && !ContentFilter.isBlockedText(anchor)){
                    queries+="$anchor ${preset.label.lowercase()}"
                }
            }
        }
        return queries.distinct().take(6)
    }

    private fun moodKeywords(preset:TroiPreset,mood:WaveMood?):List<String>{
        val fromMood=when(mood){
            WaveMood.ENERGETIC->TroiPreset.ENERGETIC.keywords
            WaveMood.CALM->TroiPreset.CALM.keywords
            WaveMood.SAD->sadKeywords
            WaveMood.PUMP->pumpKeywords
            null->emptyList()
        }
        return (preset.keywords+fromMood).distinct()
    }

    /** Classify candidate into 65% CORE, 25% SCENE, or 10% DISCOVERY bucket. */
    fun classifyBucket(
        entry:Entry,
        coreArtists:Set<String>,
        sceneArtists:Set<String>,
        seedVec:FloatArray?
    ):Bucket{
        val a=entry.artistKey()
        if(a in coreArtists)return Bucket.CORE
        if(a in sceneArtists)return Bucket.SCENE
        if(seedVec!=null && acousticDistance(seedVec,acousticVector(entry))<0.85f)return Bucket.SCENE
        return Bucket.DISCOVERY
    }

    private val filterElement=object:TroiElement{
        override fun run(inputs:List<Entry>,context:TroiContext):List<Entry>{
            val playedRecent=(context.recent+listOfNotNull(context.seed)).map{it.songKey()}.toSet()
            val played48h=context.taste.playedAt.filterValues{context.nowMs-it<=2*TasteEngine.DAY_MS}.keys
            val rejected=context.skips+context.taste.rejectedKeys
            val hidden=context.taste.hiddenArtists
            val lang=context.taste.waveConfig.language
            val base=inputs.filter{
                it.kind==Kind.Track &&
                    it.inChannel(false) &&
                    it.artistKey().isNotBlank() &&
                    ContentFilter.isAllowed(it) &&
                    it.url !in context.blocked &&
                    it.artistKey() !in hidden &&
                    it.songKey() !in playedRecent &&
                    it.songKey() !in played48h &&
                    it.songKey() !in rejected
            }.distinctBy{it.songKey()}
            val langMatched=if(lang==WaveLanguage.ANY) base else base.filter{matchesLanguage(it,lang)}
            return langMatched.ifEmpty{base}
        }
    }

    /**
     * 65 / 25 / 10 Wave Builder + DJ Spacing Rule (same artist gap >= 4 when possible,
     * never consecutive) + Mode/Mood/Taste scoring.
     */
    private val weighAndBlendElement=object:TroiElement{
        override fun run(inputs:List<Entry>,context:TroiContext):List<Entry>{
            val pool=inputs.sortedBy{it.source==Source.YouTube}.toMutableList()
            val familiar=(context.likes+context.recent).map{it.artistKey()}.toSet()
            val coreArtists=(TasteEngine.topArtists(context.taste,context.likes,context.recent,8,context.nowMs)
                .map{it.lowercase()}+context.likes.map{it.artistKey()}).toSet()
            val sceneArtists=TasteEngine.scenePeers(context.taste,context.likes,context.recent).map{it.lowercase()}.toSet()
            val likedSongs=context.likes.map{it.songKey()}.toSet()
            val seedArtist=context.seed?.artistKey().orEmpty()
            val seedVec=context.seed?.let(::acousticVector)
            val cfg=context.taste.waveConfig
            val mode=if(cfg.character==WaveCharacter.DISCOVERY) TroiMode.HARD else context.preset.mode
            val keywords=moodKeywords(context.preset,cfg.mood)

            // Build 65/25/10 slot schedule for the requested queue size
            val total=context.limit.coerceAtLeast(1)
            val slots=List(total){idx->
                when{
                    mode==TroiMode.HARD->Bucket.DISCOVERY
                    idx%10==9->Bucket.DISCOVERY            // 10% discovery
                    idx%4==2->Bucket.SCENE                 // 25% scene & acoustic twins
                    else->Bucket.CORE                      // 65% core taste
                }
            }

            val result=mutableListOf<Entry>()
            val artistCounts=mutableMapOf<String,Int>()
            val lastArtistIndex=mutableMapOf<String,Int>()
            if(seedArtist.isNotBlank())lastArtistIndex[seedArtist]=-1

            for(slotIdx in 0 until total){
                if(pool.isEmpty())break
                val targetBucket=slots[slotIdx]
                val exploreSlot=mode==TroiMode.HARD || (mode==TroiMode.MEDIUM && slotIdx%2==1)
                val best=pool.maxBy{e->
                    val a=e.artistKey()
                    val isNew=a !in familiar
                    val bucket=classifyBucket(e,coreArtists,sceneArtists,seedVec)
                    val bucketBonus=if(bucket==targetBucket) 28 else 0
                    val modeScore=when(mode){
                        TroiMode.HARD->if(isNew)75 else -35
                        TroiMode.EASY->if(!isNew)65 else 10
                        TroiMode.MEDIUM->if(isNew==exploreSlot)60 else 0
                    }
                    val moodBonus=if(keywords.isEmpty())0 else {
                        val text="${e.title} ${e.by}".lowercase()
                        minOf(keywords.count{text.contains(it)},3)*22
                    }
                    val likedBonus=if(e.songKey() in likedSongs)12 else 0
                    val seedBonus=if(seedArtist.isNotBlank() && a==seedArtist)8 else 0
                    val tasteScore=TasteEngine.score(context.taste,e,context.nowMs)
                    val acousticBonus=if(seedVec!=null)(14f-acousticDistance(seedVec,acousticVector(e))*8f).toInt() else 0
                    val repeatCountPenalty=(artistCounts[a]?:0)*22
                    // DJ Rule: never consecutive (-120), strongly avoid within 4 tracks (-55)
                    val prevIdx=lastArtistIndex[a]
                    val spacingPenalty=when{
                        prevIdx!=null && slotIdx-prevIdx<=1->120
                        prevIdx!=null && slotIdx-prevIdx<4->55
                        else->0
                    }
                    bucketBonus+modeScore+moodBonus+likedBonus+seedBonus+tasteScore+acousticBonus-repeatCountPenalty-spacingPenalty
                }
                pool.remove(best)
                result+=best
                val a=best.artistKey()
                lastArtistIndex[a]=slotIdx
                artistCounts[a]=(artistCounts[a]?:0)+1
            }
            return result
        }
    }

    fun runPatch(candidates:List<Entry>,context:TroiContext):List<Entry>{
        val filtered=filterElement.run(candidates,context)
        return weighAndBlendElement.run(filtered,context)
    }
}
