package app.muse.mobile.domain

import kotlinx.coroutines.flow.MutableStateFlow

object PlaybackReport {
    val recovering=MutableStateFlow(false)
    val error=MutableStateFlow<String?>(null)
}

fun Throwable.explain():String {
    val chain=generateSequence(this){it.cause}.take(10).toList()
    val root=chain.last()
    val text=chain.asReversed().firstNotNullOfOrNull{it.message?.takeIf(String::isNotBlank)}.orEmpty()
    return (root.javaClass.simpleName+" · "+text)
        .replace(Regex("""(?i)(?:https?|content|file)://\S+"""),"[адрес]")
        .replace(Regex("""(?i)(?:client_id|token|key|signature|sig)=[^&\s]+"""),"[скрыто]")
        .replace('\n',' ').take(220)
}

fun shouldPreload(position:Long,duration:Long,hasNext:Boolean):Boolean =
    hasNext && duration>0 && duration-position in 1..10_000
