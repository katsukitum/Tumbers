package app.muse.mobile.data

import app.muse.mobile.domain.Link

/** Resolve one key at a time without serializing unrelated sources or persisting URLs. */
class LinkCache(private val clock:()->Long=System::currentTimeMillis) {
    private val cache=object:LinkedHashMap<String,List<Link>>(64,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,List<Link>>)=size>96
    }
    private val locks=Array(64){Any()}
    private fun lock(key:String)=locks[key.hashCode() and 63]

    fun invalidate(key:String){
        synchronized(cache){cache.remove(key)}
    }

    fun resolve(key:String,fetch:()->Link):Link=variants(key){listOf(fetch())}.first()

    fun variants(key:String,fetch:()->List<Link>):List<Link> = synchronized(lock(key)){
        val existing=synchronized(cache){cache[key]}
        val cutoff=clock()+45000L
        val valid=existing?.filter{it.expires>cutoff}
        if(!valid.isNullOrEmpty())return@synchronized valid
        val fresh=fetch().toList()
        if(fresh.isEmpty())throw java.io.IOException("Нет совместимых аудиодорожек")
        synchronized(cache){cache[key]=fresh}
        fresh
    }
}
