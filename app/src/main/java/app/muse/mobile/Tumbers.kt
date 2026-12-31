package app.muse.mobile

import android.app.Application
import app.muse.mobile.data.AudioExtractorRepository
import app.muse.mobile.domain.Catalog
import dagger.*
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import app.tumbers.pipe.Pipe
import javax.inject.*
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class Tumbers: Application() {
    @Inject lateinit var client: OkHttpClient
    override fun onCreate() {
        super.onCreate()
        Pipe.init(client)
    }
}

@dagger.Module @InstallIn(SingletonComponent::class)
abstract class Wiring {
    @Binds abstract fun catalog(impl: AudioExtractorRepository): Catalog
    companion object {
        @Provides @Singleton fun client():OkHttpClient = OkHttpClient.Builder()
            .cookieJar(okhttp3.CookieJar.NO_COOKIES)
            .connectTimeout(6,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).callTimeout(16,TimeUnit.SECONDS)
            .followSslRedirects(false).build()
    }
}

