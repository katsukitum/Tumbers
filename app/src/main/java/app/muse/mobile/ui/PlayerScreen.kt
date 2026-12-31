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
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.style.TextAlign

val mint:Color @Composable get()=LocalAccent.current
val purple:Color @Composable get()=LocalAccent.current
val lime:Color @Composable get()=LocalAccent.current
@OptIn(ExperimentalTextApi::class)
private val onest=FontFamily(
    *listOf(100,200,300,400,500,600,700,800).map{w->
        Font(R.font.onest,FontWeight(w),variationSettings=FontVariation.Settings(FontVariation.weight(800)))
    }.toTypedArray(),
    Font(R.font.onest,FontWeight(900),variationSettings=FontVariation.Settings(FontVariation.weight(900)))
)
val typeface:FontFamily @Composable get()=if(LocalStyle.current.pixel)FontFamily.Monospace else onest
val ink:Color @Composable get()=LocalStyle.current.background
val panel=ObsidianTokens.SurfaceLevel1
val muted=ObsidianTokens.TextSecondary
val tile:Shape @Composable get()=if(LocalStyle.current.pixel)Steps else RoundedCornerShape(LocalStyle.current.corner)
val title:TextStyle @Composable get()=TextStyle(fontFamily=typeface,fontSize=20.sp,letterSpacing=(-.5).sp,fontWeight=FontWeight.Black)
val channels=listOf("Музыка","Подкасты")
val tabs=listOf("Главная","Поиск","Моя музыка","Медиатека","Настройки")
@Composable fun Modifier.surface(radius:Int=18,c:Color=panel):Modifier {
    if(LocalStyle.current.pixel)return clip(Steps).background(c).border(1.dp,mint.copy(.55f),Steps)
    val shape=RoundedCornerShape(if(radius>=30)radius.dp else LocalStyle.current.corner)
    return clip(shape).background(c).border(1.dp,ObsidianTokens.MicroBorder,shape)
}


@Composable
fun Press(label:String, action:()->Unit, modifier:Modifier=Modifier,content:@Composable ()->Unit){
    Box(modifier.clip(CircleShape).bounce(label,action)
        .semantics{contentDescription=label}.size(46.dp),contentAlignment=Alignment.Center){content()}
}

@Composable
fun Glyph(kind:String,color:Color=Color.White){
    Canvas(Modifier.size(24.dp)){
        scale(size.width/24f, pivot=Offset.Zero){
            fun line(x:Float,y:Float,u:Float,v:Float)=drawLine(color,Offset(x,y),Offset(u,v),2f,StrokeCap.Round)
            fun tri(x:Float,dir:Float)=drawPath(Path().apply{
                moveTo(x,4f);lineTo(x+dir*12,12f);lineTo(x,20f);close()
            },color)
            when(kind){
                "play"->tri(7f,1f)
                "pause"->{drawRect(color,Offset(5f,4f),Size(5f,16f));drawRect(color,Offset(14f,4f),Size(5f,16f))}
                "next"->{tri(5f,1f);line(19f,5f,19f,19f)}
                "prev"->{tri(19f,-1f);line(5f,5f,5f,19f)}
                "down"->{line(4f,9f,12f,17f);line(12f,17f,20f,9f)}
                "queue"->for(y in listOf(6f,12f,18f)){line(3f,y,4f,y);line(9f,y,21f,y)}
            }
        }
    }
}

@Composable
fun Dots(modifier:Modifier,tint:Color){
    val phase=rememberInfiniteTransition(label="orbit").animateFloat(0f,2f*PI.toFloat(),
        infiniteRepeatable(tween(11000,easing=LinearEasing)),label="phase")
    Canvas(modifier){
        val u=size.minDimension/44
        val p=phase.value
        for(x in -22..22)for(y in -18..18){
            val r=hypot(x.toFloat(),y*1.35f)
            val band=13+3*sin(atan2(y.toFloat(),x.toFloat())*3+p)
            val f=(1-abs(r-band)/7).coerceIn(0f,1f)
            if(f>.06f)drawCircle(tint.copy(alpha=.22f+.78f*f),u*.45f*f,center+Offset(x*u,y*u))
        }
    }
}


