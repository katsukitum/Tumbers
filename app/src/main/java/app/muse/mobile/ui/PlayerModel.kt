package app.muse.mobile.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.muse.mobile.playback.offlinePath
import app.muse.mobile.playback.PlaybackGain
import app.muse.mobile.playback.media
import app.muse.mobile.playback.entry
import app.muse.mobile.playback.station
import app.muse.mobile.playback.WaveMemory
import app.muse.mobile.playback.waveInputs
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
    val position:Long=0,val duration:Long=0,val queue:List<Entry> = emptyList(),val index:Int=0,val speed:Float=1f,val buffered:Long=0,val intended:Boolean=playing)
data class Search(val query:String="",val kind:Kind=Kind.Track,val hits:List<Entry> = emptyList(),
    val loading:Boolean=false,val failed:List<String> = emptyList(),val collection:Boolean=false)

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
    val maxCacheMb=MutableStateFlow(prefs.getLong("maxCacheMb",3072L))
    val capsuleEvents=MutableStateFlow(SoundCapsuleEngine.fromJson(prefs.getString("sound_capsule",null)))
    val searchHistory=MutableStateFlow(
        prefs.getString("search_history","").orEmpty().lines().filter{it.isNotBlank()}.distinct().take(12)
    )
    private var lastListened35Url:String=""
    private var lastCompletedUrl:String=""

    fun setMaxCacheMb(mb:Long){
        maxCacheMb.value=mb
        prefs.edit().putLong("maxCacheMb",mb).apply()
        viewModelScope.launch(Dispatchers.IO){
            app.muse.mobile.playback.SmartOfflineManager.enforceLimit(context.cacheDir,mb)
        }
    }
    fun clearOfflineCache(){
        viewModelScope.launch(Dispatchers.IO){
            app.muse.mobile.playback.SmartOfflineManager.clearAll(context.cacheDir)
        }
        message.value="Офлайн-кэш очищен"
    }
    fun startTrackWave(e:Entry){
        val pool=(picks.value+liked.value+history.value).distinctBy{it.url}
        val radio=DailyMixGenerator.trackRadio(e,pool,taste.value,liked.value,history.value.take(12),blocked.value,emptySet())
        val queue=listOf(e)+radio.filterNot{it.url==e.url}
        wave(true)
        play(queue,0)
        startWave(e)
        message.value="Волна по треку: ${e.title}"
    }
    private fun recordCapsule(item:Entry,listenedMs:Long){
        val updated=SoundCapsuleEngine.record(capsuleEvents.value,item,listenedMs)
        capsuleEvents.value=updated
        prefs.edit().putString("sound_capsule",SoundCapsuleEngine.toJson(updated)).apply()
    }

    fun setVolume(gain:Float){
        PlaybackGain.level.value=gain.coerceIn(0f,1f)
        prefs.edit().putFloat("playerGain",PlaybackGain.level.value).apply()
    }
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
        cancelWaveRequest()
        waveActive.value=false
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
        cancelWaveRequest()
        waveActive.value=false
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
        pruneWave()
        message.value="Артист скрыт из рекомендаций"
        if(now.value.item?.artistKey()==key)next()
    }
    fun downloaded():List<Entry>{
        val pool=(liked.value+history.value+now.value.queue+files.value).distinctBy{it.url}
        return pool.filter{it.source==Source.Local || cached(it.url)}
    }
    val autoWave=MutableStateFlow(prefs.getBoolean("autowave",true))
    val repeatWindow=MutableStateFlow(prefs.getInt("wave.window",75))
    val ahead=MutableStateFlow(prefs.getInt("wave.ahead",3))
    fun waveOptions(window:Int,threshold:Int){
        repeatWindow.value=window.coerceIn(1,150)
        ahead.value=threshold.coerceIn(1,6)
        prefs.edit().putInt("wave.window",repeatWindow.value).putInt("wave.ahead",ahead.value).apply()
    }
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
        if(waveActive.value)pruneWave()
        if(c.hasNextMediaItem()){if(c.shuffleModeEnabled)c.seekToNextMediaItem() else skip(1)} else {
            val alternatives=picks.value.filter{it.inChannel(e.seconds>=900) && ContentFilter.isAllowed(it)}
                .filterNot{it.url in blocked.value || it.songKey() in taste.value.rejectedKeys || it.artistKey() in taste.value.hiddenArtists}
            if(alternatives.isEmpty())c.pause() else if(waveActive.value)playRadio(alternatives.first()) else play(alternatives)
        }
    }
    private fun pruneWave(){
        val c=controller?:return
        for(i in c.mediaItemCount-1 downTo c.currentMediaItemIndex+1){
            val item=c.getMediaItemAt(i)
            val e=item.entry()
            if(item.station.isNotEmpty() && (e.url in blocked.value || e.songKey() in taste.value.rejectedKeys ||
                e.artistKey() in taste.value.hiddenArtists))c.removeMediaItem(i)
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
        cancelWaveRequest()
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
    val waveActive=MutableStateFlow(false)
    val waveWaiting=MutableStateFlow(false)
    private var requestedWave:Job?=null
    private var queueFill:Job?=null
    private var waitingForSession:(()->Unit)?=null
    val previousListen:Pair<Entry,Long>? by lazy{
        val id=prefs.getString("lastTrack",null)
        val time=prefs.getLong("lastTime",0)
        history.value.firstOrNull{it.url==id && time>=5000}?.let{it to time}
    }
    fun resumeListen(entry:Entry,time:Long){
        play(listOf(entry),start=time)
    }
    private fun cancelWaveRequest(){
        requestedWave?.cancel()
        requestedWave=null
        waveWaiting.value=false
    }
    fun requestWave(entries:List<Entry>){
        if(waveWaiting.value){cancelWaveRequest();return}
        waveWaiting.value=true
        requestedWave=viewModelScope.launch{
            try{
                val profile=taste.value
                val preset=wavePreset.value
                val preferDiscovery=preset!=TroiPreset.MY_WAVE || profile.waveConfig.character==WaveCharacter.DISCOVERY
                val observed=now.value.item?.url
                val available=entries.filter{it.url!=observed}
                var sources=picks.value
                if(sources.isEmpty() && (preferDiscovery || available.isEmpty())){
                    if(!browsing.value)discover()
                    sources=withTimeoutOrNull(if(available.isEmpty())12000L else 2800L){
                        combine(picks,browsing){list,loading->list to loading}
                            .first{(list,loading)->list.isNotEmpty() || !loading}.first
                    }.orEmpty()
                }
                val all=(sources+available).distinctBy{it.url}
                val existing=now.value.item?.let{listOf(it)}.orEmpty()
                val initial=withContext(Dispatchers.Default){
                    val inputs=prefs.waveInputs(existing,true)
                    val candidates=if(preferDiscovery && sources.isNotEmpty())sources else all
                    val first=WavePlanner.plan(inputs.copy(search=candidates,
                        favorites=if(preferDiscovery)emptyList() else inputs.favorites),limit=5)
                    first.ifEmpty{WavePlanner.plan(inputs.copy(search=all),limit=5)}
                }
                ensureActive()
                requestedWave=null
                if(initial.isEmpty()){
                    message.value="Нет подходящих треков. Попробуйте другое настроение."
                }else{
                    wave(true)
                    play(initial,fromWave=true)
                }
            }finally{if(isActive)waveWaiting.value=false}
        }
    }
    fun playRadio(e:Entry){
        if(!autoWave.value || e.seconds>=900){play(listOf(e));return}
        play(listOf(e),fromWave=true,station="track")
    }
    fun startWave(e:Entry){
        val c=controller?:return
        if(c.currentMediaItem?.mediaId!=e.url || e.seconds>=900)return
        wave(true)
        c.repeatMode=Player.REPEAT_MODE_OFF
        c.shuffleModeEnabled=false
        waveActive.value=true
        c.play()
        queueFill?.cancel()
        val previousCount=c.mediaItemCount
        val previousIndex=c.currentMediaItemIndex
        queueFill=viewModelScope.launch{
            val next=app.muse.mobile.playback.recommendations(catalog,prefs,e,now.value.queue,personal=false)
            if(controller!==c || c.currentMediaItem?.mediaId!=e.url || c.mediaItemCount!=previousCount ||
                c.currentMediaItemIndex!=previousIndex || !autoWave.value)return@launch
            if(next.isNotEmpty()){
                c.replaceMediaItems(c.currentMediaItemIndex+1,c.mediaItemCount,next.map{it.media(station="track")})
                WaveMemory.remember(prefs,next)
                message.value="Волна по треку · "+e.title
            }else if(c.hasNextMediaItem()){
                message.value="Новых совпадений пока нет. Очередь сохранена."
            }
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
        val preset=wavePreset.value
        val profile=taste.value
        val likes=liked.value.filter{it.source!=Source.Local}
        val recent=history.value.filter{it.source!=Source.Local}
        browsing.value=true
        discovery=viewModelScope.launch {
            try{
                val anchors=(likes+recent).distinctBy{it.artistKey()}.filter{
                    WavePlanner.eligible(it,profile,blocked.value,profile.rejectedKeys)
                }.sortedByDescending{TasteEngine.score(profile,it)}.take(6)
                val seed=if(!shows && preset==TroiPreset.MY_WAVE)anchors.randomOrNull() else null
                val terms=if(shows)listOf("подкаст новый выпуск")
                    else TroiEngine.patchQueries(preset,profile,likes,recent).shuffled().take(if(seed!=null)2 else 3)
                val suggestions=mutableListOf<Entry>()
                val batches=mutableMapOf<Pair<String,Source>,List<Entry>>()
                var serial=0
                suspend fun refresh(){
                    val revision=++serial
                    val rows=batches.values.flatten()
                    val matches=suggestions.toList()
                    val merged=withContext(Dispatchers.Default){
                        val content=(matches+rows).filter{it.inChannel(shows) && ContentFilter.isAllowed(it) &&
                            it.url !in blocked.value && it.artistKey() !in profile.hiddenArtists &&
                            it.songKey() !in profile.rejectedKeys}.distinctBy{it.recording()}
                        if(shows)content else{
                            val p=prefs.waveInputs(emptyList(),true)
                            val chosen=WavePlanner.plan(p.copy(suggestions=listOf(matches),search=content,favorites=emptyList()),limit=16)
                            (chosen+content).distinctBy{it.recording()}
                        }
                    }
                    // Search and related metadata arrive independently. Never publish an older snapshot.
                    if(revision==serial && merged.isNotEmpty())picks.value=merged
                }
                coroutineScope{
                    if(seed!=null)launch{
                        try{
                            val near=withTimeoutOrNull(4500){catalog.related(seed)}.orEmpty()
                            if(near.isNotEmpty()){suggestions.addAll(near);refresh()}
                        }catch(cancel:CancellationException){throw cancel}catch(_:Exception){}
                    }
                    for(term in terms)launch{
                        try{
                            withTimeoutOrNull(9000){
                                catalog.search(term,Kind.Track).collect{batch->
                                    if(batch.entries.isNotEmpty()){
                                        batches[term to batch.source]=batch.entries
                                        refresh()
                                    }
                                }
                            }
                        }catch(cancel:CancellationException){throw cancel}catch(_:Exception){}
                    }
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
        if(n.playing && track.seconds in 65..570 && n.position<12000){
            val skips=(listOf(track.songKey())+prefs.getString("skips","").orEmpty().lines()).distinct().take(40)
            prefs.edit().putString("skips",skips.joinToString("\n")).apply()
            val updated=TasteEngine.onQuickSkip(taste.value,track)
            saveTaste(updated)
            picks.update{list->list.filterNot{it.songKey()==track.songKey()}}
        }
    }
    private var waitingNext:Job?=null
    fun next(){
        val c=controller?:return
        if(waitingNext?.isActive==true)return
        noteSkip()
        when{
            c.shuffleModeEnabled && c.hasNextMediaItem()->c.seekToNextMediaItem()
            !c.hasNextMediaItem() && waveActive.value && autoWave.value && !c.shuffleModeEnabled &&
                c.repeatMode==Player.REPEAT_MODE_OFF && c.isPlaying->{
                val item=c.currentMediaItem?.mediaId?:return
                val index=c.currentMediaItemIndex
                message.value="Подбираем следующий трек…"
                waitingNext=viewModelScope.launch{
                    withTimeoutOrNull(9000){
                        now.first{it.index!=index || it.item?.url!=item || it.queue.size>index+1 || !it.intended}
                    }
                    if(message.value=="Подбираем следующий трек…")message.value=""
                    if(controller!==c || c.currentMediaItem?.mediaId!=item || c.currentMediaItemIndex!=index || !c.playWhenReady)return@launch
                    if(c.hasNextMediaItem())c.seekToNextMediaItem()
                    else message.value="Новых треков пока нет. Обновите волну."
                }
            }
            else->skip(1)
        }
    }
    fun uiToggle(){
        val c=controller?:return
        if(fading?.isActive==true){fading?.cancel();return}
        if(!fade.value || !c.isPlaying || !c.isCommandAvailable(Player.COMMAND_SET_VOLUME) ||
            !c.isCommandAvailable(Player.COMMAND_GET_VOLUME)){toggle();return}
        val track=c.currentMediaItemIndex

        fading=viewModelScope.launch {
            try {
                for(i in 11 downTo 0){
                    if(!c.isPlaying || c.currentMediaItemIndex!=track)return@launch
                    PlaybackGain.pause=i/12f
                    delay(20)
                }
                if(c.currentMediaItemIndex==track)c.pause()
            } finally {PlaybackGain.pause=1f}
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
        waveActive.value=!c.currentMediaItem?.station.isNullOrEmpty()
        waitingForSession?.let{waitingForSession=null;it()}
        ticker=viewModelScope.launch {
            while(isActive){
                if(c.isPlaying || c.playbackState==Player.STATE_BUFFERING){
                    val pos=c.currentPosition
                    now.update{it.copy(position=pos,buffered=c.bufferedPosition.coerceAtLeast(0))}
                    val cur=now.value
                    val item=cur.item
                    if(item!=null){
                        if(pos>=35_000 && lastListened35Url!=item.url){
                            lastListened35Url=item.url
                            saveTaste(TasteEngine.onListened35s(taste.value,item))
                            recordCapsule(item,cur.duration.takeIf{it>0}?:pos)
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
    fun detach(){waitingNext?.cancel();connected.value=false;fading?.cancel();ticker?.cancel();controller?.removeListener(this);controller=null}
    private fun sync(p:Player,rebuild:Boolean=true){
        val queue=if(rebuild || now.value.queue.size!=p.mediaItemCount)List(p.mediaItemCount){p.getMediaItemAt(it).entry()} else now.value.queue
        shuffle.value=p.shuffleModeEnabled
        repeat.value=p.repeatMode
        now.value=Now(p.currentMediaItem?.entry(),p.isPlaying,p.playbackState==Player.STATE_BUFFERING,
            p.currentPosition,p.duration.coerceAtLeast(0),queue,p.currentMediaItemIndex,p.playbackParameters.speed,p.bufferedPosition.coerceAtLeast(0),p.playWhenReady && p.playbackState!=Player.STATE_ENDED && p.playerError==null)
        now.value.item?.let{e->
            if(p.isPlaying && history.value.firstOrNull()?.url!=e.url){
                history.value=(listOf(e)+history.value.filterNot{it.url==e.url}).take(60)
                store("history",history.value)
            }
        }
    }
    override fun onEvents(player:Player,events:Player.Events)=sync(player,events.contains(Player.EVENT_TIMELINE_CHANGED))

    fun find(text:String,kind:Kind=search.value.kind){
        job?.cancel()
        message.value=""
        warmup?.cancel()
        val term=text.trim()
        val local=if(term.isNotBlank()&&kind==Kind.Track)files.value.filter{it.title.contains(term,true)||it.by.contains(term,true)} else emptyList()
        search.value=Search(text,kind,local,term.isNotBlank())
        if(term.isBlank())return
        job=viewModelScope.launch {
            delay(230)
            pushSearchHistory(term)
            saveTaste(TasteEngine.onSearch(taste.value,term))
            val podcasts=channel.value==1
            val lookup=if(kind==Kind.Track && !podcasts && term.split(Regex("\\s+")).size>=3)
                async(Dispatchers.IO){findTrackByLyricLine(term)} else null
            val bySource=mutableMapOf<Source,List<Entry>>()
            val failed=mutableSetOf<Source>()
            suspend fun loadTerm(q:String){
                catalog.search(q,kind).collect{batch->
                    ensureActive()
                    if(batch.error==null)failed.remove(batch.source) else failed.add(batch.source)
                    val matches=withContext(Dispatchers.Default){
                        ContentFilter.filter(batch.entries).filter{kind!=Kind.Track || it.inChannel(podcasts,term)}
                    }
                    bySource[batch.source]=matches
                    val ranked=withContext(Dispatchers.Default){
                        val rows=local+bySource.values.flatten()
                        if(kind!=Kind.Track)rows.distinctBy{it.url} else Matching.rank(q,rows).distinctBy{it.songKey()}
                    }
                    search.value=Search(text,kind,ranked,true,if(failed.isEmpty())emptyList() else listOf("Каталог"))
                }
            }
            try{
                loadTerm(if(podcasts && kind==Kind.Track)"$term подкаст" else term)
                if(search.value.hits.isEmpty())lookup?.await()?.takeIf{it!=term}?.let{loadTerm(it)}
            }catch(cancel:CancellationException){throw cancel}
            catch(_:Exception){search.update{it.copy(failed=listOf("Каталог"))}}
            finally{
                lookup?.cancel()
                if(isActive)search.update{it.copy(loading=false)}
            }
        }
    }
    fun expand(e:Entry){
        job?.cancel()
        search.value=Search(e.title,loading=true)
        job=viewModelScope.launch{
            try{search.value=Search(e.title,hits=ContentFilter.filter(catalog.expand(e)),collection=true)}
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
            if(e.url in blocked.value){
                blocked.value=blocked.value-e.url
                prefs.edit().putStringSet("blocked",blocked.value).apply()
            }
            saveTaste(TasteEngine.onLike(taste.value,e))
            if(autoCacheLikes.value && e.source==Source.Local && !cached(e.url))cacheFile(e.url,Uri.parse(e.url))
        }
        liked.value=if(!adding)liked.value.filterNot{it.url==e.url} else listOf(e)+liked.value
        store("liked",liked.value)
    }
    fun play(list:List<Entry>,index:Int=0,start:Long?=null,fromWave:Boolean=false,station:String=if(fromWave)"personal" else ""){
        if(index !in list.indices)return
        message.value=""
        cancelWaveRequest()
        queueFill?.cancel()
        waitingNext?.cancel()
        val c=controller?:run{
            waitingForSession={play(list,index,start,fromWave,station)}
            message.value="Подключаем плеер"
            return
        }
        waveActive.value=fromWave
        PlaybackReport.error.value=null
        val item=list[index]
        if(fromWave){
            c.repeatMode=Player.REPEAT_MODE_OFF
            c.shuffleModeEnabled=false
            WaveMemory.remember(prefs,list)
        }
        c.setMediaItems(list.map{it.media(station=station)},index,start?:item.resumePoint(prefs.getLong("resume:"+item.url,0)))
        c.prepare();c.play()
    }
    fun playNext(e:Entry){
        val c=controller?:return
        if(c.mediaItemCount==0){play(listOf(e));return}
        c.addMediaItem(c.currentMediaItemIndex+1,e.media())
        if(c.shuffleModeEnabled)c.shuffleModeEnabled=false
        message.value="Дальше · "+e.title
    }
    fun moveNext(index:Int){
        val c=controller?:return
        if(index<=c.currentMediaItemIndex || index>=c.mediaItemCount)return
        if(c.shuffleModeEnabled)c.shuffleModeEnabled=false
        c.moveMediaItem(index,c.currentMediaItemIndex+1)
    }
    fun removeQueued(index:Int){
        val c=controller?:return
        if(index in 0 until c.mediaItemCount && index!=c.currentMediaItemIndex)c.removeMediaItem(index)
    }
    fun retryPlayback(){
        PlaybackReport.error.value=null
        controller?.apply{prepare();play()}
    }
    fun append(e:Entry){
        val c=controller?:return
        if(c.mediaItemCount==0)play(listOf(e)) else c.addMediaItem(e.media())
    }
    fun toggle(){controller?.apply {
        if(playWhenReady && (isPlaying || playbackState==Player.STATE_BUFFERING || PlaybackReport.recovering.value))pause() else {
            if(playbackState==Player.STATE_ENDED)seekTo(0)
            if(playbackState==Player.STATE_IDLE)prepare()
            message.value=""; play()
        }
    }}
    fun skip(delta:Int){controller?.apply{
        if(mediaItemCount>0){
            seekTo((currentMediaItemIndex+mediaItemCount+delta)%mediaItemCount,0)
            if(playbackState==Player.STATE_IDLE){prepare();play()}
        }
    }}
    fun jump(i:Int){
        if(i>now.value.index)noteSkip()
        val e=now.value.queue.getOrNull(i)?:return
        controller?.apply{seekTo(i,e.resumePoint(prefs.getLong("resume:"+e.url,0)));if(playbackState==Player.STATE_IDLE)prepare();play()}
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
