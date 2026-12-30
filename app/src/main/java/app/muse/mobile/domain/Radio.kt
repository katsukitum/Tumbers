package app.muse.mobile.domain

fun Entry.songKey()=Matching.query(this).lowercase().ifBlank{url}
fun Entry.artistKey()=Matching.artistOf(this).lowercase()

object Radio {
    fun select(
        seed:Entry,
        hits:List<Entry>,
        recent:List<Entry>,
        likes:List<Entry>,
        skips:Set<String>,
        blocked:Set<String>,
        taste:TasteState=TasteState()
    ):List<Entry>{
        val played=(recent+seed).map{it.songKey()}.toSet()
        val familiar=(likes+recent).map{it.artistKey()}.toSet()
        val loved=likes.map{it.artistKey()}.toSet()
        val liked=likes.map{it.songKey()}.toSet()
        val rejected=skips+taste.rejectedKeys
        val pool=hits.filter{
            it.kind==Kind.Track && it.inChannel(false) && it.artistKey().isNotBlank() &&
                ContentFilter.isAllowed(it) &&
                it.url !in blocked && it.songKey() !in played && it.songKey() !in rejected
        }.sortedBy{it.source==Source.YouTube}.distinctBy{it.songKey()}.toMutableList()
        val result=mutableListOf<Entry>()
        val counts=mutableMapOf<String,Int>()
        var last=seed.artistKey()
        while(result.size<8 && pool.isNotEmpty()){
            val explore=result.size%2==1
            val song=pool.maxBy{e->
                val a=e.artistKey()
                (if((a !in familiar)==explore)60 else 0)+(if(a in loved)15 else 0)+
                    (if(e.songKey() in liked)12 else 0)+(if(a==seed.artistKey())8 else 0)+
                    TasteEngine.score(taste,e)-
                    (counts[a]?:0)*22-(if(a==last)120 else 0)
            }
            pool.remove(song)
            result+=song
            last=song.artistKey()
            counts[last]=(counts[last]?:0)+1
        }
        return result
    }
}