@Composable
fun Rise(i:Int,content:@Composable ()->Unit){
    Column(Modifier.appear(i)){content()}
}

@Composable
fun Equalizer(){
    val mint=mint
    val phase=rememberInfiniteTransition(label="eq").animateFloat(0f,6.283185f,
        infiniteRepeatable(tween(1080,easing=LinearEasing)),label="pulse")
    Canvas(Modifier.size(20.dp)){
        repeat(3){i->
            val h=size.height*(.5f+.30f*sin(phase.value*(i+1)+i*2))
            val x=size.width*(.2f+.3f*i)
            drawLine(mint,Offset(x,center.y-h/2),Offset(x,center.y+h/2),3.dp.toPx(),StrokeCap.Round)
        }
    }
}

@Composable
fun RowTrack(e:Entry,marked:Boolean,select:()->Unit,extra:()->Unit,add:Boolean,playing:Boolean=false,hideArtist:(()->Unit)?=null,upNext:(()->Unit)?=null,radio:(()->Unit)?=null){
    var menu by remember(e.url){mutableStateOf(false)}
    val swipeX=remember(e.url){Animatable(0f)}
    val scope=rememberCoroutineScope()
    val haptic=LocalHapticFeedback.current
    val rowShape=RoundedCornerShape(10.dp)
    Box(Modifier.fillMaxWidth().heightIn(min=64.dp).clip(rowShape)){
        val dx=swipeX.value
        if(abs(dx)>4f){
            Box(
                Modifier.matchParentSize()
                    .background(if(dx>0f) mint.copy(.28f) else Color(0xffff4d6d).copy(.26f))
                    .padding(horizontal=18.dp),
                contentAlignment=if(dx>0f) Alignment.CenterStart else Alignment.CenterEnd
            ){
                Text(if(dx>0f) "Играть следующим" else if(marked) "Убрать лайк" else "В любимое",
                    fontSize=12.sp,fontWeight=FontWeight.Black,color=Color.White)
            }
        }
        Row(
            Modifier.fillMaxWidth().graphicsLayer{translationX=dx}.background(ink)
                .pointerInput(e.url,upNext,extra){
                    var total=0f
                    detectHorizontalDragGestures(
                        onDragStart={total=0f},
                        onDragCancel={scope.launch{swipeX.animateTo(0f,spring(.82f,Spring.StiffnessMediumLow))}},
                        onDragEnd={
                            val threshold=size.width*0.25f
                            if(total>threshold && upNext!=null){
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                upNext()
                            } else if(total<-threshold){
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                extra()
                            }
                            scope.launch{swipeX.animateTo(0f,spring(.82f,Spring.StiffnessMediumLow))}
                        }
                    ){change,dragAmount->
                        change.consume()
                        total+=dragAmount
                        scope.launch{swipeX.snapTo((total*0.5f).coerceIn(-120f,120f))}
                    }
                }
                .padding(vertical=7.dp),
            verticalAlignment=Alignment.CenterVertically
        ){
            Row(Modifier.weight(1f).bounce(e.title,select),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center){
                    Cover(e,Modifier.fillMaxSize())
                    if(playing){
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(.52f)),contentAlignment=Alignment.Center){Equalizer()}
                    }
                }
                Column(Modifier.weight(1f).padding(start=12.dp,end=4.dp)){
                    Text(e.title,fontWeight=FontWeight.ExtraBold,maxLines=1,fontSize=15.sp,color=if(playing)mint else Color.White,overflow=TextOverflow.Ellipsis)
                    Text(e.by.ifBlank{"Tumbers"},Modifier.padding(top=2.dp),maxLines=1,fontSize=13.sp,color=ObsidianTokens.TextSecondary,overflow=TextOverflow.Ellipsis)
                }
            }
            if(e.seconds>0)Text(trackTime(e.seconds),fontSize=12.sp,color=ObsidianTokens.TextTertiary,style=LocalTextStyle.current.copy(fontFeatureSettings="tnum"))
            Press("Действия",{menu=true}){
                Canvas(Modifier.size(26.dp)){repeat(3){drawCircle(Color.White,2.dp.toPx(),Offset(size.width*(.1f+.4f*it),center.y))}}
            }
        }
    }
    if(menu)androidx.compose.ui.window.Dialog({menu=false}){
        Column(Modifier.surface(26).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(e.title,style=title,maxLines=2,overflow=TextOverflow.Ellipsis)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                Text(e.by,color=muted,maxLines=1)
            }
            Text(if(e.kind==Kind.Track)"Слушать" else "Открыть",Modifier.fillMaxWidth().bounce("Открыть"){menu=false;select()}.padding(vertical=10.dp))
            if(e.kind==Kind.Track)Text(if(add)"Добавить в очередь" else if(marked)"Убрать из любимого" else "В любимое",
                Modifier.fillMaxWidth().bounce("Выбрать"){menu=false;extra()}.padding(vertical=10.dp),color=mint)
            if(upNext!=null && e.kind==Kind.Track)Text("Включить следующим",Modifier.fillMaxWidth().bounce("Включить следующим"){
                menu=false;upNext()
            }.padding(vertical=10.dp))
            if(radio!=null && e.kind==Kind.Track && e.seconds<900)Text("Волна по треку",Modifier.fillMaxWidth().bounce("Волна по треку"){
                menu=false;radio()
            }.padding(vertical=10.dp))
            if(hideArtist!=null && e.by.isNotBlank() && e.source!=Source.Local){
                Text("Скрыть артиста навсегда",Modifier.fillMaxWidth().bounce("Скрыть артиста навсегда"){menu=false;hideArtist()}.padding(vertical=10.dp),color=Color(0xffff6b6b))
            }
        }
    }
}

