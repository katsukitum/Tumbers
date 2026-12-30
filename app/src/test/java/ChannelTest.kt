package app.muse.mobile.domain

import org.junit.Assert.*
import org.junit.Test

class ChannelTest {
    private val item=Entry("id","Song (Official Audio)","Artist",null,Source.YouTube,seconds=180)
    @Test fun musicBoundaries(){
        for(n in listOf(0L,64,571,899,900))assertFalse(item.copy(seconds=n).inChannel(false))
        for(n in listOf(65L,570))assertTrue(item.copy(seconds=n).inChannel(false))
    }
    @Test fun studioSignals(){
        for(title in listOf("Live Audio","Official Video","Обзор Audio","Reaction Audio","Song"))
            assertFalse(item.copy(title=title).inChannel(false))
        assertTrue(item.copy(title="Song",by="Artist - Topic").inChannel(false))
        assertTrue(item.copy(title="Song",source=Source.SoundCloud).inChannel(false))
    }
    @Test fun episodes(){
        val episode=item.copy(seconds=900)
        assertFalse(item.copy(seconds=899).inChannel(true))
        assertTrue(episode.inChannel(true))
        assertEquals(12345L,episode.resumePoint(12345))
        assertEquals(0L,episode.resumePoint(899000))
        assertEquals(0L,episode.resumePoint(-1))
        assertEquals(0L,item.resumePoint(12345))
    }
}
