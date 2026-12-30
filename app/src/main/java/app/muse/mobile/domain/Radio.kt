package app.muse.mobile.domain

fun Entry.songKey()=Matching.query(this).lowercase().ifBlank{url}
fun Entry.artistKey()=Matching.artistOf(this).lowercase()

object Radio {
    fun select(
        seed:Entry,
        hits:List<Entry>,
        recent:List<Entry>,
        likes:List<Entry>,
        skips:Set<String>,
        blocked:Set<String>,
        taste:TasteState=TasteState(),
        preset:TroiPreset=TroiPreset.MY_WAVE
    ):List<Entry> = TroiEngine.runPatch(
        hits,
        TroiContext(
            preset=preset,
            seed=seed,
            taste=taste,
            likes=likes,
            recent=recent,
            blocked=blocked,
            skips=skips,
            limit=8
        )
    )
}
