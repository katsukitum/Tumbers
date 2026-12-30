package app.muse.mobile.ui

import app.muse.mobile.domain.*
import org.junit.Assert.*
import org.junit.Test

class Ui21Test {
    @Test fun exactBoundaries(){
        val lines=listOf(1500L to "A",3200L to "B",9100L to "C")
        assertEquals(-1,lineAt(emptyList(),0L))
        assertEquals(-1,lineAt(lines,1499L))
        assertEquals(0,lineAt(lines,1500L))
        assertEquals(0,lineAt(lines,3199L))
        assertEquals(1,lineAt(lines,3200L))
        assertEquals(2,lineAt(lines,12000L))
    }
    @Test fun dayMixIsStable(){
        val songs=List(12){Entry("$it","Track $it","Artist",null,Source.Local)}
        val mix=mixFrom(songs+songs,77)
        assertEquals(mix,mixFrom(songs,77))
        assertEquals(songs.size,mix.size)
        assertEquals(songs.toSet(),mix.toSet())
        assertNotEquals(mix,mixFrom(songs,78))
    }
}
