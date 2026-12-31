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

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import kotlinx.coroutines.flow.first
import androidx.compose.ui.text.style.TextAlign

private fun Modifier.sweepLine(lines:Lines,index:Int,clock:FloatState,layout:State<TextLayoutResult?>)=
    graphicsLayer{compositingStrategy=CompositingStrategy.Offscreen}.drawWithContent{
        drawContent()
        val result=layout.value?:return@drawWithContent
        val start=lines[index].first
        val length=((lines.getOrNull(index+1)?.first?:start+4500)-start).coerceAtLeast(1)
        val fraction=((clock.floatValue-start)/length).coerceIn(0f,1f)
        val cursor=lines[index].second.length*fraction
        for(i in 0 until result.lineCount){
            val a=result.getLineStart(i)
            val b=result.getLineEnd(i,true)
            val progress=((cursor-a)/(b-a).coerceAtLeast(1)).coerceIn(0f,1f)
            val x=result.getLineLeft(i)+(result.getLineRight(i)-result.getLineLeft(i))*progress
            val top=result.getLineTop(i)
            val bottom=result.getLineBottom(i)
            val fade=12.dp.toPx()
            val dim=Color.White.copy(.45f)
            val brush=Brush.horizontalGradient(listOf(Color.White,dim),x-fade,x+fade)
            if(progress==0f)drawRect(dim,Offset(0f,top),Size(size.width,bottom-top),blendMode=BlendMode.DstIn)
            else if(progress<1f)drawRect(brush,Offset(0f,top),Size(size.width,bottom-top),blendMode=BlendMode.DstIn)
        }
    }

private val stamp=Regex("""\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?]""")

internal fun timedLines(text:String)=text.lineSequence().flatMap{line->
    val words=stamp.replace(line,"").trim()
    stamp.findAll(line).mapNotNull{m->
        val (minute,second,part)=m.destructured
        val minutes=minute.toLongOrNull()?.takeIf{it in 0..9999}?:return@mapNotNull null
        if(words.isEmpty()||second.toInt()>=60)return@mapNotNull null
        (minutes*60000+second.toLong()*1000+part.padEnd(3,'0').toLong()) to words
    }
}.take(5000).sortedBy{it.first}.toList()

typealias Lines=List<Pair<Long,String>>
class SongText(val lines:Lines,val status:String,val pick:()->Unit)

internal fun lineAt(lines:Lines,position:Long):Int =
    lines.binarySearchBy(position){it.first}.let{if(it<0)-it-2 else it}

@Composable
fun rememberSongText(entry:Entry,enabled:Boolean):SongText{
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("lyrics",0)}
    val scope=rememberCoroutineScope()
    var text by remember(entry.url){mutableStateOf(prefs.getString(entry.url,"").orEmpty())}
    var error by remember(entry.url){mutableStateOf(false)}
    var target by rememberSaveable{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            val song=target
            val data=withContext(Dispatchers.IO){
                runCatching{
                    val content=context.contentResolver.openInputStream(uri)?.use{input->val bytes=ByteArray(131073);var n=0;while(n<bytes.size){val count=input.read(bytes,n,bytes.size-n);if(count<=0)break;n+=count};bytes.copyOf(n)}?:return@runCatching null
                    if(content.size>131072)return@runCatching null
                    String(content,Charsets.UTF_8).takeIf{timedLines(it).isNotEmpty()}
                }.getOrNull()
            }
            if(data!=null)prefs.edit().putString(song,data).apply()
            if(song==entry.url){error=data==null;if(data!=null)text=data}
        }
    }
    var status by remember(entry.url){mutableStateOf("")}
    LaunchedEffect(entry.url,text,enabled){
        if(!enabled)return@LaunchedEffect
        if(text.isNotEmpty())return@LaunchedEffect
        status="Ищем текст…"
        val result=withContext(Dispatchers.IO){
            runCatching{onlineLyrics(entry)}.getOrNull()
        }
        if(result!=null)text=result else status="Синхронный текст недоступен"
    }

    val lines=remember(text){timedLines(text)}
    return SongText(lines,if(error)"Нужен файл LRC до 128 КБ" else status){
        target=entry.url
        picker.launch(arrayOf("*/*"))
    }
}

