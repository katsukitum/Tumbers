package app.muse.mobile.domain

data class DailyMixCluster(
    val id:Int,
    val title:String,
    val subtitle:String,
    val tracks:List<Entry>,
    val accentHex:Long
){
    val keyArtists:String get()=tracks.map{Matching.artistOf(it).ifBlank{it.by}}
        .filter{it.isNotBlank()}.distinctBy{it.lowercase()}.take(3).joinToString(", ")
}

/**
 * Generates 4 persistent Daily Mixes (up to 35 tracks each) clustered from the user's
 * TasteState + catalog pool, obeying the DJ artist spacing rule and Zero-Trash filter.
 */
object DailyMixGenerator {
    private val energeticTags=listOf("phonk","фонк","drift","дрифт","trap","drill","edm","house","techno","dnb","club","remix","rap","рэп","rock","рок","turbo")
    private val chillTags=listOf("lofi","lo-fi","chill","ambient","calm","acoustic","piano","sleep","study","лирика","грустн","медляк","indie","инди","slowed","reverb")

    fun generate(
        pool:List<Entry>,
        taste:TasteState,
        likes:List<Entry>,
        history:List<Entry>,
        maxTracksPerMix:Int=35
    ):List<DailyMixCluster>{
        val clean=ContentFilter.filter(pool).filter{
            it.kind==Kind.Track &&
                it.artistKey() !in taste.hiddenArtists &&
                it.songKey() !in taste.rejectedKeys
        }.distinctBy{it.songKey()}

        val familiarArtists=(likes+history).map{it.artistKey()}.toSet()

        fun buildCluster(
            id:Int,
            title:String,
            subtitle:String,
            accentHex:Long,
            scorer:(Entry)->Int
        ):DailyMixCluster{
            val ranked=clean.sortedByDescending(scorer).toMutableList()
            val out=mutableListOf<Entry>()
            var lastArtist=""
            var streak=0
            while(out.size<maxTracksPerMix && ranked.isNotEmpty()){
                // DJ rule: never more than 2 consecutive tracks by the same artist
                val pick=ranked.firstOrNull{cand->
                    val a=cand.artistKey()
                    !(a.isNotBlank() && a==lastArtist && streak>=2)
                }?:ranked.first()
                ranked.remove(pick)
                val a=pick.artistKey()
                if(a.isNotBlank() && a==lastArtist) streak++ else { lastArtist=a; streak=1 }
                out+=pick
            }
            return DailyMixCluster(id,title,subtitle,out,accentHex)
        }

        val mix1=buildCluster(1,"Энергичный микс","Фонк, рэп и драйв",0xFF1ED760L){e->
            val t="${e.title} ${e.by}".lowercase()
            val hits=energeticTags.count{t.contains(it)}
            hits*30+TasteEngine.score(taste,e)
        }
        val mix2=buildCluster(2,"Меланхолия и чилл","Спокойный фокус и лирика",0xFF6B8AFFL){e->
            val t="${e.title} ${e.by}".lowercase()
            val hits=chillTags.count{t.contains(it)}
            hits*30+TasteEngine.score(taste,e)
        }
        val mix3=buildCluster(3,"Главные хиты и новинки","Твоё ядро и чарты",0xFFE86A42L){e->
            val likedBonus=if(likes.any{it.songKey()==e.songKey()}) 25 else 0
            val coreBonus=if(e.artistKey() in familiarArtists) 20 else 0
            likedBonus+coreBonus+TasteEngine.score(taste,e)
        }
        val mix4=buildCluster(4,"Андерграунд и открытия","Свежие имена и сцена",0xFF9E7BFFL){e->
            val freshBonus=if(e.artistKey() !in familiarArtists) 45 else -15
            freshBonus+TasteEngine.score(taste,e)
        }
        return listOf(mix1,mix2,mix3,mix4)
    }

    /** Song Seed Radio ("Волна по этому треку"): builds a 30-track queue anchored on a specific song. */
    fun trackRadio(
        seed:Entry,
        pool:List<Entry>,
        taste:TasteState,
        likes:List<Entry>,
        recent:List<Entry>,
        blocked:Set<String>,
        skips:Set<String>
    ):List<Entry> = TroiEngine.runPatch(
        candidates=pool,
        context=TroiContext(
            preset=TroiPreset.MY_WAVE,
            seed=seed,
            taste=taste,
            likes=likes,
            recent=recent,
            blocked=blocked,
            skips=skips,
            limit=30
        )
    )
}
