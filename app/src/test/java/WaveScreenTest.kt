package app.muse.mobile.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.muse.mobile.domain.*
import kotlinx.coroutines.flow.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class,qualifiers="w392dp-h856dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WaveScreenTest {
    @get:Rule val rule=createComposeRule()
    private val songs=listOf("Свет в окне","Ночной город","Февраль","Радиоволны","Новый день","Звёзды над водой")
        .mapIndexed{i,t->Entry("demo/$i",t,listOf("Север","Письма","Время","Ночь","Заря","Волны")[i],null,Source.SoundCloud,seconds=180)}
    private val catalog=object:Catalog{
        override fun search(query:String,kind:Kind)=flowOf(Batch(Source.SoundCloud,songs))
        override suspend fun soundCloud(query:String)=emptyList<Entry>()
        override suspend fun expand(entry:Entry)=emptyList<Entry>()
        override fun resolve(url:String):Link=error("Offline UI test")
        override fun invalidate(url:String){}
        override suspend fun segments(url:String)=emptyList<Segment>()
    }
    private lateinit var root:android.view.View
    private fun frame(file:String){
        rule.mainClock.advanceTimeBy(900)
        rule.waitForIdle()
        val bitmap=rule.runOnIdle{
            Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888).also{root.draw(android.graphics.Canvas(it))}
        }
        val out=java.io.File("build/reports/screens/$file.png")
        out.parentFile?.mkdirs()
        out.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        org.junit.Assert.assertTrue(bitmap.width>300)
    }
    @Test fun homeAndStationControls(){
        val vm=PlayerModel(catalog,ApplicationProvider.getApplicationContext())
        vm.liked.value=songs
        vm.now.value=Now(item=songs.first(),queue=songs,duration=180000,position=73000,buffered=101000)
        rule.setContent{val view=LocalView.current;SideEffect{root=view};TumbersScreen(vm)}
        frame("home")
        rule.onAllNodesWithText("Бодрое").onFirst().performClick()
        rule.waitForIdle()
        org.junit.Assert.assertEquals(TroiPreset.ENERGETIC,vm.wavePreset.value)
        rule.onAllNodes(SemanticsMatcher("expand"){
            it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick){null}?.label=="Развернуть"
        }).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        frame("player")
        rule.onNodeWithText("Далее").assertExists()
        rule.onNodeWithContentDescription("Очередь").performClick()
        rule.mainClock.advanceTimeBy(800)
        rule.onAllNodesWithContentDescription("Убрать из очереди").onFirst().assertExists()
        rule.onNodeWithText("Автоподбор похожих").assertExists()
    }
}
