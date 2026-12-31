package app.muse.mobile.ui

import androidx.compose.ui.text.style.TextAlign
import app.muse.mobile.playback.Bass
import app.muse.mobile.playback.Sleep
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

@Composable
private fun Ambient(accent:Color,secondary:Color,dark:Color,flow:FloatState,arrival:State<Color>){
    AdaptiveMeshBackground(accent,secondary,dark,Modifier.fillMaxSize())
}

@Composable
private fun Name(text:String,large:Boolean=false){
    Text(text,maxLines=1,textAlign=TextAlign.Start,style=if(large)title.copy(fontSize=23.sp,fontWeight=FontWeight.Black) else TextStyle(fontFamily=typeface,fontWeight=FontWeight.ExtraBold,fontSize=15.sp,letterSpacing=(-.5).sp),
        modifier=Modifier.fillMaxWidth().graphicsLayer{compositingStrategy=CompositingStrategy.Offscreen}
            .drawWithContent{
                drawContent()
                drawRect(Brush.horizontalGradient(0f to Color.White,.92f to Color.White,1f to Color.Transparent),blendMode=BlendMode.DstIn)
            }.basicMarquee())
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerSheet(now:Now,e:Entry,vm:PlayerModel,state:State<Now>,opening:MutableFloatState,expanded:Boolean,expand:(Boolean)->Unit,liked:Boolean,like:()->Unit){
    val style=LocalStyle.current
    val flow=remember{mutableFloatStateOf(0f)}
    val arrival=remember{mutableStateOf(Color.Transparent)}
    val setAccent=LocalArtColor.current
    val timer by Sleep.deadline.collectAsStateWithLifecycle()
    val repeat by vm.repeat.collectAsStateWithLifecycle()
    val recovering by PlaybackReport.recovering.collectAsStateWithLifecycle()

    val scope=rememberCoroutineScope()
    var colors by remember{mutableStateOf(Tones())}
    val dark by animateColorAsState(colors.dark,tween(1000),label="depth")
    val accent by animateColorAsState(colors.vibrant,tween(1000),label="art")
    val secondary by animateColorAsState(colors.mutedTone,tween(1000),label="shade")
    val glow by animateColorAsState(colors.dominant,tween(1000),label="button glow")
    var sheet by rememberSaveable{mutableStateOf("")}
    val onlyText=sheet=="Текст песни"
    val face by animateFloatAsState(if(onlyText)0f else 1f,tween(235),label="player face")
    val density=LocalDensity.current
    val drag=remember(density){
        AnchoredDraggableState(initialValue=expanded,
            positionalThreshold={distance->distance*.42f},
            velocityThreshold={with(density){110.dp.toPx()}},
            snapAnimationSpec=spring(dampingRatio=.84f,stiffness=360f),
            decayAnimationSpec=exponentialDecay())
    }
    fun settle(open:Boolean){scope.launch{drag.animateTo(open)}}
    LaunchedEffect(drag){
        snapshotFlow{drag.settledValue}.collect{open->expand(open);if(!open)sheet=""}
    }
    BackHandler(expanded){if(sheet.isNotEmpty())sheet="" else settle(false)}
    BoxWithConstraints(Modifier.fillMaxSize()){
        val travel=with(density){(maxHeight-(if(style.nav)144.dp else 74.dp)).toPx().coerceAtLeast(1f)}
        SideEffect{
            drag.updateAnchors(DraggableAnchors{true at 0f;false at travel})
        }
        val progress={1f-(if(drag.offset.isNaN())if(expanded)0f else travel else drag.offset).coerceIn(0f,travel)/travel}
        LaunchedEffect(travel,drag){snapshotFlow{progress()}.collect{opening.floatValue=it}}
        DisposableEffect(Unit){onDispose{opening.floatValue=0f}}
        val showFull by remember(travel){derivedStateOf{progress()>.001f}}
        val showMini by remember(travel){derivedStateOf{progress()<.98f}}
        val clock=timeline(state,e.url,showFull && now.playing)
        val song=rememberSongText(e,showFull && (style.lyrics||onlyText))
        val preview=style.lyrics && song.lines.isNotEmpty() && maxHeight>465.dp
        val roomForNext=maxHeight>=695.dp && !preview && density.fontScale<=1.2f
        val room by animateDpAsState(if(preview)421.dp else 350.dp,tween(320),label="lyric space")
        val stage=minOf((maxWidth-32.dp).coerceAtLeast(0.dp),(maxHeight-room).coerceAtLeast(0.dp))
        val artSize=minOf(maxWidth-(if(style.cover==3)12.dp else 52.dp),(if(style.cover==3 && style.ring==2)minOf(stage+20.dp,(maxHeight-room).coerceAtLeast(0.dp)) else stage)*when{style.ring==2->1f;style.cover !in 1..2->.65f;else->.81f}).coerceAtLeast(0.dp)
        val coverWidth=artSize+72.dp
        val left=(maxWidth-coverWidth)/2
        Box(Modifier.fillMaxWidth().height(if(showFull)maxHeight else 62.dp).graphicsLayer{
            translationY=(1-progress())*travel
            shape=RoundedCornerShape(24.dp*(1-progress()))
            clip=true
        }.anchoredDraggable(drag,Orientation.Vertical,enabled=!onlyText)){
            if(showMini){
                val miniShape=RoundedCornerShape(14.dp)
                val miniTint=lerp(Color(0xff16161c),filterHslColor(accent,0.35f,0.75f,0.18f,0.32f),0.28f)
                val swipeX=remember{Animatable(0f)}
                val miniHaptic=LocalHapticFeedback.current
                Box(Modifier.fillMaxWidth().padding(horizontal=8.dp).height(60.dp).clip(miniShape)
                    .background(miniTint).border(1.dp,ObsidianTokens.MicroBorder,miniShape)
                    .pointerInput(e.url){
                        var total=0f
                        detectHorizontalDragGestures(
                            onDragStart={total=0f},
                            onDragCancel={scope.launch{swipeX.animateTo(0f,spring(dampingRatio=0.82f,stiffness=Spring.StiffnessMediumLow))}},
                            onDragEnd={
                                val threshold=72.dp.toPx()
                                if(total<-threshold){
                                    miniHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.next()
                                }else if(total>threshold){
                                    miniHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.previous()
                                }
                                scope.launch{swipeX.animateTo(0f,spring(dampingRatio=0.82f,stiffness=Spring.StiffnessMediumLow))}
                            }
                        ){change,dragAmount->
                            change.consume()
                            total+=dragAmount
                            scope.launch{swipeX.snapTo((total*0.35f).coerceIn(-48f,48f))}
                        }
                    }){
                    Row(Modifier.fillMaxSize().graphicsLayer{alpha=(1f-2*progress()).coerceIn(0f,1f);translationX=swipeX.value}
                        .bounce("Развернуть"){settle(true)}.padding(start=61.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Name(e.title)
                            Text(if(recovering)"Восстанавливаем звук…" else if(now.loading)"Загрузка…" else e.by,fontSize=12.sp,fontWeight=FontWeight.ExtraBold,color=ObsidianTokens.TextSecondary,maxLines=1)
                        }
                        Press(if(liked)"Убрать лайк" else "Лайк",like){
                            Icon(if(liked)Icons.Default.Favorite else Icons.Default.FavoriteBorder,null,Modifier.size(21.dp),tint=if(liked)mint else Color.White)
                        }
                        Press("Пуск или пауза",vm::uiToggle){
                            Morph(now.intended,Color.White)
                        }
                        Press("Далее",vm::next,Modifier.size(40.dp)){Glyph("next",Color.White)}
                    }
                    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal=10.dp).height(2.dp)){
                        val s=state.value
                        val length=s.duration.takeIf{it>0}?:return@Canvas
                        fun line(time:Long,color:Color)=drawRect(color,size=Size(size.width*(time.toFloat()/length).coerceIn(0f,1f),size.height))
                        line(length,Color.White.copy(.13f))
                        line(s.buffered,Color.White.copy(.22f))
                        line(s.position,Color.White)
                    }
                }
            }
            if(showFull){
                Box(Modifier.fillMaxSize().graphicsLayer{alpha=(progress()*2).coerceIn(0f,1f)}){
                    Ambient(accent,secondary,dark,flow,arrival)
                }
                Column(Modifier.fillMaxSize().graphicsLayer{alpha=face*((progress()-.35f)/.65f).coerceIn(0f,1f)}
                    .padding(horizontal=16.dp).padding(bottom=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    val wave by vm.waveActive.collectAsStateWithLifecycle()
                    PlayerHeader(false,{settle(false)},{sheet="Очередь"},wave)
                    Orbit(stage,now.playing,accent)
                    TrackTitle(e,now.loading,vm,liked,like)
                    Spacer(Modifier.weight(1f))
                    androidx.compose.animation.AnimatedVisibility(visible=preview,enter=fadeIn()+expandVertically(),exit=fadeOut()+shrinkVertically()){
                        LyricPreview(song.lines,state,clock){sheet="Текст песни"}
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal=10.dp)){TrackRail(state,clock,vm::seek)}
                    Row(Modifier.fillMaxWidth().height(68.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
                        Reject(e,vm)
                        Press("Назад",vm::previous){Box(Modifier.scale(1.17f)){Glyph("prev")}}
                        Box(contentAlignment=Alignment.Center){
                            PulsePlay(now.intended,glow,vm::uiToggle)
                            if(now.loading||recovering)CircularProgressIndicator(Modifier.size(54.dp),color=Color.Black.copy(.55f),strokeWidth=2.dp)
                        }
                        Press("Далее",vm::next){Box(Modifier.scale(1.17f)){Glyph("next")}}
                        Press("Повтор",vm::repeatMode){Mode(false,if(repeat==0)Color.White else mint);if(repeat==1)Text("1",fontSize=9.sp,color=mint)}
                    }
                    Spacer(Modifier.weight(.85f))
                    val shuffle by vm.shuffle.collectAsStateWithLifecycle()
                    if(roomForNext){
                        val nextIndex=when{
                            repeat==1->now.index
                            shuffle->vm.sessionPlayer?.nextMediaItemIndex?:-1
                            now.index<now.queue.lastIndex->now.index+1
                            repeat==2->0
                            else->-1
                        }
                        now.queue.getOrNull(nextIndex)?.let{next->NextPeek(next){sheet="Очередь"}}
                    }
                    Row(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.07f))
                        .border(1.dp,Color.White.copy(.08f),RoundedCornerShape(22.dp)),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
                        Press("Текст песни",{sheet="Текст песни"}){ToolIcon("lyrics")}
                        Press("Вид плеера",{sheet="Вид плеера"}){ToolIcon("tune")}
                        if(style.speed)Press("Звук",{sheet="Звук"}){ToolIcon("eq")}
                        Press("Таймер сна",{sheet="Таймер сна"}){ToolIcon("timer",if(timer==0L)Color.White else mint)}
                        Press("Ещё",{sheet="Ещё"}){ToolIcon("more")}
                    }
                }
            }
            if( (artSize>0.dp || !showFull)){
                val visibleSize=artSize.coerceAtLeast(39.dp)
                val start=with(density){39.dp.toPx()/visibleSize.toPx()}
                ArtworkPager(now,flow,arrival,!onlyText && expanded,if(showFull)1f else 0f,Modifier.wrapContentSize(Alignment.TopStart,unbounded=true).size(visibleSize+72.dp,visibleSize).graphicsLayer{
                    val f=progress()
                    alpha=face
                    transformOrigin=TransformOrigin(0f,0f)
                    scaleX=start+(1-start)*f;scaleY=scaleX
                    translationX=(28.dp.toPx()-36.dp.toPx()*start)*(1-f)+left.toPx()*f
                    translationY=11.dp.toPx()+((62.dp+(stage-artSize)/2).toPx()-11.dp.toPx())*f
                },Tones(accent,secondary,dark),{colors=it;setAccent(it.vibrant)},vm::jump){settle(true)}
            }
            androidx.compose.animation.AnimatedVisibility(visible=onlyText && showFull,
                enter=fadeIn(tween(265))+slideInVertically(tween(320)){it/8},
                exit=fadeOut(tween(200))+slideOutVertically(tween(240)){it/10}){
                Box(Modifier.fillMaxSize().clickable(remember{androidx.compose.foundation.interaction.MutableInteractionSource()},null){}){
                    LyricsOnly(e,song,state,clock,vm,now.playing,{sheet="Очередь"}){sheet=""}
                }
            }
        }
    }
    if(sheet.isNotBlank() && !onlyText)PlayerDialog(sheet,e,vm,state){sheet=it}
}

