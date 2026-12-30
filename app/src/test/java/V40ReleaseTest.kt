package app.muse.mobile.ui

import android.app.Application
import app.muse.mobile.domain.*
import app.muse.mobile.playback.crossfadeGain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class V40ReleaseTest {
    private fun song(id:String,title:String,by:String,sec:Long=180)=
        Entry("https://soundcloud.com/$id",title,by,null,Source.SoundCloud,seconds=sec)

    @Test fun noForbiddenBrandingWordInMainSources(){
        val mainDir=File("src/main")
        assertTrue("Expected src/main to exist",mainDir.isDirectory)
        val forbidden=Regex("вайб",RegexOption.IGNORE_CASE)
        val hits=mainDir.walkTopDown().filter{it.isFile && (it.extension=="kt" || it.extension=="xml")}
            .mapNotNull{f->if(forbidden.containsMatchIn(f.readText())) f.path else null}
            .toList()
        assertTrue("Found forbidden word in: $hits",hits.isEmpty())
    }

    @Test fun zeroTrashAndDurationBounds(){
        val bad=listOf(
            song("1","Fly Karke | Sabba | Gurlez Akhtar","Sabba"),
            song("2","HU HU HU HU","Random"),
            song("3","Song Karaoke Version","Karaoke"),
            song("4","Реакция на новый альбом","Блогер"),
            song("5","Полный фильм 2026","Киноканал")
        )
        assertTrue(ContentFilter.filter(bad).isEmpty())
        assertFalse(song("short","Intro","Artist",40).inChannel(false))
        assertTrue(song("ok","Track","Artist",210).inChannel(false))
        assertFalse(song("long","DJ Set 1 hour","DJ",1800).inChannel(false))
        assertTrue(song("mix","DJ Set 1 hour","DJ",1800).inChannel(false,query="dj set"))
    }

    @Test fun tasteGraphSignalsTwoSkipBanAndTimeDecay(){
        val t0=1_000_000_000_000L
        val a1=song("a1","Трек 1 (feat. Big Baby Tape & Toxi$)","madk1d")
        val bad1=song("b1","Bad 1","SpamArtist")
        val bad2=song("b2","Bad 2","SpamArtist")

        var s=TasteState()
        s=TasteEngine.onSearch(s,"madk1d",t0)
        assertEquals(6,s.artists["madk1d"])
        s=TasteEngine.onListened35s(s,a1,t0)
        assertEquals(9,s.artists["madk1d"])
        s=TasteEngine.onCompleted(s,a1,t0)
        assertEquals(14,s.artists["madk1d"])
        s=TasteEngine.onLike(s,a1,t0)
        assertEquals(21,s.artists["madk1d"])
        s=TasteEngine.onRepeatOrRewind(s,a1,t0)
        assertEquals(29,s.artists["madk1d"])

        // Feat graph extracted Big Baby Tape & Toxi$
        val feats=TasteEngine.extractFeatArtists(a1)
        assertTrue("Expected Big Baby Tape in $feats",feats.any{it.contains("Big Baby Tape",true)})
        assertTrue("Expected Toxi$ in $feats",feats.any{it.contains("Toxi$",true)})

        // 2 consecutive skips of same artist -> permanent hidden artist ban
        s=TasteEngine.onSkipOrDislike(s,bad1,t0)
        assertFalse("spamartist" in s.hiddenArtists)
        s=TasteEngine.onSkipOrDislike(s,bad2,t0)
        assertTrue("spamartist" in s.hiddenArtists)

        // Time decay: after 10 days (>7d), score decays by 0.85^3
        val after10Days=t0+10*TasteEngine.DAY_MS
        val decayed=TasteEngine.decayedScore(29,t0,after10Days)
        assertTrue("Expected decayed ($decayed) < 29",decayed in 14..22)
    }

    @Test fun wave652510AndDjRule(){
        val seed=song("s","Seed","CoreA")
        val state=TasteEngine.applyOnboarding(TasteState(),listOf("Русский рэп"),listOf("CoreA","CoreB"))
        val pool=(1..12).map{i->
            val artist=when{
                i<=4->"CoreA"
                i<=8->"CoreB"
                i<=10->"SceneC"
                else->"NewD$i"
            }
            song("t$i","Song $i",artist)
        }
        val queue=TroiEngine.runPatch(pool,TroiContext(seed=seed,taste=state,limit=8))
        assertEquals(8,queue.size)
        // DJ Rule: never consecutive same artist
        assertFalse(queue.zipWithNext().any{(a,b)->a.artistKey()==b.artistKey()})
    }

    @Test fun lyricsSearchCrossfadeAndClawdMatrix(){
        val matched=parseLrcSearchMatch("""[{"trackName":"Minor","artistName":"Miyagi & Эндшпиль"}]""")
        assertEquals("Miyagi & Эндшпиль Minor",matched)

        assertEquals(1f,crossfadeGain(5000,0),1e-4f)
        assertEquals(0.5f,crossfadeGain(2000,4),1e-4f)

        assertEquals(10,clawdMatrix.size)
        assertTrue(clawdMatrix.all{it.length==16})
        assertEquals(3,clawdPhrases.size)
    }
}
