package app.muse.mobile.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.*
import app.muse.mobile.domain.*

fun Entry.media(direct:Boolean=false,station:String=""):MediaItem {
    val logical=if(source==Source.Local)Uri.parse(url) else Uri.fromParts("tumbers",url,null)
    return MediaItem.Builder().setMediaId(url).setUri(logical)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(by)
            .setArtworkUri(art?.let(Uri::parse))
            .setExtras(Bundle().apply { putString("queueId",java.util.UUID.randomUUID().toString());putBoolean("direct",direct);putString("station",station);putString("source",source.name);putLong("seconds",seconds) }).build()).build()
}
internal val MediaItem.station:String get()=mediaMetadata.extras?.getString("station").orEmpty()
fun MediaItem.entry()=Entry(mediaId,mediaMetadata.title.toString(),
    mediaMetadata.artist?.toString().orEmpty(),mediaMetadata.artworkUri?.toString(),
    Source.valueOf(mediaMetadata.extras?.getString("source")?:"Local"),seconds=mediaMetadata.extras?.getLong("seconds")?:0)

