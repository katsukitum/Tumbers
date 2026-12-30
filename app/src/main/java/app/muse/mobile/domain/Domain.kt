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
    fun resolve(url:String):Link
    fun invalidate(url:String)
    suspend fun segments(url:String):List<Segment>
}
