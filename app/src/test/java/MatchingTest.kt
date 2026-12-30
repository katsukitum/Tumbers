package app.muse.mobile.domain

import org.junit.Assert.*
import org.junit.Test

class MatchingTest {
    private fun song(name:String,by:String="Луна",source:Source=Source.YouTube,seconds:Long=182)=
        Entry("$source/$by/$name",name,by,null,source,seconds=seconds)
    private val topic=song("Свет","Луна - Topic")
    private val official=song("Луна — Свет (Official Audio)")
    private val live=song("Луна - Свет (Live)")
    @Test fun rankAndMerge(){
        val hits=listOf(live,song("Иное (Official Audio)","Иной - Topic"),official,topic,official)
        assertEquals(listOf(official,topic),Matching.rank("Луна Свет",hits).take(2))
        assertEquals(4,Matching.rank("Луна Свет",hits).size)
    }
    @Test fun explicitLive(){
        assertEquals(live,Matching.rank("свет live",listOf(topic,live)).first())
    }
    @Test fun boundaries(){
        val a=song("Alive")
        assertEquals(a,Matching.rank("alive",listOf(song("Alive interview"),a)).first())
    }
    @Test fun refine(){
        assertEquals("Луна - Свет Official Audio",Matching.refined("Луна - Свет"))
        assertEquals("Свет Topic",Matching.refined("Свет"))
    }
    @Test fun alternate(){
        val valid=song("Свет",source=Source.SoundCloud)
        assertEquals(valid,Matching.fallback(official,listOf(song("Свет","Другой",Source.SoundCloud),valid)))
        assertEquals(valid,Matching.fallback(topic,listOf(valid)))
    }
    @Test fun rejectMismatches(){
        assertNull(Matching.fallback(topic,listOf(topic,song("Свет remix",source=Source.SoundCloud),
            song("Свет","Луна",Source.SoundCloud,290),song("Свет","Другой",Source.SoundCloud))))
    }
    @Test fun wave(){
        val hits=(1..15).map{song("Трек $it")}
        val next=Matching.wave(topic,listOf(hits[0]),listOf(live,official,song("Иное","Иной"))+hits+hits)
        assertEquals(hits.drop(1).take(8),next)
    }
    @Test fun crossPlatformDedup(){
        val a=song("Звезда",source=Source.SoundCloud)
        assertEquals(listOf(a),Matching.wave(topic,emptyList(),listOf(a,song("Луна - Звезда (Official Audio)"))))
    }
}
