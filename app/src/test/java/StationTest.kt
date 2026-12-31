@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.muse.mobile.playback

import android.app.Application
import android.os.Looper
import androidx.media3.common.*
import androidx.test.core.app.ApplicationProvider
import app.muse.mobile.domain.*
import java.lang.reflect.Proxy
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class StationTest{
    private val prefs get()=ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("station-fixture",0)
    private open class TestFeed:Catalog{
        @Volatile var requests=0
        override fun resolve(url:String):Link=error("Radio must not open audio")
        override fun invalidate(url:String){}
        override suspend fun segments(url:String)=emptyList<Segment>()
        override suspend fun soundCloud(query:String)=emptyList<Entry>()
        override suspend fun expand(entry:Entry)=emptyList<Entry>()
        override suspend fun related(entry:Entry):List<Entry>{
            requests++
            return (20..40).map{song5(it)}
        }
        override fun search(query:String,kind:Kind)=flow<Batch>{throw java.io.IOException("no search")}
    }
    @Test fun memoryRetainsWindowThenExpires(){
        prefs.edit().clear().putInt("wave.window",25).commit()
        val now=2000000000L
        WaveMemory.remember(prefs,(0..32).map{song5(it)},now)
        val song=song5(87)
        WaveMemory.remember(prefs,listOf(song),now+1)
        val recent=WaveMemory.recent(prefs,now+2)
        assertEquals(25,recent.size)
        assertTrue(song.recording() in recent)
        assertFalse(song5(24).recording() in recent)
        assertTrue(WaveMemory.recent(prefs,now+4*TasteEngine.DAY_MS).isEmpty())
    }
    @Test fun offlineStationNeverSendsFilenamesToNetwork()=runBlocking{
        val rows=JSONArray()
        for(i in 0..8)rows.put(JSONArray(listOf("content://test/$i","Title $i","Band $i","","Local",150)))
        prefs.edit().clear().putString("files",rows.toString()).commit()
        val catalog=TestFeed()
        val played=prefs.entries("files").take(1)
        val result=recommendations(catalog,prefs,played.first(),played)
        assertEquals(8,result.size)
        assertFalse(played.first() in result)
        assertEquals(0,catalog.requests)
        assertTrue(result.all{it.source==Source.Local})
    }
    @Test fun searchFallbackSurvivesUnavailableRecommendations()=runBlocking{
        prefs.edit().clear().commit()
        val catalog=object:TestFeed(){
            override suspend fun related(entry:Entry):List<Entry> = throw java.io.IOException("related unavailable")
            override fun search(query:String,kind:Kind)=flowOf(Batch(Source.SoundCloud,(1..10).map{song5(it)}))
        }
        assertEquals(8,recommendations(catalog,prefs,song5(0),listOf(song5(0)),false,Random(87)).size)
    }
    @Test fun queueFillsBeforeEndAndDiscardsStaleResults(){
        prefs.edit().clear().putInt("wave.ahead",3).commit()
        val queue=(1..4).map{song5(it).media(station="personal")}.toMutableList()
        val catalog=TestFeed()
        var current=0
        var adds=0
        val player=Proxy.newProxyInstance(Player::class.java.classLoader,arrayOf(Player::class.java)){_,method,args->
            when(method.name){
                "getCurrentMediaItem" -> queue[current]
                "getCurrentMediaItemIndex" -> current
                "getMediaItemAt" -> queue[args[0] as Int]
                "getMediaItemCount" -> queue.size
                "getPlaybackState" -> Player.STATE_READY
                "getRepeatMode" -> Player.REPEAT_MODE_OFF
                "getShuffleModeEnabled" -> false
                "getPlayerError" -> null
                "getPlayWhenReady","hasNextMediaItem","isPlaying" -> true
                "addMediaItems" -> {
                    queue.addAll((args.last() as List<*>).filterIsInstance<MediaItem>())
                    adds++
                    Unit
                }
                else->error("unexpected call "+method.name)
            }
        } as Player
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val router=StreamRouter(catalog,scope){false}
        val engine=Continuity(player,catalog,scope,prefs,router){}
        fun spin(condition:()->Boolean){
            val until=System.nanoTime()+TimeUnit.SECONDS.toNanos(4)
            while(!condition() && System.nanoTime()<until){
                shadowOf(Looper.getMainLooper()).idleFor(20,TimeUnit.MILLISECONDS)
                Thread.sleep(6)
            }
            assertTrue(condition())
        }
        try{
            engine.tick()
            engine.tick()
            spin{adds==1}
            assertEquals(12,queue.size)
            assertEquals(1,catalog.requests)
            assertEquals(8,WaveMemory.recent(prefs).size)
            assertTrue(queue.all{it.station=="personal"})
            engine.tick()
            current=8
            engine.onMediaItemTransition(queue[current],Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            engine.tick()
            // User changes the queue before the asynchronous response arrives.
            queue[queue.lastIndex]=song5(102).media()
            spin{catalog.requests>=2}
            shadowOf(Looper.getMainLooper()).idleFor(150,TimeUnit.MILLISECONDS)
            assertEquals(1,adds)
            assertEquals(song5(102).url,queue.last().mediaId)
        }finally{scope.cancel()}
    }
}
