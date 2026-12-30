package app.muse.mobile.domain

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class RecommendationTest {
    private fun track(id:String,title:String,by:String,source:Source=Source.YouTube)=
        Entry("https://example.com/$id",title,by,null,source,seconds=200)

    @Test fun blacklistDropsIndianAndAsianScripts(){
        val bad=listOf(
            track("1","केसरिया - Kesariya","Arijit Singh"),               // Devanagari
            track("2","Rowdy Baby","தனுஷ் Official"),                      // Tamil
            track("3","Naatu Naatu తెలుగు","MM Keeravani"),                 // Telugu
            track("4","বাংলা গান","Artist"),                                // Bengali
            track("5","أغنية عربية","Arabic Star"),                         // Arabic
            track("6","夜に駆ける","YOASOBI"),                              // Japanese
            track("7","강남스타일","PSY")                                   // Hangul
        )
        val good=listOf(
            track("10","Minor","Miyagi & Эндшпиль"),
            track("11","Положение","Скриптонит"),
            track("12","Blinding Lights","The Weeknd"),
            track("13","METAMORPHOSIS","INTERWORLD",Source.SoundCloud)
        )
        val filtered=ContentFilter.filter(bad+good)
        assertEquals(good,filtered)
    }

    @Test fun blacklistDropsStopWordsAndLabels(){
        val bad=listOf(
            track("1","New Hit Song 2026","T-Series"),
            track("2","Top Bollywood Party Mix","DJ Mix"),
            track("3","Best Punjabi Track","Speed Records"),
            track("4","Romantic Hindi Audio","Zee Music Company"),
            track("5","Tamil Mass BGM","Sony Music India"),
            track("6","Latest Bhojpuri Song","Tips Official"),
            track("7","Haryanvi Dance","Desi Beats"),
            track("8","Classic Song","YRF"),
            track("9","Morning Bhajan","Devotional"),
            track("10","Sufi Qawwali Night","Live")
        )
        val good=listOf(
            track("20","ASPHALT 8","MACAN"),
            track("21","Beverly Hills","Zivert"),
            track("22","FE!N","Travis Scott")
        )
        assertEquals(good,ContentFilter.filter(bad+good))
    }

    @Test fun blacklistNeverBlocksLocalFiles(){
        val local=track("local1","Hindi Study Audio","Local",Source.Local)
        assertTrue(ContentFilter.isAllowed(local))
    }

    @Test fun tasteEngineScoringAndPersistence(){
        val miyagi=track("m1","Minor","Miyagi & Эндшпиль")
        val skipTrack=track("s1","Boring Song","SkipArtist")
        var state=TasteState()
        state=TasteEngine.onLike(state,miyagi)
        assertEquals(5,state.artists[miyagi.artistKey()])
        state=TasteEngine.onCompleted(state,miyagi)
        assertEquals(8,state.artists[miyagi.artistKey()])
        state=TasteEngine.onSkipOrDislike(state,skipTrack)
        assertEquals(-10,state.artists[skipTrack.artistKey()])
        assertTrue(skipTrack.songKey() in state.rejectedKeys)

        val restored=TasteEngine.fromJson(TasteEngine.toJson(state))
        assertEquals(state,restored)

        val bollywood=track("b1","Bollywood Hit","T-Series",Source.SoundCloud)
        val fresh=track("m2","Captain","Miyagi & Эндшпиль",Source.SoundCloud)
        val next=Radio.select(miyagi,listOf(bollywood,skipTrack.copy(source=Source.SoundCloud),fresh),emptyList(),listOf(miyagi),emptySet(),emptySet(),restored)
        assertEquals(listOf(fresh),next)
    }

    @Test fun coldStartAndPersonalizedQueries(){
        val cold=TasteEngine.discoveryQueries(TasteState(),emptyList(),emptyList())
        assertEquals(TasteEngine.coldStartQueries,cold)

        val onboarded=TasteEngine.applyOnboarding(
            TasteState(),
            listOf("Русский рэп","Фонк / Электроника"),
            listOf("Скриптонит","MACAN","Miyagi & Эндшпиль")
        )
        assertTrue(onboarded.onboarded)
        val personal=TasteEngine.discoveryQueries(onboarded,emptyList(),emptyList())
        assertTrue(personal.any{it.contains("Скриптонит") && it.contains("лучшие треки")})
        assertTrue(personal.any{it.contains("feat")})
        assertTrue(personal.any{it.contains("новинки 2026")})
    }
}
