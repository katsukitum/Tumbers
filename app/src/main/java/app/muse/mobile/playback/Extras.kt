package app.muse.mobile.playback

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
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
        val pos=player.currentPosition
        if(!force && last==pos/5000)return
        last=pos/5000
        val duration=player.duration
        val resumable=pos>=5000 && (duration<=0 || pos<duration-5000)
        if(player.isPlaying || prefs.getString("lastTrack",null)==item.mediaId){
            prefs.edit().putString("lastTrack",item.mediaId)
                .putLong("lastTime",if(resumable)pos else 0L).apply()
        }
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
    private var reverb:PresetReverb?=null
    private var loudness:LoudnessEnhancer?=null
    val selected=MutableStateFlow(0)
    // 0 = Original, 1 = Slowed + Reverb (0.85x), 2 = Speed Up (1.22x)
    val speedPreset=MutableStateFlow(0)
    val normalized=MutableStateFlow(false)

    override fun onAudioSessionIdChanged(audioSessionId:Int){
        if(session==audioSessionId)return
        session=audioSessionId
        releaseAll()
        if(session>0){
            applyPreset(selected.value)
            applyReverb(speedPreset.value==1)
            applyNormalization(normalized.value)
        }
    }
    private fun releaseEq(){runCatching{effect?.release()};effect=null}
    private fun releaseReverb(){runCatching{reverb?.release()};reverb=null}
    private fun releaseLoudness(){runCatching{loudness?.release()};loudness=null}
    private fun releaseAll(){releaseEq();releaseReverb();releaseLoudness()}
    fun close(){releaseAll();session=0;selected.value=0;speedPreset.value=0}

    fun applyReverb(on:Boolean):Boolean{
        releaseReverb()
        if(!on)return true
        if(session<=0)return false
        return runCatching{
            val r=PresetReverb(0,session)
            r.preset=PresetReverb.PRESET_LARGEHALL
            r.enabled=true
            reverb=r
            true
        }.getOrElse{releaseReverb();false}
    }

    fun applySpeedMode(mode:Int,player:Player):Float{
        speedPreset.value=mode
        val rate=when(mode){
            1->0.85f
            2->1.22f
            else->1.0f
        }
        player.setPlaybackSpeed(rate)
        applyReverb(mode==1)
        return rate
    }

    fun applyNormalization(on:Boolean):Boolean{
        normalized.value=on
        releaseLoudness()
        if(!on)return true
        if(session<=0)return false
        return runCatching{
            val le=LoudnessEnhancer(session)
            le.setTargetGain(320) // subtle +3.2 dB dynamic leveling
            le.enabled=true
            loudness=le
            true
        }.getOrElse{releaseLoudness();false}
    }

    val eqPresetLabels=listOf("Ровный","Мощный бас","Чистый вокал","Электроника","Рок","Ночной режим")

    fun applyPreset(id:Int):Boolean{
        releaseEq()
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
                    1->if(hz<250) 450 else -80                           // Мощный бас
                    2->if(hz in 350..3500) 340 else -140                 // Чистый вокал
                    3->if(hz<200 || hz>4000) 360 else -60                // Электроника
                    4->if(hz<250) 280 else if(hz in 800..2500) -120 else 320 // Рок
                    5->if(hz<180) -180 else if(hz>5000) -240 else 160    // Ночной режим
                    else->0
                }
                eq.setBandLevel(i.toShort(),gain.toShort().coerceIn(range[0],range[1]))
            }
            eq.enabled=true
            check(eq.enabled)
            selected.value=id
            true
        }.getOrElse{releaseEq();false}
    }
}
