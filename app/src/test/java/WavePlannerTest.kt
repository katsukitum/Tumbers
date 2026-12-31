package app.muse.mobile.playback

import app.muse.mobile.domain.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

internal fun song5(i:Int,artist:String="Studio $i",name:String="Song $i")=
    Entry("recording/$i",name,artist,null,Source.SoundCloud,seconds=195)

class WavePlannerTest{
    @Test fun noRepackagedSongsOrRecentlyServedAcrossCatalogues(){
        val song=song5(1,"Café","Дождь")
        val duplicate=Entry("other","Дождь (Official Audio)","Café - Topic",null,Source.YouTube,seconds=196)
        assertEquals(song.recording(),duplicate.recording())
        val duplicate2=song5(90,"Cloud","Океан (Премьера трека)")
        val queue=listOf(song5(2,"Cloud","Океан"))
        val clean=song5(9)
        val blocked=song5(12)
        val batch=WavePool(search=listOf(song,duplicate,duplicate2,clean,blocked),queued=queue,
            blocked=setOf(blocked.url),served=setOf(song.recording()))
        assertEquals(listOf(clean),WavePlanner.plan(batch))
        assertEquals(2,WavePlanner.plan(batch.copy(served=emptySet())).size)
    }
    @Test fun independentSourcesBoostConsensusAndArtistSpacingCrossesRefillBoundary(){
        val one=song5(1)
        val two=song5(2)
        val three=song5(3)
        val duplicateArtist=song5(4,one.by)
        val groups=listOf(listOf(one,three,two),listOf(three,one,duplicateArtist))
        val batch=WavePool(suggestions=groups,queued=listOf(song5(0,one.by)),personal=false)
        assertEquals(three,WavePlanner.plan(batch,random=Random(5)).first())
        val favorite=song5(40,"A")
        val picks=WavePlanner.plan(WavePool(
            favorites=listOf(favorite),search=(1..36).map{song5(it,if(it%2==0)"A" else "Name $it")},
            queued=listOf(favorite),profile=TasteState(artists=mapOf("a" to 150))
        ),random=Random(4))
        assertEquals(8,picks.size)
        (listOf(favorite)+picks).windowed(5).forEach{group->assertEquals(5,group.distinctBy{it.artistKey()}.size)}
    }
    @Test fun discoveryPrefersNewAndHidesUnwanted(){
        val known=song5(1)
        val new=song5(2)
        val hidden=song5(3)
        val rejected=song5(4)
        val p=WavePool(search=listOf(known,new,hidden,rejected,song5(6,name="Radio reaction"),song5(7,name="Reverb edit")),
            history=listOf(song5(5,known.by)),rejected=setOf(rejected.songKey()),preset=TroiPreset.DISCOVERY,
            profile=TasteState(hiddenArtists=setOf(hidden.artistKey())))
        assertEquals(listOf(new,known),WavePlanner.plan(p,random=Random(1)))
        assertTrue(WavePlanner.plan(p.copy(search=listOf(hidden,rejected))).isEmpty())
    }
    @Test fun noAutomaticArtistBanAfterTwoQuickSkips(){
        val song=song5(1)
        val after=TasteEngine.onQuickSkip(TasteEngine.onQuickSkip(TasteState(),song),song)
        assertTrue(after.artists.getValue(song.artistKey())<0)
        assertTrue(after.hiddenArtists.isEmpty())
        assertTrue(after.rejectedKeys.isEmpty())
    }
    @Test fun languageMoodAndColdStart(){
        val calm=song5(1,"Тихо","Спокойная акустика")
        val seeds=listOf(song5(2,"Raven","Phonk"),calm,song5(4,"Noise","Live interview"))
        val p=WavePool(search=seeds,preset=TroiPreset.CALM)
        assertEquals(calm,WavePlanner.plan(p).first())
        assertEquals(listOf(calm),WavePlanner.plan(p.copy(profile=TasteState(
            waveConfig=WaveConfig(language=WaveLanguage.RUSSIAN)))))
        assertTrue(WavePlanner.plan(WavePool()).isEmpty())
    }
    @Test fun refillIsProactiveButKeepsLargeUserQueue(){
        assertFalse(refillDue(1,6,3,true))
        assertTrue(refillDue(2,6,3,true))
        assertFalse(refillDue(2,6,3,false))
        assertTrue(refillDue(4,6,3,false))
        assertFalse(refillDue(-1,0,3,true))
    }
}
