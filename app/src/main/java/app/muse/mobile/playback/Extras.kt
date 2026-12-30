package app.muse.mobile.playback

import android.media.audiofx.Equalizer
import android.content.SharedPreferences
import androidx.media3.common.*
import app.muse.mobile.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.UUID

fun offlinePath(root:File,id:String)=File(File(root,"offline"),UUID.nameUUIDFromBytes(id.toByteArray()).toString())

class Bookmarks(private val player:Player,private val prefs:SharedPreferences):Player.Listener {
    private var last=-1L
    fun save(force:Boolean=false){
        val item=player.currentMediaItem?:return
        if((item.mediaMetadata.extras?.getLong("seconds")?:0)<900)return
        val pos=player.currentPosition
        if(!force && last==pos/5000)return
        last=pos/5000
        record(item,pos)
    }
    private fun record(item:MediaItem,pos:Long){
        val entry=item.entry()
        if(entry.seconds>=900)prefs.edit().putLong("resume:"+entry.url,entry.resumePoint(pos)).apply()
    }
    override fun onIsPlayingChanged(isPlaying:Boolean){if(!isPlaying)save(true)}
    override fun onPositionDiscontinuity(oldPosition:Player.PositionInfo,newPosition:Player.PositionInfo,reason:Int){
        oldPosition.mediaItem?.let{record(it,if(reason==Player.DISCONTINUITY_REASON_AUTO_TRANSITION)0 else oldPosition.positionMs)}
        last=-1
    }
}

object ToneControl:Player.Listener {
    private var session=0
    private var effect:Equalizer?=null
    val selected=MutableStateFlow(0)
    override fun onAudioSessionIdChanged(audioSessionId:Int){
        if(session==audioSessionId)return
        session=audioSessionId
        release()
        if(session>0)applyPreset(selected.value)
    }
    private fun release(){runCatching{effect?.release()};effect=null}
    fun close(){release();session=0;selected.value=0}
    fun applyPreset(id:Int):Boolean{
        release()
        selected.value=0
        if(id==0)return true
        if(session<=0)return false
        return runCatching{
            val eq=Equalizer(0,session)
            effect=eq
            val range=eq.bandLevelRange
            for(i in 0 until eq.numberOfBands.toInt()){
                val hz=eq.getCenterFreq(i.toShort())/1000
                val gain=when(id){
                    1->if(hz<250)400 else -100
                    2->if(hz in 350..3500)320 else -150
                    else->if(hz>4000)350 else 0
                }
                eq.setBandLevel(i.toShort(),gain.toShort().coerceIn(range[0],range[1]))
            }
            eq.enabled=true
            check(eq.enabled)
            selected.value=id
            true
        }.getOrElse{release();false}
    }
}