@Composable
fun LyricPreview(lines:Lines,state:State<Now>,clock:FloatState,open:()->Unit){
    val active by remember(lines){derivedStateOf{lineAt(lines,state.value.position)}}
    val fade=remember{Brush.verticalGradient(0f to Color.Transparent,.26f to Color.White,
        .73f to Color.White,1f to Color.Transparent)}
    Box(Modifier.fillMaxWidth().height(68.dp).bounce("Только текст",open)
        .graphicsLayer{compositingStrategy=CompositingStrategy.Offscreen}
        .drawWithContent{drawContent();drawRect(fade,blendMode=BlendMode.DstIn)},contentAlignment=Alignment.Center){
        AnimatedContent(active,transitionSpec={
            val direction=if(targetState>initialState)1 else -1
            (fadeIn(tween(265))+slideInVertically(tween(310)){it*direction/3}) togetherWith
                (fadeOut(tween(185))+slideOutVertically(tween(310)){-it*direction/3})
        },label="verse"){index->
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                for(k in 0..1){
                    val current=k==0
                    val layout=remember(index,k){mutableStateOf<TextLayoutResult?>(null)}
                    Text(lines.getOrNull(index+k)?.second.orEmpty(),Modifier.fillMaxWidth().padding(vertical=3.dp)
                        .then(if(current && index in lines.indices)Modifier.sweepLine(lines,index,clock,layout) else Modifier),
                        onTextLayout={layout.value=it},
                        fontFamily=typeface,fontWeight=if(current)FontWeight.Black else FontWeight.ExtraBold,
                        letterSpacing=(-.5).sp,
                        fontSize=if(current)16.sp else 14.sp,textAlign=TextAlign.Center,maxLines=1,
                        overflow=TextOverflow.Ellipsis,color=Color.White.copy(if(current)1f else .45f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LyricsOnly(e:Entry,song:SongText,state:State<Now>,clock:FloatState,vm:PlayerModel,playing:Boolean,queue:()->Unit,close:()->Unit){
    val context=LocalContext.current
    val accent=LocalAccent.current
    var selectedLines by remember(e.url){mutableStateOf<Set<Int>>(emptySet())}
    Column(Modifier.fillMaxSize().background(Color.Black.copy(.34f)).padding(horizontal=24.dp)){
        PlayerHeader(true,close,queue)
        Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center){
            if(song.lines.isEmpty())Text(song.status,color=Color.White.copy(.65f))
            else key(e.url){
                LyricList(
                    lines=song.lines,
                    state=state,
                    clock=clock,
                    selected=selectedLines,
                    onToggleSelect={idx->
                        selectedLines=when{
                            idx in selectedLines->selectedLines-idx
                            selectedLines.size<4->selectedLines+idx
                            else->selectedLines.drop(1).toSet()+idx
                        }
                    },
                    seek=vm::seek
                )
            }
        }
        if(selectedLines.isNotEmpty()){
            Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally)){
                Text("Отмена",Modifier.clip(CircleShape).background(panel).bounce("Отмена"){selectedLines=emptySet()}
                    .padding(horizontal=16.dp,vertical=10.dp),fontSize=13.sp,color=Color.White)
                Text("Поделиться цитатой (${selectedLines.size})",Modifier.clip(CircleShape).background(mint).bounce("Поделиться цитатой"){
                    val chosen=selectedLines.sorted().mapNotNull{song.lines.getOrNull(it)?.second}
                    if(chosen.isNotEmpty())shareQuoteCard(context,e,chosen,accent.toArgb())
                    selectedLines=emptySet()
                }.padding(horizontal=16.dp,vertical=10.dp),fontSize=13.sp,fontWeight=FontWeight.Black,color=ink)
            }
        } else {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){
                Text("Открыть LRC · Удерживайте строку для цитаты",Modifier.bounce("Выбрать файл LRC",song.pick).padding(10.dp),fontSize=12.sp,color=Color.White.copy(.7f))
            }
        }
        Box(Modifier.fillMaxWidth().height(76.dp),contentAlignment=Alignment.Center){
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.SpaceBetween){
                Clock(state,false)
                Clock(state,true)
            }
            Press(if(playing)"Пауза" else "Воспроизвести",vm::uiToggle,Modifier.size(54.dp).background(Color.White,CircleShape)){
                Morph(playing,Color(0xff121212))
            }
        }
    }
}

private fun clockText(ms:Long)="%02d:%02d".format(ms/60000,ms/1000%60)

@Composable private fun Clock(state:State<Now>,total:Boolean){
    val seconds by remember(total){derivedStateOf{(if(total)state.value.duration else state.value.position)/1000}}
    Text(clockText(seconds*1000),fontFamily=FontFamily.Monospace,color=Color.White.copy(.76f),fontSize=13.sp)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricList(
    lines:Lines,
    state:State<Now>,
    clock:FloatState,
    selected:Set<Int>,
    onToggleSelect:(Int)->Unit,
    seek:(Long)->Unit
){
    val active by remember(lines){derivedStateOf{lineAt(lines,state.value.position)}}
    val list=rememberLazyListState()
    val dragging by list.interactionSource.collectIsDraggedAsState()
    val haptic=LocalHapticFeedback.current
    var manual by remember{mutableStateOf(false)}
    LaunchedEffect(dragging){
        if(dragging)manual=true
        else if(manual){
            snapshotFlow{list.isScrollInProgress}.first{!it}
            delay(3000)
            manual=false
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()){
        val verticalPad=maxOf(140.dp,maxHeight/2-40.dp)
        val scope=rememberCoroutineScope()
        LaunchedEffect(lines,active,manual,dragging,verticalPad){
            if(manual || dragging || selected.isNotEmpty())return@LaunchedEffect
            val index=active.coerceAtLeast(0)
            withFrameNanos{}
            fun item()=list.layoutInfo.visibleItemsInfo.firstOrNull{it.index==index}
            if(item()==null)list.animateScrollToItem(index)
            val row=item()?:return@LaunchedEffect
            val layout=list.layoutInfo
            // Optical centering slightly above geometric center (Apple Music style)
            val targetCenter=(layout.viewportStartOffset+layout.viewportEndOffset)*0.44f
            val delta=row.offset+row.size/2f-targetCenter
            if(abs(delta)>1f)list.animateScrollBy(delta,tween(420,easing=FastOutSlowInEasing))
        }
        LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(vertical=verticalPad)){
            itemsIndexed(lines){i,line->
                val hot=i==active
                val picked=i in selected
                val scale by animateFloatAsState(if(hot)1.03f else .94f,spring(.83f,360f),label="focus")
                val opacity by animateFloatAsState(if(hot || picked)1f else .38f,tween(200),label="light")
                // Unified Onest Black (900) for active line (no mid-word weight split!)
                val lineStyle=TextStyle(
                    fontFamily=typeface,
                    letterSpacing=(-.5).sp,
                    fontSize=if(hot)28.sp else 23.sp,
                    fontWeight=if(hot)FontWeight.Black else FontWeight.ExtraBold,
                    lineHeight=if(hot)38.sp else 32.sp,
                    color=Color.White,
                    shadow=if(hot)Shadow(Color.White.copy(.35f),Offset.Zero,14f) else null
                )
                val layout=remember(line.second){mutableStateOf<TextLayoutResult?>(null)}
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if(picked)mint.copy(.22f) else Color.Transparent)
                        .combinedClickable(
                            onClick={
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if(selected.isNotEmpty())onToggleSelect(i) else seek(line.first)
                            },
                            onLongClick={
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleSelect(i)
                            }
                        )
                        .padding(horizontal=10.dp,vertical=12.dp),
                    verticalAlignment=Alignment.CenterVertically
                ){
                    if(manual||dragging)Text(clockText(line.first),Modifier.padding(end=10.dp),
                        fontFamily=FontFamily.Monospace,fontSize=12.sp,color=Color.White.copy(.85f))
                    Text(
                        line.second,
                        Modifier.weight(1f)
                            .then(if(hot)Modifier.sweepLine(lines,i,clock,layout) else Modifier)
                            .graphicsLayer{scaleX=scale;scaleY=scale;alpha=opacity;transformOrigin=TransformOrigin(0f,.5f)}
                            .then(if(!hot && !manual && !dragging && !picked)Modifier.blur(1.5.dp,BlurredEdgeTreatment.Unbounded) else Modifier),
                        onTextLayout={layout.value=it},
                        style=lineStyle
                    )
                }
            }
        }
        if(manual && active in lines.indices){
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom=10.dp)
                    .clip(CircleShape).background(ObsidianTokens.SurfaceLevel2)
                    .border(1.dp,ObsidianTokens.MicroBorder,CircleShape)
                    .bounce("К текущей строке"){
                        manual=false
                        scope.launch{list.animateScrollToItem(active.coerceAtLeast(0))}
                    }.padding(horizontal=16.dp,vertical=9.dp)
            ){
                Text("К текущей строке",maxLines=1,softWrap=false,fontSize=12.sp,fontWeight=FontWeight.ExtraBold,color=Color.White)
            }
        }
    }
}

private val lyricHttp by lazy{okhttp3.OkHttpClient.Builder().callTimeout(9,java.util.concurrent.TimeUnit.SECONDS).build()}
private fun onlineLyrics(e:Entry):String?{
    val q=Matching.query(e).ifBlank{e.title}.replace(" - "," ")
    val url=okhttp3.HttpUrl.Builder().scheme("https").host("lrclib.net").addPathSegments("api/search")
        .addQueryParameter("q",q).build()
    val request=okhttp3.Request.Builder().url(url).header("User-Agent","Tumbers/5.0 (Android)").build()
    lyricHttp.newCall(request).execute().use{r->
        if(!r.isSuccessful)return null
        val rows=org.json.JSONArray(r.body?.string()?:"[]")
        return (0 until rows.length()).map{rows.getJSONObject(it)}
            .filter{!it.isNull("syncedLyrics") && it.optString("syncedLyrics").isNotBlank()}
            .filter{e.seconds<=0 || abs(it.optLong("duration")-e.seconds)<=10}
            .minByOrNull{abs(it.optLong("duration")-e.seconds)}?.getString("syncedLyrics")
    }
}
