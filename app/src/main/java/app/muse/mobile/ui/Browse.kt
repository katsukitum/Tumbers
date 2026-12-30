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

@Composable
fun Art(index:Int,modifier:Modifier){
    val art=LocalArt.current
    Canvas(modifier){
        val w=art.width/2
        val h=art.height/2
        drawImage(art,IntOffset(index%2*w+3,index/2*h+3),IntSize(w-6,h-6),
            dstSize=IntSize(size.width.roundToInt(),size.height.roundToInt()),filterQuality=FilterQuality.Medium)
    }
}

@Composable
fun Cover(e:Entry?,modifier:Modifier){
    Box(modifier){
        Art(if(e==null)3 else e.url.hashCode().mod(2),Modifier.fillMaxSize())
        if(e?.art!=null)AsyncImage(e.art,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
    }
}

@Composable
private fun SearchBar(value:String,change:((String)->Unit)?,open:()->Unit){
    Row(Modifier.fillMaxWidth().surface(36).height(47.dp)
        .then(if(change==null)Modifier.bounce("Поиск",open) else Modifier).padding(horizontal=16.dp),
        horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        Icon(Icons.Default.Search,null,Modifier.size(20.dp),tint=muted)
        Spacer(Modifier.width(6.dp))
        if(change==null)Text("Поиск музыки",color=muted,fontSize=15.sp)
        else{
            BasicTextField(value,change,singleLine=true,modifier=Modifier.weight(1f),
                textStyle=TextStyle(color=Color.White,fontFamily=typeface,fontSize=16.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=(-.5).sp),cursorBrush=SolidColor(mint),
                decorationBox={field->Box{if(value.isEmpty())Text("Трек, артист или строчка из песни",color=muted,maxLines=1);field()}})
            if(value.isNotEmpty())Press("Очистить",{change("")}){Icon(Icons.Default.Close,null)}
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchPane(vm:PlayerModel,s:Search,filter:Int,empty:Boolean,select:(Int)->Unit){
    val recentSearches by vm.searchHistory.collectAsStateWithLifecycle()
    SearchBar(s.query,{vm.find(it.take(160))}){}
    if(LocalStyle.current.podcasts && !LocalStyle.current.musicOnly)Chips(channels,filter,select)
    if(s.query.isBlank()){
        if(recentSearches.isNotEmpty()){
            Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
                Text("История поиска",style=title.copy(fontSize=16.sp),modifier=Modifier.weight(1f))
                Text("Очистить",Modifier.bounce("Очистить историю"){vm.clearSearchHistory()}.padding(horizontal=8.dp,vertical=4.dp),fontSize=12.sp,color=mint)
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                recentSearches.forEach{term->
                    Box(Modifier.wrapContentWidth().clip(CircleShape).background(panel).bounce(term){vm.find(term,Kind.Track)}.padding(horizontal=14.dp,vertical=8.dp)){
                        Text(term,maxLines=1,softWrap=false,fontSize=13.sp,color=Color.White)
                    }
                }
            }
        }
        Text(if(filter==1)"Темы выпусков" else "По настроению",style=title,modifier=Modifier.padding(vertical=14.dp))
        (if(filter==1)listOf("Наука","Культура","Технологии","История","Кино","Психология") else listOf("Lo-Fi","Phonk","Electronic","Hip-Hop","Ambient","Rock","Поп-хиты","Русский рэп")).chunked(2).forEachIndexed{i,pair->
            Rise(i){
                Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    pair.forEach{name->
                        Box(Modifier.weight(1f).height(116.dp).clip(tile).bounce(name){vm.find(name,Kind.Track)}){
                            GenreArt(name,Modifier.fillMaxSize())
                            Label(name)
                        }
                    }
                }
            }
        }
    }else{
        Chips(Kind.entries.map{it.label},s.kind.ordinal){vm.find(s.query,Kind.entries[it])}
        if(s.loading)Text("Ищем…",color=mint)
        if(s.failed.isNotEmpty())Text("Часть каталога временно недоступна",color=muted,fontSize=12.sp)
        if(!s.loading&&empty)Text("Нет результатов",color=muted)
    }
}

@Composable
private fun BoxScope.Label(name:String){
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.53f)))))
    Text(name,Modifier.align(Alignment.BottomStart).padding(17.dp),fontSize=17.sp,fontWeight=FontWeight.Bold)
}



fun Modifier.headerMotion(state:LazyListState,enabled:Boolean)=if(!enabled)this else graphicsLayer{
    val info=state.layoutInfo
    val item=info.visibleItemsInfo.firstOrNull{it.index==0}
    val scroll=(-(item?.offset?:0)).coerceAtLeast(0)
    translationY=scroll*.5f
    alpha=(1f-scroll/72.dp.toPx()).coerceIn(0f,1f)
}

