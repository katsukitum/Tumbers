package app.muse.mobile.domain

import org.junit.Assert.*
import org.junit.Test

class TroiEngineTest {
    private fun track(id:String,title:String,by:String)=
        Entry("https://soundcloud.com/$id",title,by,null,Source.SoundCloud,seconds=195)

    @Test fun hardDiscoveryModePrioritizesUnfamiliarArtists(){
        val seed=track("0","Minor","Miyagi")
        val familiar=track("1","Captain","Miyagi")
        val familiar2=track("2","Положение","Скриптонит")
        val fresh1=track("3","New Wave Track","FreshArtistA")
        val fresh2=track("4","Underground Beat","FreshArtistB")
        val blocked=track("5","Bollywood Party","T-Series")

        val result=TroiEngine.runPatch(
            listOf(familiar,familiar2,fresh1,fresh2,blocked),
            TroiContext(
                preset=TroiPreset.DISCOVERY,
                seed=seed,
                likes=listOf(seed,familiar2),
                limit=2
            )
        )
        assertEquals(2,result.size)
        assertTrue(result.all{it.artistKey() in setOf("freshartista","freshartistb")})
        assertFalse(blocked in result)
    }

    @Test fun moodPresetsRankMatchingTracksFirst(){
        val seed=track("0","Intro","Artist0")
        val calm=track("1","Calm Lofi Piano Study","ChillArtist")
        val energetic=track("2","Drift Phonk Turbo Remix","PhonkArtist")
        val night=track("3","Midnight Night Drive Slowed Reverb","NightArtist")

        val topCalm=TroiEngine.runPatch(listOf(energetic,night,calm),TroiContext(preset=TroiPreset.CALM,seed=seed,limit=1))
        assertEquals(listOf(calm),topCalm)

        val topNight=TroiEngine.runPatch(listOf(calm,energetic,night),TroiContext(preset=TroiPreset.NIGHT_DRIVE,seed=seed,limit=1))
        assertEquals(listOf(night),topNight)

        val topEnergetic=TroiEngine.runPatch(listOf(calm,night,energetic),TroiContext(preset=TroiPreset.ENERGETIC,seed=seed,limit=1))
        assertEquals(listOf(energetic),topEnergetic)
    }

    @Test fun patchQueriesRespectPreset(){
        val taste=TasteEngine.applyOnboarding(TasteState(),listOf("Русский рэп"),listOf("Скриптонит"))
        val vibeQ=TroiEngine.patchQueries(TroiPreset.MY_WAVE,taste,emptyList(),emptyList())
        assertTrue(vibeQ.any{it.contains("Скриптонит")})

        val calmQ=TroiEngine.patchQueries(TroiPreset.CALM,taste,emptyList(),emptyList())
        assertTrue(calmQ.any{it.contains("lofi",true) || it.contains("спокойная",true)})

        val discQ=TroiEngine.patchQueries(TroiPreset.DISCOVERY,taste,emptyList(),emptyList())
        assertTrue(discQ.any{it.contains("новинки 2026") || it.contains("похожие исполнители")})
    }
}
