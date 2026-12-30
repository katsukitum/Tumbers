package app.muse.mobile.domain

/**
 * Zero-Trash Regional & Language Blacklist Filter (RU Lock + Unicode Script & Label Guard).
 * Immediately drops South-Asian, Arabic, and East-Asian scripts as well as Bollywood/
 * non-music stop-words from search and recommendation feeds.
 */
object ContentFilter {
    private val blockedWords=listOf(
        "bollywood","hindi","punjabi","tamil","telugu","bhojpuri","haryanvi",
        "marathi","kannada","malayalam","gurlez","akhtar","sabba",
        "t-series","t series","zee music","sony music india","tips official",
        "yrf","speed records","desi","qawwali","bhajan","indipop","tollywood",
        "kollywood","sandalwood","mollywood","saregama","eros now","shemaroo",
        "white hill music","geet mp3","jass records","hu hu",
        "karaoke","караоке","реакция","обзор","стрим","полный фильм"
    )
    private val stopPattern=Regex(
        blockedWords.joinToString("|"){Regex.escape(it)}.let{"(?<![\\p{L}\\p{N}])($it)(?![\\p{L}\\p{N}])"},
        RegexOption.IGNORE_CASE
    )

    fun hasBlockedScript(text:String):Boolean{
        for(ch in text){
            val c=ch.code
            if(c in 0x0900..0x0DFF || // Devanagari, Bengali, Gurmukhi, Gujarati, Oriya, Tamil, Telugu, Kannada, Malayalam, Sinhala
                c in 0x0600..0x06FF || // Arabic
                c in 0x0750..0x077F || // Arabic Supplement
                c in 0x08A0..0x08FF || // Arabic Extended-A
                c in 0xFB50..0xFDFF || // Arabic Presentation Forms-A
                c in 0xFE70..0xFEFF || // Arabic Presentation Forms-B
                c in 0x0E00..0x109F || // Thai, Lao, Tibetan, Myanmar
                c in 0x1780..0x17FF || // Khmer
                c in 0x3040..0x30FF || // Hiragana, Katakana
                c in 0x3400..0x4DBF || // CJK Unified Ideographs Extension A
                c in 0x4E00..0x9FFF || // CJK Unified Ideographs
                c in 0xAC00..0xD7AF || // Hangul Syllables
                c in 0xF900..0xFAFF    // CJK Compatibility Ideographs
            )return true
        }
        return false
    }

    fun isBlockedText(text:String):Boolean=
        text.isNotBlank() && (hasBlockedScript(text) || stopPattern.containsMatchIn(text))

    fun isAllowed(entry:Entry):Boolean{
        if(entry.source==Source.Local)return true
        val combined="${entry.title} ${entry.by}"
        return !isBlockedText(combined)
    }

    fun filter(entries:List<Entry>):List<Entry> = entries.filter(::isAllowed)
}
