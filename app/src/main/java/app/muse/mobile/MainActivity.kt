package app.muse.mobile

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.muse.mobile.playback.PlaybackService
import app.muse.mobile.ui.*
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity:ComponentActivity(){
    private val model: PlayerModel by viewModels()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        val screen=windowManager.defaultDisplay
        val current=screen.mode
        screen.supportedModes.filter{
            it.physicalWidth==current.physicalWidth && it.physicalHeight==current.physicalHeight &&
                it.refreshRate<=120.5f && it.refreshRate>current.refreshRate
        }.maxByOrNull{it.refreshRate}?.let{fast->
            window.attributes=window.attributes.apply{preferredRefreshRate=fast.refreshRate}
        }
        val token=SessionToken(this,ComponentName(this,PlaybackService::class.java))
        val future=MediaController.Builder(this,token).buildAsync()
        future.addListener({
            if(!isDestroyed)runCatching { model.attach(future.get()) }
                .onFailure{model.message.value="Не удалось подключить службу"}
        },ContextCompat.getMainExecutor(this))
        release={model.detach();MediaController.releaseFuture(future)}
        setContent { TumbersScreen(model) }
    }
    private var release:()->Unit={}
    override fun onDestroy(){release();super.onDestroy()}
}
