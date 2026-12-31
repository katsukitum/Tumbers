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
        val options=getSharedPreferences("library",0)
        val router=StreamRouter(catalog,scope){options.getBoolean("economy",false)}
        val transport=http.newBuilder().callTimeout(0,java.util.concurrent.TimeUnit.MILLISECONDS).followRedirects(true).followSslRedirects(false)
            .addNetworkInterceptor { chain->
                val original=chain.request()
                val request=if(app.tumbers.pipe.YouTubeClientConfig.matches(original.url.host))
                    original.newBuilder().header("User-Agent",app.tumbers.pipe.YouTubeClientConfig.AGENT).removeHeader("Cookie").build()
                else original
                if(!request.isHttps)throw IOException("Требуется HTTPS")
                val response=chain.proceed(request)
                val contentType=response.header("Content-Type").orEmpty().substringBefore(';').trim()
                if(response.isSuccessful && contentType.startsWith("video/",true) &&
                    !contentType.equals("video/mp2t",true) && !contentType.equals("video/iso.segment",true)){
                    response.close()
                    throw IOException("Видеопоток отклонён")
                }
                response
            }.build()
        val upstream=DefaultDataSource.Factory(this,OkHttpDataSource.Factory(transport)
            .setUserAgent(app.tumbers.pipe.Pipe.AGENT))
        val sources=LazyAudioFactory(cacheDir,router,DefaultMediaSourceFactory(upstream))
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

        player.skipSilenceEnabled=options.getBoolean("silence",false)
        PlaybackGain.bind(player,scope,options)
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
        val continuity=Continuity(player,catalog,scope,options,router){
            android.widget.Toast.makeText(applicationContext,"Воспроизведение восстановлено",
                android.widget.Toast.LENGTH_SHORT).show()
        }
        player.addListener(continuity)
        var warmed:String?=null

        player.addListener(object:Player.Listener {
            override fun onPlayerError(error:PlaybackException){
                val httpError=generateSequence<Throwable>(error){it.cause}
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                val code=httpError?.responseCode
                val message=(if(code==null)error.errorCodeName else "HTTP "+code)+" · "+error.explain()
                val temporary=code in listOf(408,500,502,503,504) ||
                    generateSequence<Throwable>(error){it.cause}.any{it is java.net.SocketException ||
                        it is java.net.SocketTimeoutException || it is java.net.UnknownHostException}
                if(!continuity.recover(message,code,temporary))PlaybackReport.error.value=message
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
                if(player.isPlaying && player.isCurrentMediaItemSeekable && options.getBoolean("sponsor",true) &&
                    player.currentMediaItem?.let{router.source(it).url==it.mediaId}==true)
                    skips.skipTo(player.currentPosition,player.duration)?.let(player::seekTo)
                val remaining=if(player.duration>0) player.duration-player.currentPosition else Long.MAX_VALUE
                if(player.isPlaying && player.hasNextMediaItem() &&
                    (remaining in 1..18_000L || shouldPreload(player.currentPosition,player.duration,true))){
                    val id=player.getMediaItemAt(player.nextMediaItemIndex).mediaId
                    if(warmed!=id){
                        warmed=id
                        if(!offlinePath(cacheDir,id).isFile && id.startsWith("https://"))scope.launch(Dispatchers.IO){
                            try{catalog.resolve(id)}catch(_:IOException){ /* foreground loader handles errors */ }
                        }
                        player.preloadConfiguration=ExoPlayer.PreloadConfiguration(5_000_000L)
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
        PlaybackReport.recovering.value=false
        PlaybackReport.error.value=null
        ToneControl.close()
        Sleep.set(0)
        scope.cancel()
        session.player.release()
        session.release()
        super.onDestroy()
    }
}
