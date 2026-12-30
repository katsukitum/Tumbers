package app.muse.mobile.domain

/**
 * Composable recommendation pipeline inspired by MetaBrainz Troi Recommendation Playground
 * (https://github.com/metabrainz/troi-recommendation-playground).
 *
 * Mirrors Troi's LBRadioPatch architecture:
 *   Prompt + TroiMode (EASY / MEDIUM / HARD)
 *     -> ArtistElement / TagElement query generators
 *     -> ContentFilter + HatedRecordingsFilter + RecentListensFilter
 *     -> WeighAndBlendElement (mode-aware familiarity vs novelty + mood tag scoring + TasteEngine)
 *     -> InterleaveElement + ArtistSpacingFilter (no duplicates, no consecutive same-artist tracks)
 */
enum class TroiMode { EASY, MEDIUM, HARD }

enum class TroiPreset(
    val label:String,
    val mode:TroiMode,
    val queries:List<String>,
    val keywords:List<String>
){
    VIBE(
        label="Твой вайб",
        mode=TroiMode.MEDIUM,
        queries=listOf("русский рэп новинки 2026","популярная музыка 2026 чарт","фонк дрифт 2026"),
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
    NIGHT(
        label="Ночное",
        mode=TroiMode.MEDIUM,
        queries=listOf("ночной фонк 2026","night drive deep house","slowed reverb атмосфера","ночной вайб музыка"),
        keywords=listOf("night","ноч","slowed","reverb","deep","dark","synth","phonk","фонк","drive","дрифт","atmosphere","атмосфер","midnight","after hours")
    ),
    DISCOVERY(
        label="Незнакомое",
        mode=TroiMode.HARD,
        queries=listOf("новая сцена инди 2026","андеграунд рэп новинки 2026","свежие релизы музыка 2026","альтернатива новинки 2026"),
        keywords=emptyList()
    );

    companion object {
        fun byOrdinal(index:Int)=entries.getOrElse(index){VIBE}
    }
}

interface TroiElement {
    fun run(inputs:List<Entry>,context:TroiContext):List<Entry>
}

data class TroiContext(
    val preset:TroiPreset=TroiPreset.VIBE,
    val seed:Entry?=null,
    val taste:TasteState=TasteState(),
    val likes:List<Entry> = emptyList(),
    val recent:List<Entry> = emptyList(),
    val blocked:Set<String> = emptySet(),
    val skips:Set<String> = emptySet(),
    val limit:Int=8
)

object TroiEngine {
    /**
     * Generates targeted queries for Troi's LBRadioArtistRecordingElement & LBRadioTagRecordingElement
     * according to the active preset (Твой вайб / Бодрое / Спокойное / Ночное / Незнакомое).
     */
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

        when(preset){
            TroiPreset.VIBE->{
                if(seedArtist.isNotBlank() && !ContentFilter.isBlockedText(seedArtist)){
                    queries+="$seedArtist лучшие треки"
                    queries+="$seedArtist feat"
                }
                queries+=TasteEngine.discoveryQueries(taste,likes,history)
            }
            TroiPreset.DISCOVERY->{
                // Troi HARD mode: prioritize fresh/unfamiliar artists & 2026 releases
                val topGenres=TasteEngine.topGenres(taste,2)
                topGenres.forEach{queries+="$it новинки 2026"}
                queries+=preset.queries
                topArtists.firstOrNull()?.let{queries+="$it похожие исполнители"}
            }
            else->{
                // Mood presets: blend mood tag queries with favorite artist vibe
                queries+=preset.queries
                if(seedArtist.isNotBlank() && !ContentFilter.isBlockedText(seedArtist)){
                    queries+="$seedArtist ${preset.label.lowercase()}"
                } else {
                    topArtists.firstOrNull()?.let{queries+="$it ${preset.label.lowercase()}"}
                }
            }
        }
        return queries.distinct().take(5)
    }

    /** Troi FilterElement: ContentFilter (RU Lock + Blacklist) + hated/skipped/recent filter. */
    private val filterElement=object:TroiElement{
        override fun run(inputs:List<Entry>,context:TroiContext):List<Entry>{
            val played=(context.recent+listOfNotNull(context.seed)).map{it.songKey()}.toSet()
            val rejected=context.skips+context.taste.rejectedKeys
            return inputs.filter{
                it.kind==Kind.Track &&
                    it.inChannel(false) &&
                    it.artistKey().isNotBlank() &&
                    ContentFilter.isAllowed(it) &&
                    it.url !in context.blocked &&
                    it.songKey() !in played &&
                    it.songKey() !in rejected
            }.distinctBy{it.songKey()}
        }
    }

    /**
     * Troi WeighAndBlendRecordingsElement + ArtistSpacing:
     * scores recordings by TroiMode (EASY/MEDIUM/HARD), mood preset keywords,
     * TasteEngine score, and interleaves artists with zero consecutive repeats.
     */
    private val weighAndBlendElement=object:TroiElement{
        override fun run(inputs:List<Entry>,context:TroiContext):List<Entry>{
            val pool=inputs.sortedBy{it.source==Source.YouTube}.toMutableList()
            val familiar=(context.likes+context.recent).map{it.artistKey()}.toSet()
            val loved=context.likes.map{it.artistKey()}.toSet()
            val likedSongs=context.likes.map{it.songKey()}.toSet()
            val seedArtist=context.seed?.artistKey().orEmpty()
            val mode=context.preset.mode
            val keywords=context.preset.keywords

            val result=mutableListOf<Entry>()
            val artistCounts=mutableMapOf<String,Int>()
            var lastArtist=seedArtist

            while(result.size<context.limit && pool.isNotEmpty()){
                val exploreSlot=when(mode){
                    TroiMode.EASY->false
                    TroiMode.MEDIUM->result.size%2==1
                    TroiMode.HARD->true
                }
                val best=pool.maxBy{e->
                    val a=e.artistKey()
                    val isNew=a !in familiar
                    val modeScore=when(mode){
                        TroiMode.HARD->if(isNew)75 else -35
                        TroiMode.EASY->if(!isNew)65 else 10
                        TroiMode.MEDIUM->if(isNew==exploreSlot)60 else 0
                    }
                    val moodBonus=if(keywords.isEmpty())0 else {
                        val text="${e.title} ${e.by}".lowercase()
                        val hits=keywords.count{text.contains(it)}
                        minOf(hits,3)*22
                    }
                    val lovedBonus=if(a in loved)15 else 0
                    val likedBonus=if(e.songKey() in likedSongs)12 else 0
                    val seedBonus=if(seedArtist.isNotBlank() && a==seedArtist)8 else 0
                    val tasteScore=TasteEngine.score(context.taste,e)
                    val repeatCountPenalty=(artistCounts[a]?:0)*22
                    val consecutivePenalty=if(lastArtist.isNotBlank() && a==lastArtist)120 else 0

                    modeScore+moodBonus+lovedBonus+likedBonus+seedBonus+tasteScore-repeatCountPenalty-consecutivePenalty
                }
                pool.remove(best)
                result+=best
                lastArtist=best.artistKey()
                artistCounts[lastArtist]=(artistCounts[lastArtist]?:0)+1
            }
            return result
        }
    }

    /** Executes the full Troi Patch pipeline: Filter -> WeighAndBlend -> Spaced Playlist. */
    fun runPatch(candidates:List<Entry>,context:TroiContext):List<Entry>{
        val filtered=filterElement.run(candidates,context)
        return weighAndBlendElement.run(filtered,context)
    }
}
