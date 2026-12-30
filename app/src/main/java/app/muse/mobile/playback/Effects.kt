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
                var initial:Float?=null
                try{
                    while(isActive){
                        if(atEnd && (player.currentMediaItemIndex!=startItem || player.playbackState==Player.STATE_ENDED))break
                        if(atEnd && (!player.isPlaying || player.duration<=0)){
                            initial?.let{player.volume=it};initial=null
                            delay(200);continue
                        }
                        val remaining=if(atEnd)((player.duration-player.currentPosition)/player.playbackParameters.speed).toLong()
                            else end-SystemClock.elapsedRealtime()
                        if(remaining<=if(atEnd)60L else 0L){player.pause();break}
                        if(remaining<=3000){
                            val base=initial?:player.volume.also{initial=it}
                            player.volume=base*fadeGain(remaining)
                        }else initial?.let{player.volume=it;initial=null}
                        delay(if(remaining<=3300)40L else 350L)
                    }
                    deadline.compareAndSet(end,0L)
                }finally{
                    initial?.let{player.volume=it}
                    if(atEnd)player.pauseAtEndOfMediaItems=false
                }
            }
        }
    }
}

/** Measure low-frequency energy without recording or retaining PCM. */
object Bass: TeeAudioProcessor.AudioBufferSink {
    @Volatile var enabled=false
    @Volatile var level=0f
    private var stride=0
    private var smooth=0f
    private var k=0f
    override fun flush(sampleRateHz:Int,channelCount:Int,encoding:Int){
        stride=if(encoding==C.ENCODING_PCM_16BIT)channelCount*2 else 0
        k=1f-exp(-754f/sampleRateHz.coerceAtLeast(1))
        smooth=0f;level=0f
    }
    override fun handleBuffer(buffer:ByteBuffer){
        if(!enabled || stride<=0)return
        buffer.order(ByteOrder.nativeOrder())
        var peak=0f
        var i=buffer.position()
        while(i+1<buffer.limit()){
            smooth+=k*(buffer.getShort(i)/32768f-smooth)
            peak=max(peak,abs(smooth))
            i+=stride
        }
        level=max(level*.84f,(peak*2.6f).coerceAtMost(1f))
    }
}
class MeterRenderers(context:Context):DefaultRenderersFactory(context){
    override fun buildAudioSink(context:Context,enableFloatOutput:Boolean,enableAudioTrackPlaybackParams:Boolean):AudioSink =
        DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(TeeAudioProcessor(Bass))).build()
}
