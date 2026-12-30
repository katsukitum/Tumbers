package app.muse.mobile.domain

import kotlin.math.abs
import java.util.Locale

/** Treat labels as ranking hints only. Playback alternatives have stricter identity rules. */
object Matching {
    private val punctuation=Regex("""[^\p{L}\p{N}]+""")
    private val split=Regex("""\s+[-–—]\s+""")
    private val channel=Regex("""(?i)\s*(?:[-–—]\s*topic|vevo|\bofficial(?:\s+music)?(?:\s+channel)?)\s*$""")
    private val labels=Regex("""\b(?:official (?:music )?(?:audio|video|visualizer|lyrics?)|audio only|lyrics? video|official|visualizer|lyrics?|hd|hq|4k)\b""")
    private val noise=listOf("live","concert","reaction","review","interview","1 hour","1 hr","slowed","sped up","cover","karaoke","remix","nightcore","концерт","интервью","реакция","кавер","1 час")
    private fun norm(s:String)=s.lowercase(Locale.ROOT).replace(punctuation," ").trim()
    private fun String.has(term:String)=" $this ".contains(" $term ")
    private fun clean(title:String)=norm(norm(title).replace(labels," "))
    private fun artist(s:String)=s.replace(channel,"").trim()
    private fun identity(e:Entry):Pair<String,String>{
        val pieces=split.split(e.title,limit=2)
        return artist(if(pieces.size==2)pieces.first() else e.by) to clean(pieces.last())
    }
    fun refined(query:String)=if(split.containsMatchIn(query))"$query Official Audio" else "$query Topic"
    fun query(e:Entry):String{
        val (artist,title)=identity(e)
        return if(title.isBlank()||artist.isBlank())"" else "$artist - $title"
    }
    fun artistOf(e:Entry)=identity(e).first
    private fun variants(s:String)=noise.filter{s.has(it)}.toSet()
    fun rank(query:String,entries:List<Entry>):List<Entry>{
        val q=norm(query)
        val wanted=clean(query).split(' ').filter{it.isNotBlank()}.distinct()
        val explicit=variants(q)
        fun score(e:Entry):Int {
            if(e.source==Source.Local)return 500
            val t=norm(e.title)
            val text=norm(e.by)+" "+t
            val match=wanted.count{text.has(it)}
            val complete=match==wanted.size
            var value=match*100/wanted.size.coerceAtLeast(1)
            if(complete){
                if(e.source==Source.SoundCloud)value+=65
                if(t.has("official audio"))value+=45
                if(norm(e.by).endsWith(" topic"))value+=50
                if(t.has("official music video")&&!q.has("video"))value-=14
                if(t.has("audio"))value+=6
            }
            if((variants(t)-explicit).isNotEmpty())value-=175
            if(e.seconds>1200 && !q.has("mix") && !q.has("1 hour"))value-=50
            return value
        }
        return entries.distinctBy{it.url}.map{it to score(it)}.sortedByDescending{it.second}.map{it.first}
    }

    fun fallback(original:Entry,hits:List<Entry>):Entry?{
        val (artist,title)=identity(original)
        if(artist.isBlank()||title.isBlank())return null
        return hits.filter{e->
            val (by,name)=identity(e)
            val diff=abs(e.seconds-original.seconds)
            e.source!=original.source && e.source!=Source.Local && e.kind==Kind.Track && name==title &&
                norm(by)==norm(artist) && variants(name)==variants(title) &&
                (original.seconds<=0 || e.seconds<=0 || diff<=maxOf(6L,original.seconds/20))
        }.minByOrNull{abs(it.seconds-original.seconds)}
    }

    fun wave(seed:Entry,played:List<Entry>,hits:List<Entry>):List<Entry>{
        val artist=norm(artistOf(seed))
        if(artist.isBlank())return emptyList()
        fun key(e:Entry)=identity(e).let{norm(it.first) to it.second}
        val recent=(played.takeLast(120)+seed)
        val urls=recent.map{it.url}.toSet()
        val known=recent.map(::key).toSet()
        return hits.filter{e->
            e.kind==Kind.Track && e.source!=Source.Local && e.url !in urls &&
                e.seconds in 0..1200 && key(e) !in known && key(e).second.isNotEmpty() &&
                (norm(artistOf(e))==artist || norm(artist(e.by))==artist) &&
                variants(norm(e.title)).isEmpty()
        }.distinctBy(::key).take(8)
    }
}
