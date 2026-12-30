package app.muse.mobile.ui

import org.junit.Assert.*
import org.junit.Test

class LyricsTest {
    @Test fun fractionalPrecisionAndOrder(){
        val lines=timedLines("[01:12.123]B\n[00:04.5]A\n[01:10.22]C")
        assertEquals(listOf(4500L,70220L,72123L),lines.map{it.first})
    }
    @Test fun repeatedStamp(){
        assertEquals(listOf(1000L to "A",2000L to "A"),timedLines("[00:01][00:02] A "))
    }
    @Test fun skipMalformed(){
        assertTrue(timedLines("[ar:Artist]\n[03:61]B\n[00:01]  \n[999999999999999999999:12]invalid").isEmpty())
    }
}
