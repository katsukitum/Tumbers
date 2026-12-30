package app.muse.mobile.domain

private val noise=Regex("""\b(live|concert|stream|livestream|streaming|review|reaction|podcast|interview|official video|music video|karaoke|стрим[а-яё]*|концерт|обзор|реакция|интервью|подкаст|клип|караоке|полный фильм)\b""")
private val studio=Regex("""\b(official audio|audio|аудио|официальное аудио|topic|provided to)\b""")
private val longFormQuery=Regex("""\b(mix|dj\s*set|альбом|album|set|микс)\b""",RegexOption.IGNORE_CASE)

fun Entry.inChannel(podcast:Boolean,query:String=""):Boolean {
    if(kind!=Kind.Track)return true
    if(podcast)return seconds>=900
    val allowLong=longFormQuery.containsMatchIn(query)
    val durationOk=if(allowLong) seconds>=65 else seconds in 65..570
    return durationOk && !noise.containsMatchIn(title.lowercase()) &&
        (source!=Source.YouTube || studio.containsMatchIn("$title $by".lowercase()))
}

fun Entry.resumePoint(saved:Long)=if(seconds>=900 && saved in 1 until seconds*1000-3000)saved else 0L