@Composable
fun Chips(labels:List<String>,selected:Int,choose:(Int)->Unit){
    val scroll=rememberScrollState()
    val density=LocalDensity.current
    LaunchedEffect(selected){scroll.animateScrollTo(with(density){(selected*110.dp.value-60f).dp.roundToPx().coerceAtLeast(0)})}
    Row(Modifier.horizontalScroll(scroll).padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        labels.forEachIndexed{i,name->
            val color by animateColorAsState(if(selected==i)Color.White else panel,tween(220),label="filter")
            Box(Modifier.wrapContentWidth().surface(38,color).bounce(name){choose(i)}.padding(horizontal=16.dp,vertical=11.dp),contentAlignment=Alignment.Center){
                Text(name,maxLines=1,softWrap=false,fontSize=14.sp,fontWeight=FontWeight.ExtraBold,color=if(selected==i)ink else Color.White)
            }
        }
    }
}

@Composable
fun Mark(i:Int,color:Color){
    if(LocalStyle.current.pixel){PixelMark(i,color);return}
    val mint=mint
    Canvas(Modifier.size(23.dp)){
        scale(size.width/24f,pivot=Offset.Zero){
            val pen=Stroke(1.55f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(x:Float,y:Float,u:Float,v:Float)=drawLine(color,Offset(x,y),Offset(u,v),1.6f,StrokeCap.Round)
            when(i){
                0->drawPath(Path().apply{moveTo(2f,10f);lineTo(12f,2f);lineTo(22f,10f);lineTo(20f,21f);lineTo(4f,21f);close()},color,style=if(color==mint)Fill else pen)
                1->{drawArc(color,0f,275f,false,Offset(2f,2f),Size(18f,18f),style=pen);line(18f,18f,22f,22f);line(14f,5f,21f,5f);line(14f,9f,18f,9f)}
                2->{line(7f,18f,7f,5f);line(7f,5f,21f,2f);line(21f,2f,21f,16f)
                    for(j in 0..1)drawCircle(color,3f,Offset(4f+14*j,19f-2*j),style=if(color==mint)Fill else pen)}
                3->{line(4f,3f,4f,21f);line(9f,3f,9f,21f);line(14f,3f,20f,21f)}
                4->{drawCircle(color,5f,Offset(12f,7f),style=pen);drawArc(color,180f,180f,false,Offset(2f,15f),Size(20f,15f),style=pen)}
                5->repeat(4){drawRoundRect(color,Offset(2f+11*(it%2),2f+11*(it/2)),Size(9f,9f),CornerRadius(2f))}
                6->{drawCircle(color,3f,Offset(12f,12f),style=pen);drawPath(Path().apply{
                    repeat(6){val a=it*PI/3;val x=12f+10*sin(a).toFloat();val y=12f-10*cos(a).toFloat()
                        if(it==0)moveTo(x,y) else lineTo(x,y)};close()
                },color,style=pen)}
            }
        }
    }
}

@Composable
fun Dock(tab:Int,backdrop:GraphicsLayer,choose:(Int)->Unit){
    val pages=listOf(0,1,3,4)
    val selected=pages.indexOf(if(tab==2)3 else tab).coerceAtLeast(0)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,bottom=12.dp)
        .height(62.dp).shadow(12.dp,CircleShape).clip(CircleShape)
        .border(1.dp,Color.White.copy(.08f),CircleShape)){
        if(android.os.Build.VERSION.SDK_INT>=31){
            Box(Modifier.matchParentSize().graphicsLayer{
                val radius=14.dp.toPx()
                renderEffect=BlurEffect(radius,radius,TileMode.Clamp)
            }.drawBehind{
                translate(-16.dp.toPx(),size.height+12.dp.toPx()-backdrop.size.height){
                    drawLayer(backdrop)
                }
            })
        }
        Box(Modifier.matchParentSize().background(Color(0xff1c1d21).copy(.88f)))
        val step=maxWidth/4
        val pill=minOf(step,64.dp)
        val x by animateDpAsState(step*selected+(step-pill)/2,spring(.82f,Spring.StiffnessMediumLow),label="nav")
        Box(Modifier.align(Alignment.CenterStart).graphicsLayer{translationX=x.toPx()}
            .size(pill,46.dp).background(Color(0xff2c2e33),CircleShape))
        Row(Modifier.fillMaxSize()){
            pages.forEachIndexed{i,page->
                val name=tabs[page]
                Box(Modifier.weight(1f).fillMaxHeight().bounce(name){choose(page)}
                    .semantics{contentDescription=name;this.selected=i==selected},contentAlignment=Alignment.Center){
                    Mark(if(page==4)6 else page,if(selected==i)mint else muted)
                }
            }
        }
    }
}