internal fun revealFraction(bottom:Int,offset:Int,distance:Float):Float{
    val x=((bottom-offset)/distance.coerceAtLeast(1f)).coerceIn(0f,1f)
    return x*x*(3-2*x)
}

private fun LazyListScope.revealItem(key:String,state:LazyListState,enabled:Boolean,body:@Composable ()->Unit){
    item(key=key){
        val motion=if(!enabled)Modifier else Modifier.graphicsLayer{
            val info=state.layoutInfo
            val row=info.visibleItemsInfo.firstOrNull{it.key==key}
            val p=if(row==null)1f else revealFraction(info.viewportEndOffset,row.offset,minOf(146.dp.toPx(),row.size.toFloat()))
            alpha=.25f+.75f*p
            scaleX=.94f+.06f*p
            scaleY=scaleX
            translationY=28.dp.toPx()*(1f-p)
        }
        Column(Modifier.fillMaxWidth().then(motion).appear()){body()}
    }
}

@Composable
private fun Pick(e:Entry,short:Boolean,modifier:Modifier,play:()->Unit){
    if(short)Row(modifier.surface().bounce(e.title,play),verticalAlignment=Alignment.CenterVertically){
        Cover(e,Modifier.size(52.dp).clip(tile))
        Text(e.title,Modifier.padding(horizontal=7.dp),fontWeight=FontWeight.Bold,maxLines=2,fontSize=12.sp,lineHeight=16.sp,overflow=TextOverflow.Ellipsis)
    }else Column(modifier.bounce(e.title,play)){
        Cover(e,Modifier.fillMaxWidth().aspectRatio(1f).clip(tile))
        Text(e.title,Modifier.padding(top=6.dp),fontWeight=FontWeight.Bold,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(e.by,color=muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
fun GenreArt(tag:String,modifier:Modifier){
    val seed=tag.hashCode()
    val palettes=listOf(
        Triple(Color(0xff0f2027),Color(0xff203a43),Color(0xff2c5364)),
        Triple(Color(0xff23074d),Color(0xffcc5333),Color(0xffffb347)),
        Triple(Color(0xff0b486b),Color(0xff3b8686),Color(0xff79bd9a)),
        Triple(Color(0xff1a1423),Color(0xff684756),Color(0xffab8476)),
        Triple(Color(0xff0f0c29),Color(0xff302b63),Color(0xff24243e)),
        Triple(Color(0xff1f1c2c),Color(0xff928dab),Color(0xff3a2d4c)),
        Triple(Color(0xff141e30),Color(0xff243b55),Color(0xff1ed760)),
        Triple(Color(0xff2b0a3d),Color(0xff8e2de2),Color(0xff4a00e0)),
        Triple(Color(0xff1c1c1c),Color(0xffb31217),Color(0xffe52d27)),
        Triple(Color(0xff093028),Color(0xff237a57),Color(0xff8ef6c8))
    )
    val p=palettes[abs(seed)%palettes.size]
    val mode=abs(seed/7)%5
    Canvas(modifier){
        drawRect(Brush.linearGradient(listOf(p.first,p.second,p.third),Offset.Zero,Offset(size.width,size.height)))
        when(mode){
            0->{ // Neon concentric rings
                for(k in 1..4)drawCircle(Color.White.copy(.14f),size.minDimension*(.16f*k),Offset(size.width*.78f,size.height*.26f),style=Stroke(2.dp.toPx()))
                drawCircle(p.third.copy(.55f),size.minDimension*.34f,Offset(size.width*.78f,size.height*.26f))
            }
            1->{ // Diagonal sound waves
                for(k in 0..5){
                    val y0=size.height*(.15f+k*.14f)
                    drawLine(Color.White.copy(.16f),Offset(0f,y0),Offset(size.width,y0-size.height*.25f),strokeWidth=(2+k%3).dp.toPx(),cap=StrokeCap.Round)
                }
            }
            2->{ // Dot matrix horizon
                val cols=10;val rows=6
                for(r in 0 until rows)for(c in 0 until cols){
                    val x=size.width*(.08f+c*.092f);val y=size.height*(.12f+r*.14f)
                    val rad=(1.4f+((c+r+abs(seed))%3)*0.9f).dp.toPx()
                    drawCircle(Color.White.copy(.18f+((r*c)%4)*.08f),rad,Offset(x,y))
                }
            }
            3->{ // Layered glowing orbs
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(.35f),Color.Transparent),Offset(size.width*.72f,size.height*.28f),size.minDimension*.55f),size.minDimension*.55f,Offset(size.width*.72f,size.height*.28f))
                drawCircle(Brush.radialGradient(listOf(p.third.copy(.55f),Color.Transparent),Offset(size.width*.22f,size.height*.78f),size.minDimension*.48f),size.minDimension*.48f,Offset(size.width*.22f,size.height*.78f))
            }
            else->{ // Equalizer bars silhouette
                val bars=9
                val bw=size.width/(bars*1.6f)
                for(b in 0 until bars){
                    val h=size.height*(.22f+((abs(seed)+b*29)%55)/100f)
                    drawRoundRect(Color.White.copy(.16f),Offset(size.width*.08f+b*bw*1.45f,size.height-h),Size(bw,h),CornerRadius(bw/2))
                }
            }
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.62f))))
    }
}

