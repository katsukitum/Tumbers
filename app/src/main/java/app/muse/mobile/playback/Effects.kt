@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.muse.mobile.playback

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.*
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.audio.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

internal fun fadeGain(remaining:Long)=(remaining/3000f).coerceIn(0f,1f)
internal fun crossfadeGain(remainingMs:Long,crossfadeSec:Int):Float{
    val window=crossfadeSec.coerceIn(0,8)*1000f
    if(window<=0f)return 1f
    return (remainingMs/window).coerceIn(0.08f,1f)
}

/** Only this mixer writes the player's volume. Effects multiply the listener's chosen level. */
internal object PlaybackGain {
    val level=MutableStateFlow(1f)
    var pause=1f
    var sleep=1f
    fun mixed(transition:Float)=(level.value*pause*sleep*transition).coerceIn(0f,1f)
    fun bind(player:ExoPlayer,scope:CoroutineScope,options:android.content.SharedPreferences){
        level.value=options.getFloat("playerGain",1f).coerceIn(0f,1f)
        pause=1f
        sleep=1f
        var fadeIn=false
        player.addListener(object:Player.Listener{
            override fun onMediaItemTransition(mediaItem:MediaItem?,reason:Int){
                fadeIn=reason==Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                player.volume=mixed(if(fadeIn && options.getInt("crossfade",3)>0).1f else 1f)
            }
        })
        scope.launch{
            while(isActive){
                val sec=options.getInt("crossfade",3).coerceIn(0,8)
                val pos=player.currentPosition
                if(pos>=minOf(2,sec)*1000L)fadeIn=false
                val rem=player.duration-pos
                val transition=when{
                    sec==0 || Sleep.deadline.value!=0L || player.duration<30000->1f
                    fadeIn->(pos/(minOf(2,sec)*1000f)).coerceIn(.1f,1f)
                    player.hasNextMediaItem() && player.repeatMode!=Player.REPEAT_MODE_ONE &&
                        rem in 0..sec*1000L ->crossfadeGain(rem,sec)
                    else->1f
                }
                val next=mixed(transition)
                if(kotlin.math.abs(player.volume-next)>.001f || next==0f && player.volume!=0f)player.volume=next
                delay(if(transition<1f || sleep<1f || pause<1f || player.isPlaying && rem in 0..(sec+1)*1000L)25 else 110)
            }
        }
    }
}

object Sleep {
    // -1 ends on the current item, 0 cancels, positive values use elapsed realtime.
    val deadline=MutableStateFlow(0L)
    fun set(minutes:Int){
        deadline.value=if(minutes<=0)minutes.toLong() else SystemClock.elapsedRealtime()+minutes*60000L
    }
    fun bind(player:ExoPlayer,scope:CoroutineScope){
        player.addListener(object:Player.Listener{
            override fun onPlayWhenReadyChanged(playWhenReady:Boolean,reason:Int){
                if(!playWhenReady && reason==Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)deadline.compareAndSet(-1L,0L)
            }
        })
        scope.launch {
            deadline.collectLatest{end->
                if(end==0L)return@collectLatest
                val atEnd=end<0
                val startItem=player.currentMediaItemIndex
                if(atEnd)player.pauseAtEndOfMediaItems=true

                try{
                    while(isActive){
                        if(atEnd && (player.currentMediaItemIndex!=startItem || player.playbackState==Player.STATE_ENDED))break
                        if(atEnd && (!player.isPlaying || player.duration<=0)){
                            PlaybackGain.sleep=1f
                            delay(200);continue
                        }
                        val remaining=if(atEnd)((player.duration-player.currentPosition)/player.playbackParameters.speed).toLong()
                            else end-SystemClock.elapsedRealtime()
                        if(remaining<=if(atEnd)60L else 0L){player.pause();break}
                        PlaybackGain.sleep=fadeGain(remaining)
                        delay(if(remaining<=3300)40L else 350L)
                    }
                    deadline.compareAndSet(end,0L)
                }finally{
                    PlaybackGain.sleep=1f
                    if(atEnd)player.pauseAtEndOfMediaItems=false
                }
            }
        }
    }
}

/** Measure low-frequency energy, RMS loudness, and spectral brightness without recording PCM. */
object Bass: TeeAudioProcessor.AudioBufferSink {
    @Volatile var enabled=false
    @Volatile var level=0f
    @Volatile var rmsEnergy=0f
    @Volatile var brightness=0f
    private var stride=0
    private var smooth=0f
    private var k=0f
    override fun flush(sampleRateHz:Int,channelCount:Int,encoding:Int){
        stride=if(encoding==C.ENCODING_PCM_16BIT)channelCount*2 else 0
        k=1f-exp(-754f/sampleRateHz.coerceAtLeast(1))
        smooth=0f;level=0f;rmsEnergy=0f;brightness=0f
    }
    override fun handleBuffer(buffer:ByteBuffer){
        if(stride<=0)return
        buffer.order(ByteOrder.nativeOrder())
        var peak=0f
        var sumSq=0f
        var diffSq=0f
        var prev=0f
        var count=0
        var i=buffer.position()
        while(i+1<buffer.limit()){
            val sample=buffer.getShort(i)/32768f
            sumSq+=sample*sample
            val d=sample-prev
            diffSq+=d*d
            prev=sample
            count++
            if(enabled){
                smooth+=k*(sample-smooth)
                peak=max(peak,abs(smooth))
            }
            i+=stride
        }
        if(count>0){
            rmsEnergy=rmsEnergy*0.75f+sqrt(sumSq/count)*0.25f
            brightness=brightness*0.75f+sqrt(diffSq/count)*0.25f
        }
        if(enabled)level=max(level*.84f,(peak*2.6f).coerceAtMost(1f))
    }
}
class MeterRenderers(context:Context):DefaultRenderersFactory(context){
    override fun buildAudioSink(context:Context,enableFloatOutput:Boolean,enableAudioTrackPlaybackParams:Boolean):AudioSink =
        DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(TeeAudioProcessor(Bass))).build()
}