val LocalArt=staticCompositionLocalOf<ImageBitmap>{error("Artwork missing")}

@Composable
fun TumbersScreen(vm:PlayerModel)=Styled{RootScreen(vm)}

@Composable private fun RootScreen(vm:PlayerModel){
    val style=LocalStyle.current
    val purple=purple
    val state=vm.now.collectAsStateWithLifecycle()
    val now by remember{derivedStateOf{state.value.copy(position=0L,buffered=0L)}}
    val search by vm.search.collectAsStateWithLifecycle()
    val liked by vm.liked.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val filter by vm.channel.collectAsStateWithLifecycle()
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){vm.importFiles(it)}
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var chosen by rememberSaveable{mutableIntStateOf(0)}
    var expanded by rememberSaveable{mutableStateOf(false)}
    val opening=remember{mutableFloatStateOf(0f)}
    val states=List(5){rememberLazyListState()}
    val scope=rememberCoroutineScope()
    fun like(e:Entry){vm.like(e)}
    LaunchedEffect(style.podcasts,style.musicOnly,filter){
        if((!style.podcasts || style.musicOnly) && filter==1)vm.switchChannel(0)
    }
    val filtered=remember(search.hits,filter,search.query,style.musicOnly){
        search.hits.filter{it.source==Source.Local || it.inChannel(filter==1,if(style.musicOnly)"" else search.query)}
    }

    var music by rememberSaveable{mutableIntStateOf(1)}
    var detail by rememberSaveable{mutableStateOf("")}
    val picks by vm.picks.collectAsStateWithLifecycle()
    val taste by vm.taste.collectAsStateWithLifecycle()
    val capsuleEvents by vm.capsuleEvents.collectAsStateWithLifecycle()
    var showWave by rememberSaveable{mutableStateOf(false)}
    var showCapsule by rememberSaveable{mutableStateOf(false)}
    val collection=remember(history,liked,files,now.queue){(history+liked+files+now.queue).distinctBy{it.url}}
    val blocked by vm.blocked.collectAsStateWithLifecycle()
    val all=remember(collection,picks,blocked){(collection+picks).distinctBy{it.url}.filterNot{it.url in blocked}}
    val vmContext=LocalContext.current
    val albums by produceState<Map<String,List<Entry>>>(emptyMap(),files){
        val context=vmContext
        value=withContext(Dispatchers.IO){
            files.mapNotNull{e->
                runCatching{
                    val tags=android.media.MediaMetadataRetriever()
                    try{
                        tags.setDataSource(context,android.net.Uri.parse(e.url))
                        tags.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let{it to e}
                    }finally{tags.release()}
                }.getOrNull()
            }.groupBy({it.first},{it.second})
        }
    }
    val groups=when(music){
        0->remember(lists,liked){mapOf("Любимое" to liked)+lists.associateWith(vm::playlist)}
        2->albums
        else->remember(all){all.filter{it.by.isNotBlank()}.groupBy{it.by}}
    }
    val library=when(chosen){0->liked;1->history;2->now.queue;3->vm.downloaded();else->files}
    fun go(i:Int){
        if(i==tab)scope.launch{states[i].animateScrollToItem(0)}
        detail="";tab=i
    }
    fun browse(text:String){
        go(1);vm.find(text,Kind.Track);scope.launch{states[1].scrollToItem(0)}
    }
    fun importMusic(){pick.launch(arrayOf("audio/*"));chosen=4;go(3)}
    LaunchedEffect(tab,filtered.firstOrNull()?.url){vm.warm(if(tab==1)filtered.firstOrNull() else null)}
    LaunchedEffect(Unit){if(vm.picks.value.isEmpty())vm.discover()}
    BackHandler(!expanded && tab!=0){
        when{detail.isNotEmpty()->detail="";tab==1&&search.query.isNotEmpty()->vm.find("");else->go(0)}
    }
    CompositionLocalProvider(LocalContentColor provides Color.White,LocalArt provides ImageBitmap.imageResource(R.drawable.collection),
        LocalTextStyle provides TextStyle(fontFamily=typeface,fontSize=16.sp,letterSpacing=(-.5).sp,fontWeight=FontWeight.SemiBold)){
        Box(Modifier.fillMaxSize().background(ink).navigationBarsPadding().safeDrawingPadding()){
            if(tab==0)HomeWash(mint)
            val backdrop=rememberGraphicsLayer()
            val capture=if(android.os.Build.VERSION.SDK_INT>=31)Modifier.fillMaxSize().drawWithContent{
                backdrop.record{this@drawWithContent.drawContent()}
                drawLayer(backdrop)
            } else Modifier.fillMaxSize()
            AnimatedContent(tab,modifier=capture,transitionSpec={fadeIn(tween(230)) togetherWith fadeOut(tween(150))},label="tab"){screen->
                val itemsOnScreen=when(screen){
                    1->filtered
                    2->if(detail.isNotEmpty())groups[detail].orEmpty() else if(music==1)collection.ifEmpty{picks.filterNot{it.url in blocked}} else emptyList()
                    3->library
                    else->emptyList()
                }
                LazyColumn(Modifier.fillMaxSize(),state=states[screen],contentPadding=PaddingValues(18.dp,14.dp,18.dp,if(now.item==null)110.dp else 180.dp)){
                    item{
                        if(screen==0)HomeHeading({browse("")},{go(4)},{go(2)},states[0],style.reveal)
                        else Box(Modifier.fillMaxWidth().then(if(screen==0)Modifier.headerMotion(states[0],style.reveal) else Modifier).padding(bottom=18.dp),contentAlignment=Alignment.Center){
                            Press("Разделы",{if(detail.isNotEmpty())detail="" else go(if(screen==0)2 else 0)},Modifier.align(Alignment.CenterStart)){
                                Mark(5,muted)
                            }
                            Text(buildAnnotatedString{
                                if(screen==2){
                                    append("Моя ")
                                    withStyle(SpanStyle(brush=Brush.horizontalGradient(listOf(Color(0xff9ec8ea),purple)))){append("музыка")}
                                }else append(if(screen==0)"Обзор" else tabs[screen])
                            },style=title.copy(fontSize=25.sp,fontWeight=FontWeight.ExtraBold))
                            Press(if(screen==3)"Добавить" else "Настройки",{if(screen==3)importMusic() else go(if(screen==4)0 else 4)},Modifier.align(Alignment.CenterEnd)){
                                if(screen==3)Icon(Icons.Default.Add,null) else Mark(6,muted)
                            }
                        }
                    }
                    if(!style.nav)item("navigation"){Chips(listOf("Главная","Поиск","Медиатека","Настройки"),listOf(0,1,3,4).indexOf(screen)){go(listOf(0,1,3,4)[it])}}
                    if(screen==0 && style.podcasts && !style.musicOnly)item("channels"){ChannelTabs(filter,vm::switchChannel)}
                    when(screen){
                        0->home(vm,all.filter{it.inChannel(filter==1)},picks.filterNot{it.url in blocked},history.filter{it.inChannel(filter==1)},states[0],style,::browse,::importMusic,{showWave=true},filter==1)
                        4->item{Rise(0){Column{Settings(vm)}}}
                        else->{
                            item{
                                if(screen==2 || screen==3){
                                    Row(Modifier.fillMaxWidth().padding(bottom=6.dp),horizontalArrangement=Arrangement.spacedBy(20.dp)){
                                        listOf("Коллекция","Моя музыка").forEachIndexed{i,name->
                                            val page=3-i
                                            Text(name,Modifier.bounce(name){go(page)}.padding(vertical=10.dp),
                                                fontWeight=FontWeight.Bold,color=if(screen==page)mint else muted)
                                        }
                                    }
                                }
                                when(screen){
                                    1->SearchPane(vm,search,filter,itemsOnScreen.isEmpty()){vm.switchChannel(it)}
                                    2->{
                                        Chips(listOf("Плейлисты","Треки","Альбомы","Артисты"),music){music=it;detail=""}
                                        if(music==1 && collection.isEmpty() && picks.isNotEmpty())Text("Рекомендации",color=muted,fontSize=13.sp)
                                        if(detail.isNotEmpty())Text("‹  "+detail,Modifier.bounce("Назад"){detail=""}.padding(vertical=14.dp),style=title)
                                        Spacer(Modifier.height(12.dp))
                                    }
                                    else->{
                                        Row(
                                            Modifier.fillMaxWidth().padding(bottom=10.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(ObsidianTokens.SurfaceLevel1)
                                                .border(1.dp,ObsidianTokens.MicroBorder,RoundedCornerShape(14.dp))
                                                .bounce("Ваша капсула звука"){showCapsule=true}
                                                .padding(horizontal=16.dp,vertical=14.dp),
                                            verticalAlignment=Alignment.CenterVertically
                                        ){
                                            Column(Modifier.weight(1f)){
                                                Text("Ваша капсула звука",style=title.copy(fontSize=16.sp))
                                                Text("Итоги недели и месяца · 100% локально",fontSize=12.sp,color=ObsidianTokens.TextSecondary)
                                            }
                                            Text("Открыть",color=mint,fontSize=13.sp,fontWeight=FontWeight.Black)
                                        }
                                        Chips(listOf("Любимое","История","Очередь","Скачанное","Файлы"),chosen){chosen=it}
                                    }
                                }
                            }
                            if(screen==2 && music!=1 && detail.isEmpty()){
                                if(groups.isEmpty())item{
                                    Text(if(music==2)"Добавьте файлы с названием альбома в тегах" else "Найдите любимых исполнителей",color=muted)
                                    Text(if(music==2)"Добавить файлы" else "Открыть поиск",Modifier.bounce("Открыть"){if(music==2)importMusic() else browse("")}.padding(vertical=18.dp),color=mint)
                                }
                                itemsIndexed(groups.keys.chunked(2)){row,pair->
                                    Rise(row){
                                        Row(Modifier.fillMaxWidth().padding(bottom=24.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)){
                                            pair.forEach{name->
                                                Column(Modifier.weight(1f).bounce(name){detail=name;scope.launch{states[2].scrollToItem(0)}},horizontalAlignment=Alignment.CenterHorizontally){
                                                    Cover(groups[name]?.firstOrNull(),Modifier.fillMaxWidth().aspectRatio(1f).clip(if(music==3)CircleShape else tile))
                                                    Text(name,Modifier.padding(top=10.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                                                }
                                            }
                                            if(pair.size==1)Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }else if(screen!=1 && itemsOnScreen.isEmpty())item{
                                Text(when{
                                    screen==2 && music==0->"Сохраните очередь как плейлист в плеере."
                                    screen==2->"Здесь появятся любимые, добавленные и прослушанные треки."
                                    else->listOf("Нажмите на сердце в плеере.","Здесь появятся прослушанные треки.","Добавьте треки через меню поиска.","Сохранённые офлайн-треки и локальные файлы появятся здесь.","Нажмите + вверху, чтобы выбрать музыку.")[chosen.coerceIn(0,4)]
                                },color=muted,modifier=Modifier.padding(vertical=22.dp))
                            }
                            itemsIndexed(itemsOnScreen){i,e->
                                Rise(i){
                                    RowTrack(e,liked.any{it.url==e.url},{
                                        when{
                                            e.kind!=Kind.Track->vm.expand(e)
                                            screen==3&&chosen==2->vm.jump(i)
                                            screen==1 && !search.collection && vm.autoWave.value && filter==0 && e.source!=Source.Local && e.seconds<900->vm.playRadio(e)
                                            else->vm.play(itemsOnScreen,i)
                                        }
                                    },{if(screen==1)vm.append(e)else like(e)},screen==1,now.playing&&now.item?.url==e.url,{vm.hideArtist(Matching.artistOf(e).ifBlank{e.by})},{vm.playNext(e)},{vm.wave(true);vm.playRadio(e)})
                                }
                            }
                        }
                    }
                }
                if(screen==2&&itemsOnScreen.isNotEmpty()){
                    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomEnd){
                        Column(Modifier.padding(end=16.dp,bottom=if(now.item==null)94.dp else 166.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                            Press("Слушать",{vm.play(itemsOnScreen)},Modifier.size(62.dp).background(panel.copy(.92f),CircleShape)){Glyph("play")}
                            Press("Перемешать",{vm.play(itemsOnScreen.shuffled())},Modifier.size(62.dp).background(panel.copy(.92f),CircleShape)){Mode(true,Color.White)}
                        }
                    }
                }
            }
            if(style.nav)Box(Modifier.align(Alignment.BottomCenter).graphicsLayer{translationY=100.dp.toPx()*opening.floatValue}){Dock(tab,backdrop,::go)}
            now.item?.let{e->PlayerSheet(now,e,vm,state,opening,expanded,{expanded=it},liked.any{it.url==e.url}){like(e)}}
            PlaybackNotice(vm)
            LaunchedEffect(message){if(message.isNotBlank()){delay(3200);if(vm.message.value==message)vm.message.value=""}}
            if(message.isNotEmpty())Text(message.replace(Regex("(?i)youtube|soundcloud|(?<![a-zа-я0-9])(yt|sc)(?![a-zа-я0-9])"),"каталог")+"  ×",fontSize=13.sp,color=ink,modifier=Modifier.align(Alignment.TopCenter)
                .background(mint,tile).clickable{vm.message.value=""}.padding(14.dp))
            if(showWave || (!taste.onboarded && liked.isEmpty() && history.isEmpty())){
                WaveSheet(
                    initial=taste,vm=vm,
                    onApply={g,a,cfg->showWave=false;vm.applyWave(g,a,cfg)},
                    onDismiss={showWave=false;vm.dismissWave()}
                )
            }
            if(showCapsule){
                SoundCapsuleSheet(capsuleEvents){showCapsule=false}
            }
        }
    }
}

