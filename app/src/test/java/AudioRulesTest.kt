package app.muse.mobile.domain

import app.muse.mobile.playback.mime
import androidx.media3.common.MimeTypes
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class AudioRulesTest {
    @Test fun preloadWindow(){
        assertFalse(shouldPreload(89_999,100_000,true))
        assertTrue(shouldPreload(90_000,100_000,true))
        assertFalse(shouldPreload(100_000,100_000,true))
        assertFalse(shouldPreload(95_000,100_000,false))
        assertFalse(shouldPreload(95_000,-1,true))
    }
    @Test fun preserveHttpButHideTemporaryLinks(){
        val text=IOException("Load error",IOException("HTTP 403 https://cdn.invalid/audio?token=hidden client_id=hidden")).explain()
        assertTrue(text.contains("403"))
        assertFalse(text.contains("hidden"))
    }
    @Test fun parserChosenByDeliveryNotFilename(){
        assertEquals(MimeTypes.APPLICATION_M3U8,Delivery.HLS.mime())
        assertEquals(MimeTypes.APPLICATION_MPD,Delivery.DASH.mime())
        assertNull(Delivery.PROGRESSIVE_HTTP.mime())
    }
}
