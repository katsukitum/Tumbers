package app.muse.mobile.playback

import androidx.media3.common.C
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

class EffectsTest {
    @Test fun fadeStartsAtThreeSeconds(){
        assertEquals(1f,fadeGain(9000),0f)
        assertEquals(.5f,fadeGain(1500),.001f)
        assertEquals(0f,fadeGain(-1),0f)
    }
    @Test fun bassResponseDoesNotMoveAudioCursor(){
        fun response(hz:Int):Float{
            Bass.flush(48000,1,C.ENCODING_PCM_16BIT)
            val pcm=ByteBuffer.allocate(9600).order(ByteOrder.nativeOrder())
            for(i in 0 until 4800)pcm.putShort((10000*sin(2*PI*i*hz/48000)).toInt().toShort())
            pcm.flip()
            Bass.handleBuffer(pcm)
            assertEquals(0,pcm.position())
            return Bass.level
        }
        Bass.enabled=true
        try{assertTrue(response(60)>3*response(4000))}
        finally{Bass.enabled=false}
    }
}
