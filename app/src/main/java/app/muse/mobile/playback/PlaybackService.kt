@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.muse.mobile.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.*
import androidx.media3.datasource.*
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.*
import app.muse.mobile.MainActivity
import app.muse.mobile.R
import app.muse.mobile.domain.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Inject

import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

@AndroidEntryPoint
class PlaybackService: MediaSessionService(){
    @Inject lateinit var catalog:Catalog
    @Inject lateinit var http:OkHttpClient
    private lateinit var session:MediaSession
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var lookup:Job?=null
    private var skips=emptyList<Segment>()

    override fun onCreate(){
        super.onCreate()
        val transport=http.newBuilder().followRedirects(true).followSslRedirects(false)
            .addNetworkInterceptor { chain->
                val original=chain.request()
                val request=if(app.tumbers.pipe.YouTubeClientConfig.matches(original.url.host))
                    original.newBuilder().header("User-Agent",app.tumbers.pipe.YouTubeClientConfig.AGENT).removeHeader("Cookie").build()
                else original
                if(!request.isHttps)throw IOException("Требуется HTTPS")
                val response=chain.proceed(request)
                if(response.header("Content-Type").orEmpty().startsWith("video/",true)){
                    response.close()
                    throw IOException("Видеопоток отклонён")
                }
                response
            }.build()
        val upstream=DefaultDataSource.Factory(this,OkHttpDataSource.Factory(transport)
            .setUserAgent(app.tumbers.pipe.Pipe.AGENT))
        val sources=LazyAudioFactory(cacheDir,catalog,DefaultMediaSourceFactory(upstream))
        val load=DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000,50_000,1_500,3_000)
            .setPrioritizeTimeOverSizeThresholds(true).build()
        val selector=DefaultTrackSelector(this)
        selector.parameters=selector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO,true).build()
        val attrs=AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val player=ExoPlayer.Builder(this,MeterRenderers(this))
            .setAudioAttributes(attrs,true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMediaSourceFactory(sources).setTrackSelector(selector).setLoadControl(load)
            .build()

        val options=getSharedPreferences("library",0)
        player.skipSilenceEnabled=options.getBoolean("silence",false)
        Sleep.bind(player,scope)
        val marks=Bookmarks(player,getSharedPreferences("library",0))
        player.addListener(marks)
        player.addListener(ToneControl)
        ToneControl.onAudioSessionIdChanged(player.audioSessionId)
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        session=MediaSession.Builder(this,player).setSessionActivity(open).build()
        val notification=DefaultMediaNotificationProvider.Builder(this)
            .setChannelId("tumbers.playback").setNotificationId(61).build()
        notification.setSmallIcon(R.drawable.note)
        setMediaNotificationProvider(notification)
        val continuity=Continuity(player,catalog,scope,getSharedPreferences("library",0)){
            android.widget.Toast.makeText(applicationContext,"Переключено на резервный поток",
                android.widget.Toast.LENGTH_SHORT).show()
        }
        player.addListener(continuity)
        var warmed:String?=null
        var retryId:String?=null
        player.addListener(object:Player.Listener {
            override fun onPlayerError(error:PlaybackException){
                val httpError=generateSequence<Throwable>(error){it.cause}
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                val id=player.currentMediaItem?.mediaId
                val code=httpError?.responseCode
                if(id!=null && id.startsWith("https://") && code in listOf(401,403,410) && retryId!=id){
                    retryId=id
                    val resume=player.currentPosition.coerceAtLeast(0)
                    val failedIndex=player.currentMediaItemIndex
                    catalog.invalidate(preferred[id]?:id)
                    PlaybackReport.error.value=null
                    scope.launch {
                        yield()
                        if(player.currentMediaItemIndex==failedIndex && player.currentMediaItem?.mediaId==id && player.playerError!=null){
                            player.seekTo(failedIndex,resume)
                            player.prepare()
                        }
                    }
                }else{
                    val message=(if(code==null)error.errorCodeName else "HTTP "+code)+" · "+error.explain()
                    if(!continuity.recover(message))PlaybackReport.error.value=message
                }
            }
            override fun onPlaybackStateChanged(state:Int){
                if(state==Player.STATE_READY)PlaybackReport.error.value=null
            }
            override fun onIsPlayingChanged(isPlaying:Boolean){
                val item=player.currentMediaItem?.entry()
                app.muse.mobile.widget.TumbersWidget.updateAll(
                    applicationContext,
                    item?.title?:"Tumbers",
                    item?.by?:"Моя волна",
                    isPlaying
                )
            }
            override fun onMediaItemTransition(item:MediaItem?,reason:Int){
                val entry=item?.entry()
                app.muse.mobile.widget.TumbersWidget.updateAll(
                    applicationContext,
                    entry?.title?:"Tumbers",
                    entry?.by?:"Моя волна",
                    player.isPlaying
                )
                warmed=null
                if(retryId!=item?.mediaId)retryId=null
                player.preloadConfiguration=ExoPlayer.PreloadConfiguration.DEFAULT
                PlaybackReport.error.value=null
                lookup?.cancel()
                skips=emptyList()
                val id=item?.mediaId?:return
                if(offlinePath(cacheDir,id).isFile)return
                if(item.mediaMetadata.extras?.getString("source")!="YouTube")return
                lookup=scope.launch {
                    try {
                        val segments=catalog.segments(id)
                        if(player.currentMediaItem?.mediaId==id)skips=segments
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){ /* optional metadata never blocks playback */ }
                }
            }
        })
        scope.launch {
            while(isActive){
                marks.save()
                continuity.tick()
                val silence=options.getBoolean("silence",false)
                if(player.skipSilenceEnabled!=silence)player.skipSilenceEnabled=silence
                val norm=options.getBoolean("normalize",false)
                if(ToneControl.normalized.value!=norm)ToneControl.applyNormalization(norm)
                val cfSec=options.getInt("crossfade",3).coerceIn(0,8)
                if(cfSec>0 && Sleep.deadline.value==0L && player.isPlaying && player.duration>30_000 && player.hasNextMediaItem()){
                    val rem=player.duration-player.currentPosition
                    val pos=player.currentPosition
                    val fadeInWindow=(minOf(cfSec,2)*1000L)
                    val gain=when{
                        rem in 1..(cfSec*1000L)->crossfadeGain(rem,cfSec)
                        pos in 0..fadeInWindow->(pos/fadeInWindow.toFloat()).coerceIn(0.25f,1f)
                        else->1f
                    }
                    if(kotlin.math.abs(player.volume-gain)>0.02f)player.volume=gain
                }
                if(player.isPlaying && player.isCurrentMediaItemSeekable && options.getBoolean("sponsor",true) &&
                    !preferred.containsKey(player.currentMediaItem?.mediaId.orEmpty()))
                    skips.skipTo(player.currentPosition,player.duration)?.let(player::seekTo)
                if(player.isPlaying && shouldPreload(player.currentPosition,player.duration,player.hasNextMediaItem())){
                    val id=player.getMediaItemAt(player.nextMediaItemIndex).mediaId
                    if(warmed!=id){
                        warmed=id
                        if(!offlinePath(cacheDir,id).isFile && id.contains("soundcloud.com/"))scope.launch(Dispatchers.IO){
                            try{catalog.resolve(id)}catch(_:IOException){ /* foreground loader reports errors */ }
                        }
                        player.preloadConfiguration=ExoPlayer.PreloadConfiguration(3_000_000L)
                    }
                }
                delay(if(skips.isEmpty())750 else 220)
            }
        }
    }

    override fun onGetSession(controllerInfo:MediaSession.ControllerInfo):MediaSession? =
        session.takeIf { controllerInfo.packageName==packageName || controllerInfo.isTrusted }

    override fun onTaskRemoved(rootIntent:Intent?) {
        if(!isPlaybackOngoing)pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy(){
        ToneControl.close()
        Sleep.set(0)
        scope.cancel()
        session.player.release()
        session.release()
        super.onDestroy()
    }
}
