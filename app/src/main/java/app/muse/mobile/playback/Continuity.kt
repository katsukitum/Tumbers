package app.muse.mobile.playback

import androidx.media3.common.*
import app.muse.mobile.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

/** Only the service owns these jobs. No dependency on an Activity or an attached UI. */
internal class Continuity(
    private val player:Player,
    private val catalog:Catalog,
    private val scope:CoroutineScope,
    private val prefs:android.content.SharedPreferences,
    private val notifySwitch:()->Unit
):Player.Listener {
    private var fallback:Job?=null
    private var wave:Job?=null
    private var pending:String?=null
    private var attempts=0
    private var nextTry=0L

    override fun onMediaItemTransition(mediaItem:MediaItem?,reason:Int){
        fallback?.cancel()
        wave?.cancel()
        attempts=0
        nextTry=0L
        if(mediaItem?.mediaId!=pending)pending=null
    }

    override fun onIsPlayingChanged(isPlaying:Boolean){
        if(isPlaying && pending!=null && player.currentMediaItem?.mediaId==pending){
            pending=null
            notifySwitch()
        }
    }

    fun recover(message:String):Boolean{
        val song=player.currentMediaItem?.entry()?:return false
        if(song.source==Source.Local || Matching.query(song).isBlank() ||
            player.currentMediaItem?.mediaMetadata?.extras?.getBoolean("direct")==true)return false
        val usedPreferred=preferred.containsKey(song.url)
        val index=player.currentMediaItemIndex
        val position=player.currentPosition.coerceAtLeast(0)
        wave?.cancel()
        fallback?.cancel()
        PlaybackReport.error.value="Ищем другую версию…"
        fallback=scope.launch{
            yield()
            val alternate=try{
                if(usedPreferred)song
                else if(song.source==Source.YouTube)Matching.fallback(song,catalog.soundCloud(Matching.query(song)))
                else{
                    val hits=mutableListOf<Entry>()
                    catalog.search(Matching.query(song),Kind.Track).collect{batch->
                        if(batch.source==Source.YouTube)hits+=batch.entries
                    }
                    Matching.fallback(song,hits)
                }
            }catch(cancel:CancellationException){throw cancel}
            catch(_:Exception){null}
            ensureActive()
            if(player.currentMediaItemIndex!=index || player.currentMediaItem?.mediaId!=song.url ||
                player.playerError==null)return@launch
            if(alternate==null){
                PlaybackReport.error.value=message+" · другой версии нет"
                return@launch
            }
            pending=alternate.url
            PlaybackReport.error.value=null
            // Preserve the rest of the playlist and any pause requested during lookup.
            player.replaceMediaItem(index,alternate.media(direct=true))
            player.seekTo(index,if(alternate.seconds>0 && position>=alternate.seconds*1000)0 else position)
            player.prepare()
        }
        return true
    }

    private fun tail()=prefs.getBoolean("autowave",true) && player.repeatMode==Player.REPEAT_MODE_OFF && !player.hasNextMediaItem()

    override fun onPlaybackStateChanged(state:Int){
        if(state==Player.STATE_ENDED)tick()
    }

    fun tick(){
        if(!player.playWhenReady || !tail() || player.playerError!=null || wave?.isActive==true)return
        val ended=player.playbackState==Player.STATE_ENDED
        if(!ended && (!player.isPlaying || player.duration<=0 || player.duration-player.currentPosition>35000))return
        if(attempts>=2 || android.os.SystemClock.elapsedRealtime()<nextTry)return
        val seed=player.currentMediaItem?.entry()?:return
        if(seed.source==Source.Local || seed.seconds>=900)return
        val artist=Matching.artistOf(seed).takeIf{it.isNotBlank()}?:return
        val index=player.currentMediaItemIndex
        val count=player.mediaItemCount
        val played=(maxOf(0,count-120) until count).map{player.getMediaItemAt(it).entry()}
        attempts++
        wave=scope.launch{
            yield()
            val tracks=try{
                recommendations(catalog,prefs,seed,played)
            }catch(cancel:CancellationException){throw cancel}
            catch(_:Exception){emptyList()}
            ensureActive()
            if(player.currentMediaItemIndex!=index || player.currentMediaItem?.mediaId!=seed.url ||
                player.mediaItemCount!=count || !tail() || player.playerError!=null)return@launch
            if(tracks.isEmpty()){
                nextTry=android.os.SystemClock.elapsedRealtime()+12000
                return@launch
            }
            val restart=player.playbackState==Player.STATE_ENDED
            player.addMediaItems(tracks.map{it.media()})
            if(restart)player.seekToDefaultPosition(count)
        }
    }
}
