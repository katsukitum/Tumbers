package app.muse.mobile.ui

import app.muse.mobile.domain.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class UpgradeTest {
    private fun song(id:Int,artist:String="A",source:Source=Source.SoundCloud)=
        Entry("$source/$id","Song $id",artist,null,source,seconds=210)
    @Test fun smartWave(){
        val seed=song(0)
        val hits=(1..20).map{song(it,if(it%2==0)"A" else "New $it")}
        val next=Radio.select(seed,hits+hits+seed+song(30).copy(seconds=1000),
            listOf(hits[0]),listOf(hits[1]),setOf(hits[2].songKey()),setOf(hits[3].url))
        assertEquals(8,next.size)
        assertEquals(8,next.distinctBy{it.songKey()}.size)
        // hits[1] is liked: liked songs are allowed (and boosted) in radio; recent/skipped/blocked are excluded
        assertTrue(next.all{it in hits && it !in listOf(hits[0],hits[2],hits[3])})
        assertTrue(next.map{it.by}.distinct().size>=3)
        assertFalse(next.zipWithNext().any{(a,b)->a.by==b.by})
    }
    @Test fun matchingBothWays(){
        val a=song(1)
        val b=song(1,"A - Topic",Source.YouTube)
        assertEquals(a,Matching.rank("A Song 1",listOf(b,a)).first())
        assertEquals(a,Matching.fallback(b,listOf(a)))
        assertEquals(b,Matching.fallback(a,listOf(b)))
        assertNull(Matching.fallback(a,listOf(b.copy(title="Song 1 remix"),b.copy(seconds=100))))
    }
    @Test fun simulatedFrames(){
        for(hz in listOf(60,120)){
            for(rate in listOf(.5f,1f,2f)){
                var pos=0f
                for(i in 1..hz*20){
                    val tick=i*10/hz
                    val sample=(tick*100*rate).toLong()
                    val time=i*1000f/hz
                    val updated=glidePosition(pos,sample,1000f/hz,rate,time-tick*100)
                    assertTrue(updated>=pos && updated-pos<36f)
                    assertTrue(abs(updated-time*rate)<2)
                    pos=updated
                }
            }
        }
        assertEquals(1000f,glidePosition(70000f,1000,8f,1f,0f),0f)
    }
    @Test fun tiltBoundaries(){
        var x=0f
        repeat(120){
            val next=tiltStep(x,1f,1f/120)
            assertTrue(next in x..10f)
            x=next
        }
        assertEquals(10f,x,.01f)
        assertTrue(abs(tiltStep(0f,6.28f,.1f))<.1f)
        assertTrue(tiltStep(0f,-1f,.1f)<0)
        assertEquals(2,Appearance().ring)
        assertTrue(Appearance().tilt)
    }
}