@Composable
private fun SmartWaveHero(
    preset:TroiPreset,
    onPlay:()->Unit,
    onConfigure:()->Unit,
    onSelectPreset:(TroiPreset)->Unit
){
    val glowTint=lerp(Color(0xff16a078),mint,.35f)
    val phase by rememberInfiniteTransition(label="waveOrb").animateFloat(
        0f,(2.0*PI).toFloat(),
        infiniteRepeatable(tween(9000,easing=LinearEasing),RepeatMode.Restart),label="orbPhase"
    )
    val pulse=remember{Animatable(0f)}
    val scope=rememberCoroutineScope()
    fun triggerPlay(){
        scope.launch{
            pulse.snapTo(1f)
            pulse.animateTo(0f,tween(700,easing=FastOutSlowInEasing))
        }
        onPlay()
    }
    Column(Modifier.fillMaxWidth().padding(top=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Box(
            Modifier.fillMaxWidth().height(232.dp).drawBehind{
                val cx=size.width*.5f
                val cy=size.height*.48f
                val boost=1f+pulse.value*.16f
                val r=minOf(size.width,size.height)*.62f*boost
                drawCircle(
                    Brush.radialGradient(
                        listOf(
                            glowTint.copy(alpha=.58f+pulse.value*.18f),
                            glowTint.copy(alpha=.24f),
                            Color.Transparent
                        ),
                        Offset(cx,cy),r
                    ),
                    r,Offset(cx,cy)
                )
                for(i in 0 until 24){
                    val a=(i*2.39996f)+phase*(if(i%2==0).35f else -.25f)
                    val dist=(0.24f+0.68f*((i*37%100)/100f))*r*1.05f
                    val px=cx+cos(a)*dist*1.12f
                    val py=cy+sin(a)*dist*.82f
                    val twinkle=.25f+.75f*((sin(phase*2f+i*1.3f)+1f)*.5f)
                    val pr=(1.0f+(i%3)*0.85f).dp.toPx()
                    drawCircle(Color.White.copy(alpha=twinkle*.72f),pr,Offset(px,py))
                }
            },
            contentAlignment=Alignment.Center
        ){
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(
                    Modifier.clip(CircleShape)
                        .background(Color.White.copy(.06f))
                        .bounce("Моя волна"){triggerPlay()}
                        .padding(start=8.dp,end=20.dp,top=6.dp,bottom=6.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(14.dp)
                ){
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White),contentAlignment=Alignment.Center){
                        Glyph("play",Color(0xff0f1211))
                    }
                    Text("Моя волна",style=title.copy(fontSize=26.sp,fontWeight=FontWeight.Black,letterSpacing=(-.5).sp),color=Color.White)
                }
                Text("По лайкам, истории и твоим вкусам",fontSize=13.sp,color=Color.White.copy(.72f))
                Row(
                    Modifier.clip(CircleShape)
                        .background(Color.White.copy(.09f))
                        .border(1.dp,Color.White.copy(.18f),CircleShape)
                        .bounce("Настроить волну",onConfigure)
                        .padding(horizontal=18.dp,vertical=9.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp)
                ){
                    ToolIcon("tune",Color.White)
                    Text("Настроить волну",maxLines=1,softWrap=false,fontSize=14.sp,fontWeight=FontWeight.ExtraBold,color=Color.White)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top=2.dp,bottom=6.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp)
        ){
            TroiPreset.entries.forEach{item->
                val active=item==preset
                Box(
                    Modifier.wrapContentWidth().clip(CircleShape)
                        .background(if(active)Color.White else Color(0xff181b1e))
                        .border(1.dp,if(active)Color.White else Color.White.copy(.14f),CircleShape)
                        .bounce(item.label){onSelectPreset(item)}
                        .padding(horizontal=16.dp,vertical=9.dp),
                    contentAlignment=Alignment.Center
                ){
                    Text(item.label,maxLines=1,softWrap=false,fontSize=13.sp,fontWeight=FontWeight.ExtraBold,color=if(active)ink else Color.White)
                }
            }
        }
    }
}