@Composable
private fun NextPeek(entry:Entry,open:()->Unit){
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp).clip(RoundedCornerShape(14.dp))
        .bounce("Смотреть очередь",open).padding(horizontal=6.dp).height(50.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Далее",fontSize=12.sp,color=Color.White.copy(.65f),fontWeight=FontWeight.Bold)
        AnimatedContent(entry,Modifier.weight(1f),label="next",transitionSpec={
            (fadeIn(tween(190))+slideInVertically{it/3}) togetherWith fadeOut(tween(140))
        }){item->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                Cover(item,Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)))
                Text(item.title+"  ·  "+item.by,fontSize=13.sp,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Default.KeyboardArrowRight,null,Modifier.size(20.dp),tint=Color.White.copy(.65f))
    }
}

@Composable fun Heart(liked:Boolean,like:()->Unit,tint:Color){
    val burst=remember{Animatable(1f)}
    LaunchedEffect(liked){if(liked){burst.snapTo(0f);burst.animateTo(1f,tween(450))}}
    Press(if(liked)"Убрать из любимого" else "В любимое",like,Modifier.size(38.dp).border(1.dp,Color.White.copy(.24f),CircleShape)){
        Icon(if(liked)Icons.Default.Favorite else Icons.Default.FavoriteBorder,null,Modifier.graphicsLayer{scaleX=1f+.38f*sin(PI.toFloat()*burst.value);scaleY=scaleX}.drawBehind{
            val f=burst.value
            if(f<1f)repeat(8){i->
                val a=i*PI.toFloat()/4
                drawCircle(tint.copy(1-f),1.6.dp.toPx(),center+Offset(cos(a),sin(a))*size.width*(.34f+.38f*f))
            }
            drawCircle(tint.copy(1f-burst.value),size.width*(.4f+burst.value*.55f),style=Stroke(1.dp.toPx()))},tint=if(liked)tint else Color.White)
    }
}
@Composable fun Mode(random:Boolean,tint:Color){
    Canvas(Modifier.size(23.dp)){
        scale(size.width/24f,pivot=Offset.Zero){
            val pen=Stroke(2f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            repeat(2){i->
                scale(1f,if(random&&i==1)-1f else 1f,pivot=Offset(12f,12f)){
                rotate(if(random)0f else i*180f,pivot=Offset(12f,12f)){
                    drawPath(Path().apply{
                        if(random){
                            moveTo(3f,18f);cubicTo(12f,18f,12f,6f,19f,6f)
                        }else{
                            moveTo(3f,13f);lineTo(3f,10f);quadraticTo(3f,6f,7f,6f)
                        }
                        lineTo(21f,6f);lineTo(18f,3f);moveTo(21f,6f);lineTo(18f,9f)
                    },tint,style=pen)
                }
                }
            }
        }
    }
}
