package app.muse.mobile.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.muse.mobile.domain.*
import app.muse.mobile.playback.SmartOfflineManager
import app.muse.mobile.playback.ToneControl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private object QuietCatalog : Catalog {
    override fun search(query:String,kind:Kind):Flow<Batch> = emptyFlow()
    override suspend fun soundCloud(query:String) = emptyList<Entry>()
    override suspend fun expand(entry:Entry) = emptyList<Entry>()
    override fun resolve(url:String):Link = throw java.io.IOException("offline")
    override fun invalidate(url:String) {}
    override suspend fun segments(url:String) = emptyList<Segment>()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class V60ReleaseTest {
    @get:Rule val rule=createComposeRule()

    private fun song(id:String,title:String,by:String,sec:Long=195)=
        Entry("https://soundcloud.com/$id",title,by,null,Source.SoundCloud,seconds=sec)

    @Test fun dailyMixGeneratorCreates4ClustersAndTrackRadio(){
        val pool=listOf(
            song("1","Drift Phonk Night","PhonkA"),
            song("2","Phonk Turbo Bass","PhonkB"),
            song("3","Calm Lofi Piano Study","ChillA"),
            song("4","Ambient Sleep Rain","ChillB"),
            song("5","Русский рэп хит","RapA"),
            song("6","Новый релиз андерграунд","FreshA"),
            song("7","Bollywood Party","T-Series")
        )
        val taste=TasteEngine.applyOnboarding(TasteState(),listOf("Русский рэп"),listOf("RapA"))
        val mixes=DailyMixGenerator.generate(pool,taste,listOf(pool[4]),emptyList())
        assertEquals(4,mixes.size)
        assertTrue(mixes.all{m->m.tracks.none{it.by=="T-Series"}})
        assertTrue(mixes[0].tracks.first().by in setOf("PhonkA","RapA"))
        assertEquals("ChillA",mixes[1].tracks.first().by)

        val radio=DailyMixGenerator.trackRadio(pool[0],pool,taste,listOf(pool[4]),emptyList(),emptySet(),emptySet())
        assertTrue(radio.isNotEmpty())
        assertFalse(radio.any{it.by=="T-Series"})
    }

    @Test fun soundCapsuleStatsAndShareCard(){
        val now=1_700_000_000_000L
        val old=now-10*TasteEngine.DAY_MS
        val t1=song("1","Minor","Miyagi")
        val t2=song("2","Положение","Скриптонит")
        var events=emptyList<ListenEvent>()
        events=SoundCapsuleEngine.record(events,t1,180_000L,old)
        events=SoundCapsuleEngine.record(events,t1,180_000L,now-TasteEngine.DAY_MS)
        events=SoundCapsuleEngine.record(events,t2,240_000L,now-TasteEngine.DAY_MS)

        val restored=SoundCapsuleEngine.fromJson(SoundCapsuleEngine.toJson(events))
        assertEquals(3,restored.size)

        val week=SoundCapsuleEngine.compute(restored,7,now)
        assertEquals(7,week.totalMinutes)
        assertEquals(2,week.playCount)
        assertEquals(50,week.discoveryPercent) // t2 is new this week, t1 was played before

        val bmp=createSoundCapsuleBitmap(week,0xFF1ED760.toInt())
        assertEquals(1080,bmp.width)
        assertEquals(1920,bmp.height)
        bmp.recycle()
    }

    @Test fun hslColorFilterAndOfflineManagerAndEqPresets(){
        val neonYellow=Color(1f,1f,0f)
        val filtered=filterHslColor(neonYellow)
        val lum=0.299f*filtered.red+0.587f*filtered.green+0.114f*filtered.blue
        assertTrue("Filtered luminance ($lum) must stay well below neon yellow (0.89)",lum<0.55f)

        assertEquals("Доброе утро",timeOfDayGreeting(8))
        assertEquals("Добрый день",timeOfDayGreeting(14))
        assertEquals("Добрый вечер",timeOfDayGreeting(20))
        assertEquals("Доброй ночи",timeOfDayGreeting(2))
        assertEquals(6,ToneControl.eqPresetLabels.size)

        val tmp=File(ApplicationProvider.getApplicationContext<Application>().cacheDir,"test_offline_v6")
        val off=File(tmp,"offline").apply{mkdirs()}
        try{
            File(off,"a.bin").writeBytes(ByteArray(1024*600))
            File(off,"b.bin").writeBytes(ByteArray(1024*600))
            assertTrue(SmartOfflineManager.sizeBytes(tmp)>=1024*1200)
            val removed=SmartOfflineManager.enforceLimit(tmp,1L) // 1 MB limit evicts oldest
            assertTrue(removed>=1)
            SmartOfflineManager.clearAll(tmp)
            assertEquals(0L,SmartOfflineManager.sizeBytes(tmp))
        }finally{tmp.deleteRecursively()}
    }

    @Test fun homeSoundCapsuleAndLyricsSmokeTest(){
        val vm=PlayerModel(QuietCatalog,ApplicationProvider.getApplicationContext())
        vm.liked.value=listOf(song("1","Minor","Miyagi"),song("2","Drift Phonk","Kordhell"))
        rule.setContent{TumbersScreen(vm)}
        rule.waitForIdle()
        if(rule.onAllNodesWithText("Пропустить").fetchSemanticsNodes().isNotEmpty()){
            rule.onAllNodesWithText("Пропустить").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            rule.waitForIdle()
        }
        // Open Library -> Sound Capsule sheet
        rule.onAllNodesWithContentDescription("Медиатека").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onAllNodesWithText("Ваша капсула звука").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Капсула звука").assertExists()
        rule.onNodeWithText("Поделиться карточкой (1080×1920)").assertExists()
    }
}