fun LazyListScope.home(vm:PlayerModel,all:List<Entry>,picks:List<Entry>,history:List<Entry>,state:LazyListState,
    style:Appearance,browse:(String)->Unit,add:()->Unit,openVibe:()->Unit,podcast:Boolean){
    item("search"){SearchBar("",null){browse("")}}
    if(!podcast)revealItem("smart",state,style.reveal){
        val candidates=all.filter{it.source!=Source.Local}
        val activePreset by vm.wavePreset.collectAsStateWithLifecycle()
        SmartWaveHero(
            preset=activePreset,
            onPlay={if(!vm.personalWave(candidates))browse(activePreset.queries.first())},
            onConfigure=openVibe,
            onSelectPreset={vm.selectWavePreset(it)}
        )
    }
    revealItem("artists",state,style.reveal){
        LazyRow(Modifier.padding(top=22.dp),horizontalArrangement=Arrangement.spacedBy(13.dp)){
            item{
                Column(Modifier.width(72.dp).bounce("Добавить файлы",add),horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.size(72.dp).surface().border(1.dp,purple,tile),contentAlignment=Alignment.Center){
                        Icon(Icons.Default.Add,null,tint=purple)
                    }
                    Text("Вы",Modifier.padding(top=8.dp),fontSize=13.sp)
                }
            }
            itemsIndexed(all.filter{it.by.isNotBlank()}.distinctBy{it.by}.take(14)){_,e->
                Column(Modifier.width(72.dp).bounce(e.by){browse(e.by)},horizontalAlignment=Alignment.CenterHorizontally){
                    Cover(e,Modifier.size(72.dp).clip(tile))
                    Text(e.by,Modifier.padding(top=8.dp),fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
    }
    for(id in style.order.filterNot{it in style.hidden}){
        val tracks=when(id){
            0->all.take(6)
            3->picks.take(10)
            4->picks.drop(10).ifEmpty{picks.reversed()}.take(10)
            5->history.take(10)
            else->emptyList()
        }
        if(podcast && id in 1..2)continue
        if(id==2){
            revealItem("mix",state,style.reveal){
                DailyMix(all){mix->
                    if(mix.isEmpty())browse("daily hits") else vm.play(mix)
                }
            }
            continue
        }
        revealItem("title$id",state,style.reveal){
            Text(if(podcast && id==3)"Большие разговоры" else sectionNames[id],style=title,modifier=Modifier.padding(top=22.dp,bottom=12.dp))
        }
        if(id==1){
            revealItem("moods",state,style.reveal){
                val cards=listOf("Ночной драйв" to "ночной драйв музыка 2026","Русский рэп" to "русский рэп хиты 2026","Хиты 2026" to "популярная музыка чарт 2026","Инди-поп" to "инди поп 2026")
                LazyRow(horizontalArrangement=Arrangement.spacedBy(15.dp)){
                    itemsIndexed(cards){_,(name,query)->
                        Box(Modifier.size(148.dp,144.dp).clip(tile).bounce(name){browse(query)}){
                            GenreArt(name,Modifier.fillMaxSize());Label(name)
                        }
                    }
                }
            }
        }else if(tracks.isEmpty()){
            revealItem("empty$id",state,style.reveal){
                if(id==5)Text("Здесь появятся прослушанные треки",color=muted)
                else Text("Обновить подборку",Modifier.bounce("Обновить",vm::discover).padding(vertical=10.dp),color=mint)
            }
        }else if(id==0 || style.layout==2){
            tracks.chunked(2).forEachIndexed{i,pair->
                revealItem("grid$id/$i",state,style.reveal){
                    Row(Modifier.fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        pair.forEachIndexed{j,e->Pick(e,id==0,Modifier.weight(1f)){vm.play(tracks,i*2+j)}}
                        if(pair.size==1)Spacer(Modifier.weight(1f))
                    }
                }
            }
        }else if(style.layout==1){
            revealItem("cards$id",state,style.reveal){
                LazyRow(horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    itemsIndexed(tracks){i,e->Pick(e,false,Modifier.width(155.dp)){vm.play(tracks,i)}}
                }
            }
        }else tracks.forEachIndexed{i,e->
            revealItem("row$id/$i",state,style.reveal){
                Row(Modifier.fillMaxWidth().bounce(e.title){vm.play(tracks,i)}.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                    Cover(e,Modifier.size(48.dp).clip(tile))
                    Column(Modifier.padding(horizontal=12.dp).weight(1f)){
                        Text(e.title,maxLines=1,fontWeight=FontWeight.Bold,overflow=TextOverflow.Ellipsis)
                        Text(e.by,maxLines=1,color=muted,fontSize=12.sp,overflow=TextOverflow.Ellipsis)
                    }
                    
                }
            }
        }
    }
}
