package app.muse.mobile.domain
import org.junit.Assert.*
import org.junit.Test

class SegmentsTest {
    private val ranges=listOf(Segment(100,300),Segment(180,450),Segment(700,900))
    @Test fun boundaries(){
        assertNull(ranges.skipTo(99,1000))
        assertEquals(300L,ranges.skipTo(100,1000))
        assertNull(ranges.skipTo(450,1000))
    }
    @Test fun overlapping(){assertEquals(450L,ranges.skipTo(200,1000))}
    @Test fun invalidDuration(){
        assertNull(ranges.skipTo(101,-1))
        assertNull(ranges.skipTo(701,800))
    }
}
