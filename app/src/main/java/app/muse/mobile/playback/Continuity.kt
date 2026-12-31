package app.muse.mobile.playback

import androidx.media3.common.*
import app.muse.mobile.domain.*
import kotlinx.coroutines.*

/** Only the service owns these jobs. No dependency on an Activity or an attached UI. */
internal class Continuity(
    private val player:Player,
    private val catalog:Catalog,
    private val scope:CoroutineScope,
    private val prefs:android.content.SharedPreferences,
    private val router:StreamRouter,
    private val notifySwitch:()->Unit
):Player.Listener {
    private var fallback:Job?=null
    private var wave:Job?=null
    private var pending:String?=null
    private var attempts=0
    private var nextTry=0L
    // Prevent skipping a whole playlist on a network outage. Only automatically
    // skip a failed recommendation while there is another item in this station.
    private var dropped=0
    private fun skipUnavailable(item:MediaItem):Boolean{
        if(item.station.isBlank() || !player.playWhenReady || player.repeatMode!=Player.REPEAT_MODE_OFF ||
            !player.hasNextMediaItem() || dropped>=2 || player.shuffleModeEnabled)return false
        if(player.getMediaItemAt(player.nextMediaItemIndex).station.isBlank())return false
        dropped++
        pending=null
        player.seekToNextMediaItem()
        player.prepare()
        return true
    }

    override fun onMediaItemTransition(mediaItem:MediaItem?,reason:Int){
        fallback?.cancel()
        wave?.cancel()
        attempts=0
        nextTry=0L
        if(mediaItem?.queueKey!=pending)pending=null
    }

    override fun onIsPlayingChanged(isPlaying:Boolean){
        if(isPlaying)dropped=0
        if(isPlaying && pending!=null && player.currentMediaItem?.queueKey==pending){
            pending=null
            notifySwitch()
        }
    }

    fun recover(message:String,code:Int?,transient:Boolean):Boolean{
        val item=player.currentMediaItem?:return false
        if(item.entry().source==Source.Local)return false
        val index=player.currentMediaItemIndex
        val position=player.currentPosition.coerceAtLeast(0)
        wave?.cancel()
        fallback?.cancel()
        PlaybackReport.recovering.value=true
        fallback=scope.launch{
            try{
                yield()
                val retry=router.advance(item,code,transient)
                ensureActive()
                if(player.currentMediaItemIndex!=index || player.currentMediaItem?.queueKey!=item.queueKey ||
                    player.playerError==null)return@launch
                if(!retry){
                    router.reset(item.queueKey)
                    if(!transient && skipUnavailable(item))return@launch
                    pending=null
                    PlaybackReport.error.value=message
                    return@launch
                }
                pending=item.queueKey
                PlaybackReport.error.value=null
                player.seekTo(index,position)
                player.prepare()
            } finally {PlaybackReport.recovering.value=false}
        }
        return true
    }

    private fun readyForMore():Boolean{
        if(!prefs.getBoolean("autowave",true) || player.repeatMode!=Player.REPEAT_MODE_OFF || player.shuffleModeEnabled)return false
        val current=player.currentMediaItem?:return false
        return refillDue(player.currentMediaItemIndex,player.mediaItemCount,prefs.getInt("wave.ahead",3),current.station.isNotEmpty())
    }

    override fun onPlaybackStateChanged(state:Int){
        if(state==Player.STATE_ENDED)tick()
    }

    fun tick(){
        if(!player.playWhenReady || !readyForMore() || player.playerError!=null || wave?.isActive==true)return
        val ended=player.playbackState==Player.STATE_ENDED
        if(!ended && !player.isPlaying && player.playbackState!=Player.STATE_BUFFERING)return
        if(attempts>=3 || android.os.SystemClock.elapsedRealtime()<nextTry)return
        val item=player.currentMediaItem?:return
        val seed=item.entry()
        if(seed.seconds>=900 || (seed.source==Source.Local && item.station.isEmpty()))return
        if(Matching.artistOf(seed).isBlank() && seed.source!=Source.Local)return
        val index=player.currentMediaItemIndex
        val count=player.mediaItemCount
        val tailId=player.getMediaItemAt(count-1).queueKey
        val played=(maxOf(0,count-150) until count).map{player.getMediaItemAt(it).entry()}
        val mode=item.station.ifEmpty{"track"}
        attempts++
        wave=scope.launch{
            yield()
            val tracks=try{
                recommendations(catalog,prefs,seed,played,personal=mode=="personal")
            }catch(cancel:CancellationException){throw cancel}
            catch(_:Exception){emptyList()}
            ensureActive()
            if(player.currentMediaItemIndex!=index || player.currentMediaItem?.queueKey!=item.queueKey ||
                player.mediaItemCount!=count || player.getMediaItemAt(count-1).queueKey!=tailId ||
                !readyForMore() || player.playerError!=null)return@launch
            if(tracks.isEmpty()){
                nextTry=android.os.SystemClock.elapsedRealtime()+if(player.hasNextMediaItem())18000 else 5000
                return@launch
            }
            val restart=player.playbackState==Player.STATE_ENDED
            player.addMediaItems(tracks.map{it.media(station=mode)})
            WaveMemory.remember(prefs,tracks)
            // Bound long sessions without touching explicitly queued albums or playlists.
            if(index>120 && (0 until 40).all{player.getMediaItemAt(it).station.isNotEmpty()}){
                player.removeMediaItems(0,40)
            }
            if(restart && player.playWhenReady)player.seekToDefaultPosition(player.mediaItemCount-tracks.size)
        }
    }
}
