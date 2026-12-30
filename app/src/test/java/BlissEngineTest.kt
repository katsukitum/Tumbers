package app.muse.mobile.domain

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class BlissEngineTest {
    private fun song(id:String,title:String,by:String,sec:Long=190)=
        Entry("https://soundcloud.com/$id",title,by,null,Source.SoundCloud,seconds=sec)

    @Test fun distancesAndAcousticClustering(){
        val phonk1=BlissEngine.analyze(song("1","Drift Phonk Night","Kordhell"))
        val phonk2=BlissEngine.analyze(song("2","Brazilian Phonk Drift","INTERWORLD"))
        val lofi=BlissEngine.analyze(song("3","Calm Lofi Piano Study","Chillhop",260))

        assertEquals(0f,BlissEngine.euclideanDistance(phonk1,phonk1),1e-5f)
        assertEquals(0f,BlissEngine.cosineDistance(phonk1,phonk1),1e-5f)
        assertEquals(0f,BlissEngine.mahalanobisDistance(phonk1,phonk1),1e-5f)

        val dPhonk=BlissEngine.mahalanobisDistance(phonk1,phonk2)
        val dCross=BlissEngine.mahalanobisDistance(phonk1,lofi)
        assertTrue("Expected two phonk tracks ($dPhonk) closer than phonk vs lofi ($dCross)",dPhonk<dCross)
    }

    @Test fun songToSongAndClosestToSongs(){
        val seed=song("s","Drift Phonk Turbo","PhonkA")
        val near=song("n","Phonk Drift Bass","PhonkB")
        val mid=song("m","Club Electronic Remix","EdmC")
        val far=song("f","Sleep Ambient Acoustic Piano","CalmD",320)
        val bad=song("b","Bollywood Hindi Phonk","T-Series")

        val closest=BlissEngine.closestToSongs(listOf(seed),listOf(far,bad,mid,near),limit=3)
        assertEquals(listOf(near,mid,far),closest)

        val chain=BlissEngine.songToSong(seed,listOf(far,bad,mid,near),limit=3)
        assertEquals(near,chain.first())
        assertFalse(bad in chain)
    }

    @Test fun pcmAnalysisDistinguishesLoudFastFromQuietSlow(){
        val rate=22050
        val quietSlow=ShortArray(rate){i->(sin(2.0*PI*180.0*i/rate)*2500.0).toInt().toShort()}
        val loudFast=ShortArray(rate){i->
            val burst=if((i/1200)%2==0)26000.0 else 4000.0
            (sin(2.0*PI*2400.0*i/rate)*burst).toInt().toShort()
        }
        val a=BlissEngine.analyzePcm(quietSlow,rate)
        val b=BlissEngine.analyzePcm(loudFast,rate)
        assertEquals(BlissEngine.FEATURE_COUNT,a.features.size)
        assertTrue("Loud fast signal should have higher ZCR & loudness",
            b.features[1]>a.features[1] && b.features[5]>a.features[5])
        assertTrue(BlissEngine.mahalanobisDistance(a,b)>1.0f)
    }
}
