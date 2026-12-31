package app.muse.mobile.ui

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.muse.mobile.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Offline catalog: the UI must survive with no network results at all. */
private object EmptyCatalog : Catalog {
    override fun search(query:String,kind:Kind):Flow<Batch> = emptyFlow()
    override suspend fun soundCloud(query:String) = emptyList<Entry>()
    override suspend fun expand(entry:Entry) = emptyList<Entry>()
    override fun resolve(url:String):Link = throw java.io.IOException("offline")
    override fun invalidate(url:String) {}
    override suspend fun segments(url:String) = emptyList<Segment>()
}

/**
 * Smoke tests for the whole app UI. They render the real root screen (TumbersScreen)
 * on the JVM via Robolectric and walk through every tab, every settings page, the
 * player sheet and its tool panels. Any exception thrown during composition, layout
 * or drawing fails the test - the same exception that crashes the app on a phone.
 *
 * Run: gradlew testDebugUnitTest --tests "*AppSmokeTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class AppSmokeTest {
    @get:Rule val rule=createComposeRule()

    private val songs=(1..6).map{
        Entry("https://soundcloud.com/artist$it/song$it","Song $it","Artist ${it%3}",null,Source.SoundCloud,seconds=180L+it)
    }

    private fun launch(withMusic:Boolean=false):PlayerModel{
        val vm=PlayerModel(EmptyCatalog,ApplicationProvider.getApplicationContext())
        if(withMusic){
            vm.liked.value=songs.take(3)
            vm.history.value=songs.drop(2)
            vm.now.value=Now(item=songs[0],queue=songs,duration=180_000)
        }
        rule.setContent{TumbersScreen(vm)}
        rule.waitForIdle()
        // first launch shows onboarding dialog if no likes/history: dismiss it for general nav tests
        if(rule.onAllNodesWithText("Пропустить").fetchSemanticsNodes().isNotEmpty()){
            text("Пропустить")
        }
        // appearance is kept in a process-wide DataStore: reset it so every test starts from defaults
        openTab("Настройки")
        text("Плеер")
        text("Сбросить оформление")
        text("Внешний вид")
        openTab("Главная")
        return vm
    }
    private fun click(node:SemanticsNodeInteraction){
        // semantic click: presses the element itself, not whatever floats above it (e.g. the dock)
        node.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
    }
    private fun tap(description:String){
        click(rule.onAllNodesWithContentDescription(description).onFirst())
    }
    private fun text(label:String){
        // some rows appear only after background work (e.g. cache size) - wait up to 5 s
        runCatching{rule.waitUntil(5_000){rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}}
            .onFailure{throw AssertionError("No node with text '$label'. Screen:\n"+rule.onRoot().printToString(maxDepth=60))}
        val node=rule.onAllNodesWithText(label).onFirst()
        runCatching{node.performScrollTo()} // dialogs have nothing to scroll
        click(node)
    }
    private fun shows(label:String){
        runCatching{rule.waitUntil(5_000){rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}}
            .onFailure{throw AssertionError("Expected '$label' on screen. Screen:\n"+rule.onRoot().printToString(maxDepth=60))}
    }
    private fun openTab(name:String)=tap(name)

    private fun walkSettings(){
        openTab("Настройки")
        shows("Оформление")
        text("Плеер");shows("Кольцо вокруг обложки")
        text("Звук и сеть");shows("Источники");shows("Кэш и память")
        text("О проекте")
        text("Внешний вид");shows("Конструктор")
    }
    private fun walkTabs(){
        openTab("Главная")
        openTab("Поиск")
        openTab("Медиатека")
        for(c in listOf("Любимое","История","Очередь","Файлы"))text(c)
        text("Моя музыка")
        for(c in listOf("Плейлисты","Треки","Альбомы","Артисты"))text(c)
        walkSettings()
        openTab("Главная")
    }

    @Test fun settingsEveryPage(){
        launch()
        walkSettings()
    }

    @Test fun settingsTwiceAndBackHome(){
        launch()
        walkSettings()
        openTab("Главная")
        walkSettings()
    }

    @Test fun cacheDialogOpensAndCloses(){
        launch()
        openTab("Настройки")
        text("Звук и сеть")
        text("Очистить кэш")
        shows("Очистить кэш?")
        text("Отмена")
        text("Проверить соединение")
    }

    @Test fun everyTabEmptyLibrary(){
        launch()
        walkTabs()
    }

    @Test fun everyTabWithMusicAndMiniPlayer(){
        launch(withMusic=true)
        walkTabs()
    }

    @Test fun playerSheetAndTools(){
        launch(withMusic=true)
        // mini player: the row whose click action is labelled "Развернуть" opens the full player
        rule.onAllNodes(SemanticsMatcher("expand player"){
            it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick){null}?.label=="Развернуть"
        }).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
        for(tool in listOf("Текст песни","Вид плеера","Звук","Таймер сна","Ещё")){
            rule.onAllNodesWithContentDescription(tool).fetchSemanticsNodes().firstOrNull()?:continue
            tap(tool)
            rule.mainClock.advanceTimeBy(1000)
            rule.waitForIdle()
        }
    }

    @Test fun pixelModeEverywhere(){
        launch(withMusic=true)
        openTab("Настройки")
        text("Пиксельный режим")
        walkTabs()
        openTab("Настройки")
        text("Пиксельный режим")
    }

    @Test fun everyAppearanceOption(){
        launch(withMusic=true)
        openTab("Настройки")
        for(o in listOf("Графит","Тёплый","AMOLED","Лавандовый","Изумрудный","Красный","Монохром","Динамический","8 dp","24 dp","16 dp",
            "Карточки","Сетка 2 × 2","Список"))text(o)
        for(t in listOf("Строки над Play","Микс дня","Подкасты","Кнопка скачивания","Кнопка скорости","Плавное проявление при скролле"))
            repeat(2){text(t)}
        text("Плеер")
        for(o in listOf("Плавная волна","Змейка","Плавная капсула","Минимум","100%","50%"))text(o)
        for(t in listOf("Кольцо вокруг обложки","Наклон от гироскопа","Строки над кнопкой Play"))repeat(2){text(t)}
        text("Сбросить оформление")
        openTab("Главная")
    }

    @Test fun fullscreenLyricsStaysInsideBounds(){
        val vm=PlayerModel(EmptyCatalog,ApplicationProvider.getApplicationContext())
        val lines=listOf(
            0L to "Let's cause a scene so worth it",
            3000L to "A very long lyric line that must wrap cleanly and never touch screen edges"
        )
        val state=androidx.compose.runtime.mutableStateOf(Now(item=songs[0],duration=180_000,position=1000))
        val clock=androidx.compose.runtime.mutableFloatStateOf(1000f)
        rule.setContent{
            Styled{
                LyricsOnly(songs[0],SongText(lines,""){},state,clock,vm,true,{}){}
            }
        }
        rule.waitForIdle()
        val rootBounds=rule.onRoot().getUnclippedBoundsInRoot()
        val lineBounds=rule.onNodeWithText("Let's cause a scene so worth it").getUnclippedBoundsInRoot()
        val margin=androidx.compose.ui.unit.Dp(20f)
        org.junit.Assert.assertTrue("Left margin too small: ${lineBounds.left}",lineBounds.left>=rootBounds.left+margin)
        org.junit.Assert.assertTrue("Right margin too small: ${lineBounds.right} vs ${rootBounds.right}",lineBounds.right<=rootBounds.right-margin)
    }

    @Test fun dailyMixDotWaveRunsAndAcceleratesOnTap(){
        var launched=false
        rule.mainClock.autoAdvance=false
        rule.setContent{
            Styled{
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalArt provides ImageBitmap.imageResource(app.muse.mobile.R.drawable.collection)
                ){
                    DailyMix(songs){launched=true}
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Микс дня").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(700)
        org.junit.Assert.assertTrue("DailyMix tap should launch playback",launched)
    }

    @Test fun waveOnboardingAndAboutClawd(){
        val vm=PlayerModel(EmptyCatalog,ApplicationProvider.getApplicationContext())
        rule.setContent{TumbersScreen(vm)}
        rule.waitForIdle()
        shows("Настроить волну")
        text("Русский рэп")
        text("Скриптонит")
        text("MACAN")
        text("Обновить волну")
        org.junit.Assert.assertTrue(vm.taste.value.onboarded)
        org.junit.Assert.assertTrue("Русский рэп" in vm.taste.value.favoriteGenres)
        org.junit.Assert.assertTrue("Скриптонит" in vm.taste.value.favoriteArtists)
        // test mood chips and reopen via "Настроить волну"
        text("Бодрое")
        text("Ночной драйв")
        text("Настроить волну")
        shows("По характеру")
        text("Пропустить")
        // verify AboutProject renders Claw'd mascot and Tumbers 5.0
        openTab("Настройки")
        text("О проекте")
        shows("Tumbers 5.0")
        shows("Компилирую биты...")
        tap("Погладить Claw'd")
        shows("Моя волна настроена!")
    }
}
