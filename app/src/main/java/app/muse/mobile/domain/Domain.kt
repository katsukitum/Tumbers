package app.muse.mobile.domain

import kotlinx.coroutines.flow.Flow

enum class Source { YouTube, SoundCloud, Local }
enum class Kind(val label: String) { Track("Треки"), Playlist("Плейлисты"), Artist("Исполнители") }
data class Entry(val url:String, val title:String, val by:String, val art:String?, val source:Source, val kind:Kind=Kind.Track,val seconds:Long=0)
data class Batch(val source:Source, val entries:List<Entry>, val error:String?=null)
data class Segment(val from:Long,val until:Long)
enum class Delivery { PROGRESSIVE_HTTP, HLS, DASH }
data class Link(val url:String,val expires:Long,val bitrate:Int,val delivery:Delivery)
fun List<Segment>.skipTo(position:Long,duration:Long): Long? =
    filter { it.from >= 0 && position >= it.from && position < it.until && it.until <= duration }
        .maxOfOrNull { it.until }

interface Catalog {
    fun search(query:String,kind:Kind): Flow<Batch>
    suspend fun soundCloud(query:String):List<Entry>
    suspend fun expand(entry:Entry):List<Entry>
    suspend fun related(entry:Entry):List<Entry> = emptyList()
    fun resolve(url:String):Link
    fun variants(url:String):List<Link> = listOf(resolve(url))
    suspend fun alternate(entry:Entry):Entry?{
        val query=Matching.query(entry)
        if(query.isBlank() || entry.source==Source.Local)return null
        if(entry.source==Source.YouTube)return Matching.fallback(entry,soundCloud(query))
        val hits=mutableListOf<Entry>()
        search(query,Kind.Track).collect { hits+=it.entries }
        return Matching.fallback(entry,hits)
    }
    fun invalidate(url:String)
    suspend fun segments(url:String):List<Segment>
}
