package app.muse.mobile.domain

private val noise=Regex("""\b(live|concert|stream|livestream|streaming|review|reaction|podcast|interview|official video|music video|стрим[а-яё]*|концерт|обзор|реакция|интервью|подкаст|клип)\b""")
private val studio=Regex("""\b(official audio|audio|аудио|официальное аудио|topic|provided to)\b""")

fun Entry.inChannel(podcast:Boolean):Boolean {
    if(kind!=Kind.Track)return true
    if(podcast)return seconds>=900
    return seconds in 60..600 && !noise.containsMatchIn(title.lowercase()) &&
        (source!=Source.YouTube || studio.containsMatchIn("$title $by".lowercase()))
}

fun Entry.resumePoint(saved:Long)=if(seconds>=900 && saved in 1 until seconds*1000-3000)saved else 0L
