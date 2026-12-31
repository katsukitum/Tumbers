package app.muse.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import app.muse.mobile.domain.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import kotlin.math.*

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import app.muse.mobile.R

import app.muse.mobile.playback.ToneControl
import androidx.media3.common.C

@Composable
fun TrackTitle(e:Entry,loading:Boolean,vm:PlayerModel,liked:Boolean,like:()->Unit){
    val recovering by PlaybackReport.recovering.collectAsStateWithLifecycle()
    val jobs by vm.transfers.collectAsStateWithLifecycle()
    val progress=jobs[e.url]
    val saved=remember(e.url,progress){vm.cached(e.url)}
    var pending by rememberSaveable{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null && pending.isNotEmpty())vm.cacheFile(pending,uri)
        pending=""
    }
    var prompt by remember(e.url){mutableStateOf(false)}
    if(prompt)androidx.compose.ui.window.Dialog({prompt=false}){
        Column(Modifier.surface(24).padding(22.dp)){
            Text(if(saved)"Удалить копию из кэша?" else "Своя копия для офлайн-прослушивания",style=title)
            Text(e.title,Modifier.padding(vertical=12.dp),color=muted)
            Text(if(saved)"Удалить" else "Выбрать аудиофайл",Modifier.bounce("Подтвердить"){
                prompt=false
                if(saved)vm.removeCopy(e.url) else {pending=e.url;picker.launch(arrayOf("audio/*"))}
            }.padding(vertical=10.dp),color=mint)
            Text("Отмена",Modifier.bounce("Отмена"){prompt=false}.padding(vertical=10.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp).heightIn(min=60.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        AnimatedContent(e,modifier=Modifier.weight(1f),transitionSpec={
            (slideInVertically{it}+fadeIn()) togetherWith (slideOutVertically{-it}+fadeOut())
        },label="title"){track->
            Column{
                Text(track.title,Modifier.basicMarquee(),style=title.copy(fontSize=22.sp),maxLines=1)
                Text(if(recovering)"Восстанавливаем звук…" else if(loading)"Загрузка…" else track.by,fontSize=14.sp,maxLines=1,color=Color(0xffa1a1aa),overflow=TextOverflow.Ellipsis)
            }
        }
        val tint=mint
        if(LocalStyle.current.download)Press(if(saved)"Копия в кэше" else "В кэш",{
            if(progress==null || progress>=1f){
                if(saved || e.source!=Source.Local)prompt=true else vm.cacheFile(e.url,android.net.Uri.parse(e.url))
            }
        },Modifier.size(38.dp).border(1.dp,Color.White.copy(.24f),CircleShape).drawBehind{
            if(progress!=null && progress<1f)drawArc(tint,-90f,360f*progress,false,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round))
        }){
            if(saved)Icon(Icons.Default.Check,null,tint=tint)
            else if(progress==0f)CircularProgressIndicator(Modifier.size(24.dp),color=tint,strokeWidth=2.dp)
            else ToolIcon("save")
        }
        Heart(liked,like,tint)
    }
}

@Composable
fun LookTools(){
    val style=LocalStyle.current
    val save=LocalSave.current
    Text("Обложка",style=title)
    Chips(covers,style.cover){save(style.copy(cover=it))}
    Text("Кольцо",style=title)
    Chips(listOf("Двойное","Тонкое","Выкл."),style.ring){save(style.copy(ring=it))}
    Text("Интенсивность света",style=title)
    Chips(listOf("Минимум","25%","50%","75%","100%"),style.blur){save(style.copy(blur=it))}
}

@Composable
private fun Fader(value:Float,range:ClosedFloatingPointRange<Float>,change:(Float)->Unit){
    Slider(value,change,valueRange=range,colors=SliderDefaults.colors(thumbColor=Color.White,activeTrackColor=Color.White,inactiveTrackColor=Color.White.copy(.16f)))
}

@Composable
fun SoundTools(vm:PlayerModel){
    val player=vm.sessionPlayer?:return
    val preset by ToneControl.selected.collectAsStateWithLifecycle()
    val speedMode by ToneControl.speedPreset.collectAsStateWithLifecycle()
    var speed by remember{mutableFloatStateOf(player.playbackParameters.speed)}
    var failed by remember{mutableStateOf(false)}
    Text("Эквалайзер",style=title)
    Chips(ToneControl.eqPresetLabels,preset){failed=!ToneControl.applyPreset(it)}
    if(failed)Text("Эквалайзер недоступен для текущего аудиовыхода",color=muted)
    Text("Атмосфера и темп",style=title,modifier=Modifier.padding(top=10.dp))
    Chips(listOf("Original","Slowed + Reverb","Speed Up"),speedMode){mode->
        speed=ToneControl.applySpeedMode(mode,player)
    }
    Text("Скорость  ·  %.2f×".format(speed),style=title,modifier=Modifier.padding(top=8.dp))
    Fader(speed,.5f..2f){speed=it;ToneControl.speedPreset.value=0;ToneControl.applyReverb(false);player.setPlaybackSpeed(it)}
    Text("Вернуть 1×",Modifier.bounce("Сбросить скорость"){speed=ToneControl.applySpeedMode(0,player)}.padding(14.dp),color=mint)
}

@Composable
fun MoreTools(e:Entry,vm:PlayerModel,open:(String)->Unit){
    val player=vm.sessionPlayer?:return
    val context=LocalContext.current
    val volume by app.muse.mobile.playback.PlaybackGain.level.collectAsStateWithLifecycle()
    val format=player.currentTracks.groups.firstOrNull{it.type==C.TRACK_TYPE_AUDIO && it.isSelected}?.let{group->
        (0 until group.length).firstOrNull{group.isTrackSelected(it)}?.let(group::getTrackFormat)
    }
    val codec=when(val mime=format?.sampleMimeType){
        "audio/mp4a-latm"->"AAC"
        "audio/mpeg"->"MP3"
        else->mime?.substringAfter('/')?.uppercase()?:"Авто"
    }
    val rate=format?.bitrate?.takeIf{it>0}?.let{" · "+it/1000+" кбит/с"}.orEmpty()
    Column(Modifier.fillMaxWidth().background(Color.White.copy(.065f),RoundedCornerShape(20.dp)).padding(16.dp)){
        Row{Text("Громкость Tumbers",Modifier.weight(1f),fontWeight=FontWeight.Bold);Text((volume*100).roundToInt().toString()+"%")}
        Fader(volume,0f..1f,vm::setVolume)
    }
    Row(Modifier.fillMaxWidth().padding(vertical=18.dp)){
        Text("Качество звука",Modifier.weight(1f),color=muted)
        Text(codec+rate)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround){
        listOf("Плейлист","Моя волна","Поделиться").forEachIndexed{i,name->
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                Press(name,{
                    when(i){
                        0->open("Плейлисты")
                        1->if(e.seconds>=900 || e.source==Source.Local)open("Волна") else {vm.startWave(e);open("")}
                        else->shareTrack(context,e)
                    }
                },Modifier.size(56.dp).border(1.dp,Color.White.copy(.22f),CircleShape)){
                    ToolIcon(listOf("queue","eq","share")[i])
                }
                Text(name,Modifier.padding(vertical=8.dp),fontSize=12.sp)
            }
        }
    }
    fun route(name:String)=when(name){"Об артисте"->"Об артисте";"Настройки волны"->"Волна";"История"->"История";else->"Звук"}
    for(label in (if(LocalStyle.current.speed)listOf("Эквалайзер / Скорость    %.2f×".format(player.playbackParameters.speed)) else emptyList())+listOf("Волна по этому треку","Об артисте","Настройки волны","История")){
        Text(label,Modifier.fillMaxWidth().bounce(label){
            if(label=="Волна по этому треку"){vm.startTrackWave(e);open("")}
            else open(route(label))
        }.padding(vertical=15.dp),fontWeight=FontWeight.ExtraBold)
    }
    Text("Выход звука",Modifier.fillMaxWidth().bounce("Выход звука"){
        val shown=android.os.Build.VERSION.SDK_INT>=34 && runCatching{
            android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher()
        }.getOrDefault(false)
        if(!shown)runCatching{context.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))}
    }.padding(vertical=14.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistTracks(e:Entry,vm:PlayerModel,open:(String)->Unit){
    val songs by produceState<List<Entry>?>(null,e.url){value=vm.artistTracks(e)}
    val artistName=remember(e){Matching.artistOf(e).ifBlank{e.by}}
    Column(Modifier.fillMaxWidth().padding(bottom=16.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
        Cover(e,Modifier.size(118.dp).clip(CircleShape))
        Text(artistName,style=title.copy(fontSize=22.sp,fontWeight=FontWeight.Black))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Box(Modifier.clip(CircleShape).background(mint).bounce("Слушать волну артиста"){
                val list=songs.orEmpty().ifEmpty{listOf(e)}
                vm.wave(true);vm.playRadio(list.first());open("")
            }.padding(horizontal=18.dp,vertical=11.dp)){
                Text("Слушать волну артиста",color=ink,fontWeight=FontWeight.Black,fontSize=13.sp)
            }
            Box(Modifier.clip(CircleShape).background(panel).bounce("Скрыть артиста"){
                vm.hideArtist(artistName);open("")
            }.padding(horizontal=14.dp,vertical=11.dp)){
                Text("Скрыть",color=Color(0xffff6b6b),fontWeight=FontWeight.ExtraBold,fontSize=13.sp)
            }
        }
    }
    if(songs==null){
        Text("Загружаем треки артиста…",color=muted)
        return
    }
    val all=songs.orEmpty()
    val feats=remember(all){all.filter{TasteEngine.extractFeatArtists(it).isNotEmpty()}}
    val popular=remember(all,feats){all.filterNot{it in feats}.ifEmpty{all}.take(10)}
    val similar=remember(all){all.flatMap{TasteEngine.extractFeatArtists(it)}.distinctBy{it.lowercase()}.take(6)}

    Text("Популярные треки",style=title.copy(fontSize=17.sp),modifier=Modifier.padding(top=6.dp,bottom=6.dp))
    if(popular.isEmpty())Text("Других записей нет",color=muted)
    popular.forEachIndexed{i,song->
        Text(song.title,Modifier.fillMaxWidth().bounce(song.title){vm.play(popular,i);open("")}.padding(vertical=11.dp))
    }
    if(feats.isNotEmpty()){
        Text("Фиты и совместные треки",style=title.copy(fontSize=17.sp),modifier=Modifier.padding(top=14.dp,bottom=6.dp))
        feats.take(8).forEachIndexed{i,song->
            Text(song.title,Modifier.fillMaxWidth().bounce(song.title){vm.play(feats,i);open("")}.padding(vertical=10.dp),color=Color.White.copy(.9f))
        }
    }
    if(similar.isNotEmpty()){
        Text("Похожие исполнители",style=title.copy(fontSize=17.sp),modifier=Modifier.padding(top=14.dp,bottom=8.dp))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            similar.forEach{peer->
                Box(Modifier.wrapContentWidth().clip(CircleShape).background(panel).bounce(peer){vm.find(peer,Kind.Track);open("")}.padding(horizontal=14.dp,vertical=9.dp)){
                    Text(peer,maxLines=1,softWrap=false,fontSize=13.sp,color=Color.White)
                }
            }
        }
    }
}
