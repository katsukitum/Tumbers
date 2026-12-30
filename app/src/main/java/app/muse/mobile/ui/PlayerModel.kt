package app.muse.mobile.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.muse.mobile.playback.offlinePath
import app.muse.mobile.playback.media
import app.muse.mobile.playback.entry
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.*
import androidx.media3.session.MediaController
import app.muse.mobile.domain.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import javax.inject.Inject

data class Now(val item:Entry?=null,val playing:Boolean=false,val loading:Boolean=false,
    val position:Long=0,val duration:Long=0,val queue:List<Entry> = emptyList(),val index:Int=0,val speed:Float=1f)
data class Search(val query:String="",val kind:Kind=Kind.Track,val hits:List<Entry> = emptyList(),
    val loading:Boolean=false,val failed:List<String> = emptyList())

@HiltViewModel
class PlayerModel @Inject constructor(
    private val catalog:Catalog,@ApplicationContext private val context:Context
):ViewModel(),Player.Listener {
    private val prefs=context.getSharedPreferences("library",Context.MODE_PRIVATE)
    private fun load(key:String)=runCatching {
        val array=JSONArray(prefs.getString(key,"[]"))
        List(array.length()){i->
            val row=array.getJSONArray(i)
            Entry(row.getString(0),row.getString(1),row.getString(2),
                row.optString(3).ifBlank{null},Source.valueOf(row.getString(4)),seconds=row.optLong(5))
        }
    }.getOrDefault(emptyList())
    private fun store(key:String,data:List<Entry>){
        val out=JSONArray()
        data.forEach{out.put(JSONArray(listOf(it.url,it.title,it.by,it.art.orEmpty(),it.source.name,it.seconds)))}
        prefs.edit().putString(key,out.toString()).apply()
    }
    val lists=MutableStateFlow(prefs.getStringSet("names",emptySet()).orEmpty().sorted())
    fun saveQueue(raw:String){
        val name=raw.trim()
        if(name.isEmpty()||now.value.queue.isEmpty())return
        if(name in lists.value){message.value="Такой плейлист уже есть";return}
        store("list:"+name,now.value.queue)
        lists.value=(lists.value+name).sorted()
        prefs.edit().putStringSet("names",lists.value.toSet()).apply()
    }
    val blocked=MutableStateFlow(prefs.getStringSet("blocked",emptySet()).orEmpty())
    val taste=MutableStateFlow(TasteEngine.fromJson(prefs.getString("taste_profile",null)))
    val wavePreset=MutableStateFlow(TroiPreset.byOrdinal(prefs.getInt("wave_preset",0)))
    val crossfade=MutableStateFlow(prefs.getInt("crossfade",3).coerceIn(0,8))
    val normalize=MutableStateFlow(prefs.getBoolean("normalize",false))
    val autoCacheLikes=MutableStateFlow(prefs.getBoolean("autoCacheLikes",false))
    val searchHistory=MutableStateFlow(
        prefs.getString("search_history","").orEmpty().lines().filter{it.isNotBlank()}.distinct().take(12)
    )
    private var lastListened35Url:String=""
    private var lastCompletedUrl:String=""

    fun setCrossfade(sec:Int){
        val v=sec.coerceIn(0,8)
        crossfade.value=v
        prefs.edit().putInt("crossfade",v).apply()
    }
    fun clearSearchHistory(){
        searchHistory.value=emptyList()
        prefs.edit().remove("search_history").apply()
    }
    private fun pushSearchHistory(term:String){
        val next=(listOf(term)+searchHistory.value.filterNot{it.equals(term,true)}).take(12)
        searchHistory.value=next
        prefs.edit().putString("search_history",next.joinToString("\n")).apply()
    }
    fun selectWavePreset(preset:TroiPreset){
        if(wavePreset.value==preset)return
        wavePreset.value=preset
        prefs.edit().putInt("wave_preset",preset.ordinal).apply()
        picks.value=emptyList()
        discover()
    }
    private fun saveTaste(next:TasteState){
        taste.value=next
        prefs.edit().putString("taste_profile",TasteEngine.toJson(next)).apply()
    }
    fun applyWave(genres:List<String>,artists:List<String>,config:WaveConfig=taste.value.waveConfig){
        saveTaste(TasteEngine.applyOnboarding(taste.value,genres,artists,config))
        picks.value=emptyList()
        discover()
    }
    fun dismissWave(){
        if(!taste.value.onboarded)saveTaste(taste.value.copy(onboarded=true))
    }
    fun hideArtist(artistName:String){
        val key=artistName.trim().lowercase()
        if(key.isBlank())return
        saveTaste(TasteEngine.hideArtist(taste.value,artistName))
        picks.update{list->list.filterNot{it.artistKey()==key}}
        message.value="Артист скрыт из рекомендаций"
        if(now.value.item?.artistKey()==key)next()
    }
    fun downloaded():List<Entry>{
        val pool=(liked.value+history.value+now.value.queue+files.value).distinctBy{it.url}
        return pool.filter{it.source==Source.Local || cached(it.url)}
    }
    val autoWave=MutableStateFlow(prefs.getBoolean("autowave",true))
    fun wave(on:Boolean){
        autoWave.value=on
        prefs.edit().putBoolean("autowave",on).apply()
    }
    fun dislike(e:Entry){
        if(now.value.item?.url!=e.url)return
        blocked.value=blocked.value+e.url
        prefs.edit().putStringSet("blocked",blocked.value).apply()
        val updated=TasteEngine.onSkipOrDislike(taste.value,e)
        saveTaste(updated)
        if(e.artistKey() in updated.hiddenArtists){
            picks.update{list->list.filterNot{it.artistKey()==e.artistKey()}}
        }
        val c=controller?:return
        if(c.mediaItemCount>1)next() else {
            val alternatives=picks.value.filter{it.inChannel(e.seconds>=900) && ContentFilter.isAllowed(it)}
                .filterNot{it.url in blocked.value || it.songKey() in taste.value.rejectedKeys || it.artistKey() in taste.value.hiddenArtists}
            if(alternatives.isEmpty())c.pause() else play(alternatives)
        }
    }
    fun addTo(name:String,e:Entry){
        val key=name.trim()
        if(key.isEmpty())return
        store("list:"+key,(playlist(key)+e).distinctBy{it.url})
        lists.value=(lists.value+key).distinct().sorted()
        prefs.edit().putStringSet("names",lists.value.toSet()).apply()
    }
    fun playlist(name:String)=load("list:"+name)
    val liked=MutableStateFlow(load("liked"))
    val files=MutableStateFlow(load("files"))
    val now=MutableStateFlow(Now())
    val search=MutableStateFlow(Search())
    val message=MutableStateFlow("")
    private var controller:MediaController?=null
    private var ticker:Job?=null
    private var job:Job?=null
    private var warmup:Job?=null
    fun warm(entry:Entry?){
        warmup?.cancel()
        if(entry==null||entry.source==Source.YouTube||cached(entry.url)||entry.kind!=Kind.Track||entry.source==Source.Local)return
        knownLinks.add(entry.url)
        if(knownLinks.size>96)knownLinks.remove(knownLinks.first())
        warmup=viewModelScope.launch(Dispatchers.IO){
            delay(550)
            try{catalog.resolve(entry.url)}catch(_:java.io.IOException){ /* retry on tap */ }
        }
    }
    init {
        viewModelScope.launch { PlaybackReport.error.collect { error->
            if(error!=null)message.value=error
            else if(message.value.contains("обновляем ссылку") || message.value=="Ищем другую версию…")message.value=""
        }}
    }
    val history=MutableStateFlow(load("history"))
    val connected=MutableStateFlow(false)
    val shuffle=MutableStateFlow(false)
    val repeat=MutableStateFlow(Player.REPEAT_MODE_OFF)
    val economy=MutableStateFlow(prefs.getBoolean("economy",false))
    val fade=MutableStateFlow(prefs.getBoolean("fade",false))
    val silence=MutableStateFlow(prefs.getBoolean("silence",false))
    val sponsor=MutableStateFlow(prefs.getBoolean("sponsor",true))
    fun option(key:String,flag:MutableStateFlow<Boolean>){
        flag.value=!flag.value
        prefs.edit().putBoolean(key,flag.value).apply()
    }
    val channel=MutableStateFlow(prefs.getInt("channel",0))
    private var discovery:Job?=null
    fun switchChannel(index:Int){
        if(index==channel.value)return
        channel.value=index
        prefs.edit().putInt("channel",index).apply()
        picks.value=emptyList()
        discover()
        find(search.value.query,Kind.Track)
    }
    val sessionPlayer:Player? get()=controller
    suspend fun artistTracks(e:Entry):List<Entry>{
        val hits=mutableListOf<Entry>()
        val name=Matching.artistOf(e).ifBlank{e.by}
        if(name.isBlank())return emptyList()
        catalog.search(name,Kind.Track).collect{hits+=it.entries}
        return hits.distinctBy{it.url}.filter{it.inChannel(e.seconds>=900) && (it.by.contains(name,true)||it.title.contains(name,true))}
    }
    fun personalWave(candidates:List<Entry>):Boolean{
        val recent=history.value.take(12)
        val profile=taste.value
        val preset=wavePreset.value
        val skips=prefs.getString("skips","").orEmpty().lines().toSet()+profile.rejectedKeys
        val pool=candidates.filter{ContentFilter.isAllowed(it) && it.songKey() !in skips && it.url !in blocked.value}
        val seed=(pool.filter{it in liked.value && it !in recent}.ifEmpty{pool.filterNot{it in recent}}.ifEmpty{pool})
            .sortedByDescending{TasteEngine.score(profile,it)}
            .take(10).randomOrNull()?:return false
        val initial=Radio.select(seed,pool,recent,liked.value,skips,blocked.value,profile,preset).take(4)
        wave(true)
        controller?.repeatMode=Player.REPEAT_MODE_OFF
        controller?.shuffleModeEnabled=false
        play(listOf(seed)+initial)
        if(initial.isEmpty())startWave(seed)
        return true
    }
    fun startWave(e:Entry){
        wave(true)
        val c=controller?:return
        if(c.currentMediaItem?.mediaId!=e.url || e.seconds>=900)return
        c.repeatMode=Player.REPEAT_MODE_OFF
        c.shuffleModeEnabled=false
        if(c.currentMediaItemIndex+1<c.mediaItemCount)c.removeMediaItems(c.currentMediaItemIndex+1,c.mediaItemCount)
        c.play()
        viewModelScope.launch{
            val next=app.muse.mobile.playback.recommendations(catalog,prefs,e,now.value.queue)
            if(controller!==c || c.currentMediaItem?.mediaId!=e.url || c.hasNextMediaItem())return@launch
            if(next.isNotEmpty())c.addMediaItems(next.map{it.media()})
        }
    }

    val transfers=MutableStateFlow<Map<String,Float>>(emptyMap())
    fun cached(id:String)=offlinePath(context.cacheDir,id).isFile
    fun removeCopy(id:String){
        if(offlinePath(context.cacheDir,id).delete())transfers.update{it-id}
    }
    fun cacheFile(id:String,uri:Uri){
        if(uri.scheme!="content" || transfers.value[id]?.let{it<1f}==true)return
        transfers.update{it+(id to 0f)}
        viewModelScope.launch(Dispatchers.IO){
            val target=offlinePath(context.cacheDir,id)
            val temp=java.io.File(target.path+".part")
            try{
                target.parentFile?.mkdirs()
                val cr=context.contentResolver
                require(cr.getType(uri)?.startsWith("audio/")==true)
                val total=cr.openAssetFileDescriptor(uri,"r")?.use{it.length}?:-1L
                requireNotNull(cr.openInputStream(uri)).use{input->
                    temp.outputStream().use{output->
                        val buffer=ByteArray(65536)
                        var done=0L
                        while(true){
                            ensureActive()
                            val n=input.read(buffer)
                            if(n<0)break
                            output.write(buffer,0,n)
                            done+=n
                            if(total>0)transfers.update{it+(id to (done.toFloat()/total).coerceAtMost(.99f))}
                        }
                        check(done>0 && (total<=0 || done==total))
                    }
                }
                val checkAudio=android.media.MediaMetadataRetriever()
                try{
                    checkAudio.setDataSource(temp.absolutePath)
                    check(checkAudio.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
                }finally{checkAudio.release()}
                check(temp.renameTo(target))
                transfers.update{it+(id to 1f)}
                message.value="Копия сохранена для следующего запуска"
            }catch(cancel:CancellationException){throw cancel}
            catch(_:Exception){transfers.update{it-id};message.value="Не удалось сохранить аудиофайл"}
            finally{temp.delete()}
        }
    }
    val picks=MutableStateFlow<List<Entry>>(emptyList())
    val browsing=MutableStateFlow(false)
    private val knownLinks=linkedSetOf<String>()
    private var fading:Job?=null
    fun discover(){
        discovery?.cancel()
        val shows=channel.value==1
        discovery=viewModelScope.launch {
            browsing.value=true
            try {
                val profile=taste.value
                val preset=wavePreset.value
                val queries=if(shows)listOf("подкаст новый выпуск")
                else TroiEngine.patchQueries(preset,profile,liked.value,history.value).shuffled().take(3)
                val collected=java.util.Collections.synchronizedList(mutableListOf<Entry>())
                coroutineScope{
                    queries.map{query->
                        launch{
                            try{
                                withTimeoutOrNull(9000){
                                    catalog.search(query,Kind.Track).collect{batch->
                                        ensureActive()
                                        val clean=ContentFilter.filter(batch.entries).filter{
                                            it.inChannel(shows) &&
                                                it.url !in blocked.value &&
                                                it.songKey() !in profile.rejectedKeys
                                        }
                                        if(clean.isNotEmpty()){
                                            collected.addAll(clean)
                                            val merged=synchronized(collected){collected.toList()}
                                                .distinctBy{it.songKey()}
                                                .sortedByDescending{TasteEngine.score(profile,it)}
                                            picks.value=merged
                                        }
                                    }
                                }
                            }catch(cancel:CancellationException){throw cancel}
                            catch(_:Exception){}
                        }
                    }.joinAll()
                }
            }finally{if(isActive)browsing.value=false}
        }
    }
    fun setFade(value:Boolean){
        fade.value=value
        prefs.edit().putBoolean("fade",value).apply()
    }
    fun quality(low:Boolean){
        val c=controller
        if(c==null || !c.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)){
            message.value="Выбор качества недоступен в этой сессии"
            return
        }
        c.trackSelectionParameters=c.trackSelectionParameters.buildUpon()
            .setForceLowestBitrate(low).setForceHighestSupportedBitrate(!low).build()
        economy.value=low
        prefs.edit().putBoolean("economy",low).apply()
    }
    fun shuffleMode(){controller?.let{it.shuffleModeEnabled=!it.shuffleModeEnabled}}
    fun repeatMode(){controller?.let{it.repeatMode=(it.repeatMode+1)%3}}
    fun previous(){
        val c=controller?:return
        if(c.shuffleModeEnabled && c.hasPreviousMediaItem())c.seekToPreviousMediaItem() else skip(-1)
    }
    fun noteSkip(){
        val n=now.value
        val track=n.item?:return
        if(track.seconds in 65..570 && n.position<12000){
            val skips=(listOf(track.songKey())+prefs.getString("skips","").orEmpty().lines()).distinct().take(40)
            prefs.edit().putString("skips",skips.joinToString("\n")).apply()
            val updated=TasteEngine.onSkipOrDislike(taste.value,track)
            saveTaste(updated)
            if(track.artistKey() in updated.hiddenArtists){
                picks.update{list->list.filterNot{it.artistKey()==track.artistKey()}}
            }
        }
    }
    fun next(){
        noteSkip()
        val c=controller?:return
        if(c.shuffleModeEnabled && c.hasNextMediaItem())c.seekToNextMediaItem() else skip(1)
    }
    fun uiToggle(){
        val c=controller?:return
        if(fading?.isActive==true){fading?.cancel();return}
        if(!fade.value || !c.isPlaying || !c.isCommandAvailable(Player.COMMAND_SET_VOLUME) ||
            !c.isCommandAvailable(Player.COMMAND_GET_VOLUME)){toggle();return}
        val track=c.currentMediaItemIndex
        val initial=c.volume
        fading=viewModelScope.launch {
            try {
                for(i in 11 downTo 0){
                    if(!c.isPlaying || c.currentMediaItemIndex!=track)return@launch
                    c.volume=initial*i/12f
                    delay(20)
                }
                if(c.currentMediaItemIndex==track)c.pause()
            } finally {if(c.isConnected)c.volume=initial}
        }
    }
    private fun keys()=(knownLinks+now.value.queue.map{it.url}+history.value.map{it.url})
        .filter{it.startsWith("https://")}
    fun linkCount()=keys().size
    fun clearLinks(){
        keys().forEach(catalog::invalidate)
        knownLinks.clear()
    }
    fun attach(c:MediaController){
        detach()
        controller=c
        connected.value=c.isConnected
        if(prefs.contains("economy") && c.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS))quality(economy.value)
        c.addListener(this)
        sync(c)
        ticker=viewModelScope.launch {
            while(isActive){
                if(c.isPlaying){
                    val pos=c.currentPosition
                    now.update{it.copy(position=pos)}
                    val cur=now.value
                    val item=cur.item
                    if(item!=null){
                        if(pos>=35_000 && lastListened35Url!=item.url){
                            lastListened35Url=item.url
                            saveTaste(TasteEngine.onListened35s(taste.value,item))
                        }
                        if(cur.duration>30_000 && pos>=(cur.duration*0.8).toLong() && lastCompletedUrl!=item.url){
                            lastCompletedUrl=item.url
                            saveTaste(TasteEngine.onCompleted(taste.value,item))
                        }
                    }
                }
                delay(100)
            }
        }
    }
    fun detach(){connected.value=false;fading?.cancel();ticker?.cancel();controller?.removeListener(this);controller=null}
    private fun sync(p:Player){
        shuffle.value=p.shuffleModeEnabled
        repeat.value=p.repeatMode
        now.value=Now(p.currentMediaItem?.entry(),p.isPlaying,p.playbackState==Player.STATE_BUFFERING,
            p.currentPosition,p.duration.coerceAtLeast(0),List(p.mediaItemCount){p.getMediaItemAt(it).entry()},p.currentMediaItemIndex,p.playbackParameters.speed)
        now.value.item?.let{e->
            if(p.isPlaying && history.value.firstOrNull()?.url!=e.url){
                history.value=(listOf(e)+history.value.filterNot{it.url==e.url}).take(60)
                store("history",history.value)
            }
        }
    }
    override fun onEvents(player:Player,events:Player.Events)=sync(player)
    override fun onPlayerError(error:PlaybackException){
        PlaybackReport.error.value?.let{message.value=it}
    }
    fun find(text:String,kind:Kind=search.value.kind){
        job?.cancel()
        message.value=""
        warmup?.cancel()
        val term=text.trim()
        val local=if(term.isNotBlank()&&kind==Kind.Track)files.value.filter{it.title.contains(term,true)} else emptyList()
        search.value=Search(text,kind,local,term.isNotBlank())
        if(term.isBlank())return
        job=viewModelScope.launch {
            delay(230)
            pushSearchHistory(term)
            saveTaste(TasteEngine.onSearch(taste.value,term))
            // Parallel lyric-phrase lookup via LRCLIB when user enters >= 3 words
            val resolvedTerm=if(kind==Kind.Track && term.split(Regex("\\s+")).size>=3){
                withContext(Dispatchers.IO){findTrackByLyricLine(term)}?:term
            } else term
            catalog.search(when {
                kind!=Kind.Track->resolvedTerm
                channel.value==1->"$resolvedTerm подкаст"
                else->resolvedTerm
            },kind).collect{batch->
                val current=search.value
                val clean=ContentFilter.filter(batch.entries).filter{
                    kind!=Kind.Track || it.inChannel(channel.value==1,term)
                }
                val combined=current.hits.filterNot{it.source==batch.source}+clean
                val ranked=if(kind==Kind.Track)withContext(Dispatchers.Default){Matching.rank(resolvedTerm,combined)} else combined
                val label="Каталог"
                val failures=current.failed.filterNot{it.startsWith("$label · ")}
                search.value=current.copy(hits=ranked,
                    failed=failures+listOfNotNull(batch.error?.let{"$label · $it"}))
            }
            search.update{it.copy(loading=false)}
        }
    }
    fun expand(e:Entry){
        job?.cancel()
        search.value=Search(e.title,loading=true)
        job=viewModelScope.launch{
            try{search.value=Search(e.title,hits=ContentFilter.filter(catalog.expand(e)))}
            catch(x:CancellationException){throw x}
            catch(x:Exception){search.value=Search(e.title,failed=listOf("Каталог · "+x.explain()))}
        }
    }
    fun importFiles(uris:List<Uri>){
        viewModelScope.launch {
            val imported=withContext(Dispatchers.IO){
                val cr=context.contentResolver
                uris.mapNotNull{u->runCatching{
                    cr.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val title=cr.query(u,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
                        if(it.moveToFirst())it.getString(0) else null
                    }
                    var name=title?:"Аудиофайл"
                    var artist="На телефоне"
                    var art:String?=null
                    var length=0L
                    runCatching {
                        val tags=android.media.MediaMetadataRetriever()
                        try{
                            tags.setDataSource(context,u)
                            length=(tags.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0)/1000
                            name=tags.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)?:name
                            artist=tags.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)?:artist
                            tags.embeddedPicture?.takeIf{it.size<=8_000_000}?.let { bytes->
                                val folder=java.io.File(context.filesDir,"covers").apply{mkdirs()}
                                val file=java.io.File(folder,java.util.UUID.nameUUIDFromBytes(bytes).toString()+".jpg")
                                if(!file.exists())file.writeBytes(bytes)
                                art=Uri.fromFile(file).toString()
                            }
                        } finally {tags.release()}
                    }
                    Entry(u.toString(),name,artist,art,Source.Local,seconds=length)
                }.getOrNull()}
            }
            files.value=(imported+files.value).distinctBy{it.url}
            store("files",files.value)
            if(imported.size!=uris.size)message.value="Не удалось открыть часть файлов"
        }
    }
    fun like(e:Entry){
        val adding=liked.value.none{it.url==e.url}
        if(adding){
            prefs.edit().putString("skips",prefs.getString("skips","").orEmpty().lines().filterNot{it==e.songKey()}.joinToString("\n")).apply()
            saveTaste(TasteEngine.onLike(taste.value,e))
        }
        liked.value=if(!adding)liked.value.filterNot{it.url==e.url} else listOf(e)+liked.value
        store("liked",liked.value)
    }
    fun play(list:List<Entry>,index:Int=0){
        if(index !in list.indices)return
        message.value=""
        val c=controller?:run{message.value="Подключаем плеер";return}
        val item=list[index]
        c.setMediaItems(list.map{it.media()},index,item.resumePoint(prefs.getLong("resume:"+item.url,0)))
        c.prepare();c.play()
    }
    fun append(e:Entry){
        val c=controller?:return
        if(c.mediaItemCount==0)play(listOf(e)) else c.addMediaItem(e.media())
    }
    fun toggle(){controller?.apply {
        if(isPlaying)pause() else {
            if(playbackState==Player.STATE_ENDED)seekTo(0)
            if(playbackState==Player.STATE_IDLE)prepare()
            message.value=""; play()
        }
    }}
    fun skip(delta:Int){controller?.apply{
        if(mediaItemCount>0)seekTo((currentMediaItemIndex+mediaItemCount+delta)%mediaItemCount,0)
    }}
    fun jump(i:Int){
        if(i>now.value.index)noteSkip()
        val e=now.value.queue.getOrNull(i)?:return
        controller?.seekTo(i,e.resumePoint(prefs.getLong("resume:"+e.url,0)))
    }
    fun seek(ms:Long){
        val cur=now.value
        val item=cur.item
        // Rewind to chorus (>10s backward) -> +8 positive taste signal
        if(item!=null && cur.position-ms>10_000){
            saveTaste(TasteEngine.onRepeatOrRewind(taste.value,item))
        }
        controller?.seekTo(ms);now.update{it.copy(position=ms)}
    }
}
