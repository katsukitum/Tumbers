package app.muse.mobile.ui

import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun revealEdges(){
        assertEquals(0f,revealFraction(900,902,144f),0f)
        assertEquals(.5f,revealFraction(900,828,144f),.0001f)
        assertEquals(1f,revealFraction(900,700,144f),0f)
        assertTrue(revealFraction(900,900,0f).isFinite())
    }
    @Test fun revealIsMonotonic(){
        val frames=(0..240).map{revealFraction(1080,1080-it,220f)}
        assertTrue(frames.zipWithNext().all{(a,b)->a<=b && b-a<.008f})
        assertEquals(.94f,.94f+.06f*frames.first(),.00001f)
        assertEquals(1f,.25f+.75f*frames.last(),.00001f)
        assertEquals(0f,28f*(1-frames.last()),.00001f)
    }
    @Test fun homeDefaults(){
        val v=Appearance()
        assertEquals((0..5).toList(),v.order)
        assertTrue(v.hidden.isEmpty() && v.lyrics && v.slider==0 && v.reveal)
    }
}
