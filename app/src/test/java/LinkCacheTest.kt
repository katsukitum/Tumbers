package app.muse.mobile.data

import app.muse.mobile.domain.*
import app.tumbers.pipe.Pipe
import okhttp3.OkHttpClient
import org.junit.*
import org.junit.Assert.*
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger

class LinkCacheTest {
    @Test fun expiryAndInvalidation(){
        var now=0L
        val cache=LinkCache{now}
        var reads=0
        fun resolve()=cache.resolve("entry"){Link("link-"+(++reads),now+90000,160,Delivery.HLS)}
        assertSame(resolve(),resolve())
        now=45001
        assertEquals("link-2",resolve().url)
        cache.invalidate("entry")
        assertEquals("link-3",resolve().url)
    }
    @Test fun concurrentPreparationOnlyFetchesOnce(){
        val cache=LinkCache{0L}
        val reads=AtomicInteger()
        val pool=Executors.newFixedThreadPool(4)
        try{
            val tasks=List(16){pool.submit<Link>{cache.resolve("same"){
                reads.incrementAndGet()
                Link("audio",80000,160,Delivery.HLS)
            }}}
            tasks.forEach{assertEquals("audio",it.get(3,TimeUnit.SECONDS).url)}
            assertEquals(1,reads.get())
        }finally{pool.shutdownNow()}
    }
    @Test fun failedLoadsDoNotPoisonCache(){
        val cache=LinkCache{0L}
        assertTrue(runCatching{cache.resolve("a"){error("network")}}.isFailure)
        assertEquals(128,cache.resolve("a"){Link("ok",90000,128,Delivery.DASH)}.bitrate)
    }
}

class ResolverTest {
    @Test fun bothRealSourcesAndWarmCache(){
        Assume.assumeTrue(java.lang.Boolean.getBoolean("live"))
        val client=OkHttpClient.Builder().callTimeout(20,TimeUnit.SECONDS).build()
        Pipe.init(client)
        val repo=AudioExtractorRepository(client)
        for((url,type) in mapOf("https://www.youtube.com/watch?v=YE7VzlLtp-4" to Delivery.PROGRESSIVE_HTTP,
            "https://soundcloud.com/nasa/apollo-11-thats-one-small-step-for-a-man" to Delivery.HLS)){
            val start=System.nanoTime()
            val link=repo.resolve(url)
            val cold=System.nanoTime()
            val again=repo.resolve(url)
            val warm=System.nanoTime()
            assertEquals(type,link.delivery)
            assertTrue(link===again)
            println(type.name+" cold ms="+(cold-start)/1000000+" cache us="+(warm-cold)/1000)
        }
    }
}
