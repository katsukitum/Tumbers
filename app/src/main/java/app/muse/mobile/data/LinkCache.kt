package app.muse.mobile.data

import app.muse.mobile.domain.Link

/** Resolve one key at a time without serializing unrelated sources or persisting URLs. */
class LinkCache(private val clock:()->Long=System::currentTimeMillis) {
    private val cache=object:LinkedHashMap<String,Link>(64,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Link>)=size>96
    }
    private val locks=Array(64){Any()}
    private fun lock(key:String)=locks[key.hashCode() and 63]

    fun invalidate(key:String){
        synchronized(cache){cache.remove(key)}
    }

    fun resolve(key:String,fetch:()->Link):Link=synchronized(lock(key)){
        val existing=synchronized(cache){cache[key]}
        if(existing!=null && existing.expires>clock()+45000L)return@synchronized existing
        val fresh=fetch()
        synchronized(cache){cache[key]=fresh}
        fresh
    }
}
