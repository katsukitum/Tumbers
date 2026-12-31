@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.muse.mobile.playback

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.media3.common.*
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.test.core.app.ApplicationProvider
import app.muse.mobile.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.emptyFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class StreamTest {
    private val item=Entry("https://example.invalid/s","Test","Studio",null,Source.SoundCloud,seconds=120)
    private val other=item.copy(url="https://example.invalid/y",source=Source.YouTube)
    private val hls=Link("https://cdn.invalid/a",Long.MAX_VALUE,160,Delivery.HLS)
    private val alt=hls.copy(url="https://cdn.invalid/b",delivery=Delivery.PROGRESSIVE_HTTP,bitrate=128)
    private class TestCatalog(val tracks:Map<String,List<Link>>,val backup:Entry?=null):Catalog{
        var invalidations=0
        override fun resolve(url:String)=variants(url).first()
        override fun variants(url:String)=tracks.getValue(url)
        override suspend fun alternate(entry:Entry)=backup
        override fun invalidate(url:String){invalidations++}
        override suspend fun segments(url:String)=emptyList<Segment>()
        override suspend fun soundCloud(query:String)=emptyList<Entry>()
        override suspend fun expand(entry:Entry)=emptyList<Entry>()
        override fun search(query:String,kind:Kind)=emptyFlow<Batch>()
    }
    @Test fun expiredThenOtherDeliveryThenOtherCatalog()=runBlocking{
        val catalog=TestCatalog(mapOf(item.url to listOf(hls,alt),other.url to listOf(alt.copy(url="c"))),other)
        val r=StreamRouter(catalog,this){false}
        val m=item.media()
        assertEquals(hls,r.open(m))
        assertTrue(r.advance(m,500,true))
        assertEquals(alt,r.open(m))
        assertTrue(r.advance(m,410,false))
        assertEquals(1,catalog.invalidations)
        assertEquals(hls,r.open(m))
        assertTrue(r.advance(m,403,false))
        assertEquals("c",r.open(m).url)
        assertFalse(r.advance(m,403,false))
        assertEquals(item.url,m.mediaId)
        assertEquals(other,r.source(m))
    }
    @Test fun duplicatesAndIndependentOccurrences()=runBlocking{
        val r=StreamRouter(TestCatalog(mapOf(item.url to listOf(hls,hls,alt))),this){true}
        val one=item.media()
        val two=item.media()
        assertEquals(alt,r.open(one))
        assertTrue(r.advance(one,404,false))
        assertEquals(hls,r.open(one))
        assertEquals(alt,r.open(two))
        assertFalse(r.advance(one,404,false))
    }
    @Test fun preferredRecordingCanReturnToOriginal()=runBlocking{
        val r=StreamRouter(TestCatalog(mapOf(item.url to listOf(hls),other.url to listOf(alt)),item),this){false}
        val m=other.media()
        assertEquals(hls,r.open(m))
        assertTrue(r.advance(m,403,false))
        assertEquals(alt,r.open(m))
        assertFalse(r.advance(m,403,false))
    }
    @Test fun unavailableCopyCanFallBackWithoutDeletingUserFile()=runBlocking{
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val temp=java.io.File(ctx.cacheDir,"personal-copy").apply{writeText("broken")}
        try{
            val route=StreamRouter(TestCatalog(mapOf(item.url to listOf(alt))),this){false}
            val queued=item.media()
            assertTrue(route.open(queued,temp).url.startsWith("file:"))
            assertTrue(route.advance(queued,null,false))
            assertEquals(alt,route.open(queued,temp))
            assertEquals("broken",temp.readText())
        }finally{temp.delete()}
    }

    @Test fun audioManifestsWithoutSuffix(){
        val url=Uri.parse("https://cdn.invalid/manifest")
        val hlsData="""#EXTM3U
#EXT-X-TARGETDURATION:5
#EXT-X-MAP:URI="init.mp4"
#EXTINF:4.25,
test.m4s
#EXT-X-ENDLIST"""
        val playlist=HlsPlaylistParser().parse(url,hlsData.byteInputStream()) as HlsMediaPlaylist
        assertEquals(4250000L,playlist.durationUs)
        val dashData="""<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT5S">
          <Period><AdaptationSet mimeType="audio/mp4" contentType="audio">
          <Representation id="1" bandwidth="96000" audioSamplingRate="44100" codecs="mp4a.40.2">
          <BaseURL>clip.m4a</BaseURL></Representation></AdaptationSet></Period></MPD>"""
        val manifest=DashManifestParser().parse(url,dashData.byteInputStream())
        assertEquals(C.TRACK_TYPE_AUDIO,manifest.getPeriod(0).adaptationSets.single().type)
    }
    @Test fun levelRespectsUserVolumeAfterTransition(){
        val old=PlaybackGain.level.value
        try{
            PlaybackGain.level.value=.42f
            assertEquals(.21f,PlaybackGain.mixed(.5f),.001f)
            assertEquals(.42f,PlaybackGain.mixed(1f),.001f)
            PlaybackGain.level.value=0f
            assertEquals(0f,PlaybackGain.mixed(1f),.001f)
        }finally{PlaybackGain.level.value=old}
    }
    private fun silence():ByteArray{
        val data=ByteBuffer.allocate(44+32000).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(32036).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(32000)
        return data.array()
    }
    @Test fun media3RecoversFromBrokenManifestAtSamePosition(){
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val temp=java.io.File(ctx.cacheDir,"recovery.wav").apply{writeBytes(silence())}
        val bad=java.io.File(ctx.cacheDir,"broken.m3u8").apply{writeText("not a manifest")}
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val catalog=TestCatalog(mapOf(item.url to listOf(
            hls.copy(url=Uri.fromFile(bad).toString()),alt.copy(url=Uri.fromFile(temp).toString())
        )))
        val r=StreamRouter(catalog,scope){false}
        val sources=LazyAudioFactory(ctx.cacheDir,r,DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx)))
        val player=ExoPlayer.Builder(ctx).setMediaSourceFactory(sources).build()
        val recovery=Continuity(player,catalog,scope,ctx.getSharedPreferences("test_recovery",0),r){}
        var errors=0
        player.addListener(recovery)
        player.addListener(object:Player.Listener{
            override fun onPlayerError(error:PlaybackException){
                if(++errors==1)assertTrue(recovery.recover(error.errorCodeName,null,false))
            }
        })
        try{
            player.setMediaItems(listOf(item.media(),item.media()),1,450L)
            player.prepare()
            val until=System.nanoTime()+TimeUnit.SECONDS.toNanos(8)
            while(player.playbackState!=Player.STATE_READY && errors<2 && System.nanoTime()<until){
                shadowOf(Looper.getMainLooper()).idleFor(20,TimeUnit.MILLISECONDS)
                Thread.sleep(8)
            }
            player.playerError?.let{throw it}
            assertEquals(1,errors)
            assertEquals(Player.STATE_READY,player.playbackState)
            assertEquals(1,player.currentMediaItemIndex)
            assertEquals(item.url,player.currentMediaItem?.mediaId)
            assertEquals(450L,player.currentPosition)
        }finally{scope.cancel();player.release();temp.delete();bad.delete()}
    }

    @Test fun actualMedia3PrepareAndSeek(){
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val temp=java.io.File(ctx.cacheDir,"test-silence.wav").apply{writeBytes(silence())}
        val link=alt.copy(url=Uri.fromFile(temp).toString())
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val r=StreamRouter(TestCatalog(mapOf(item.url to listOf(link))),scope){false}
        val sources=LazyAudioFactory(ctx.cacheDir,r,DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx)))
        val player=ExoPlayer.Builder(ctx).setMediaSourceFactory(sources).build()
        try{
            player.setMediaItems(listOf(item.media(),item.media()))
            player.prepare()
            val until=System.nanoTime()+TimeUnit.SECONDS.toNanos(8)
            while(player.playbackState!=Player.STATE_READY && player.playerError==null && System.nanoTime()<until){
                shadowOf(Looper.getMainLooper()).idleFor(20,TimeUnit.MILLISECONDS)
                Thread.sleep(8)
            }
            player.playerError?.let{throw it}
            assertEquals(Player.STATE_READY,player.playbackState)
            assertEquals(item.url,player.currentMediaItem?.mediaId)
            assertEquals(2000L,player.duration)
            player.seekTo(860L)
            assertEquals(860L,player.currentPosition)
        }finally{scope.cancel();player.release();temp.delete()}
    }
}
