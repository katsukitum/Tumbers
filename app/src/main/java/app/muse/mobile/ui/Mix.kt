package app.muse.mobile.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.palette.graphics.Palette
import app.muse.mobile.domain.ContentFilter
import app.muse.mobile.domain.Entry
import app.muse.mobile.domain.TroiContext
import app.muse.mobile.domain.TroiEngine
import app.muse.mobile.playback.Bass
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.time.LocalDate
import kotlin.math.*
import kotlin.random.Random

internal fun mixFrom(entries:List<Entry>,day:Long):List<Entry>{
    val clean=ContentFilter.filter(entries).distinctBy{it.url}.shuffled(Random(day))
    val seed=clean.firstOrNull()?:return emptyList()
    val rest=clean.drop(1)
    val troi=TroiEngine.runPatch(rest,TroiContext(seed=seed,limit=rest.size))
    val seen=troi.map{it.url}.toSet()+seed.url
    return listOf(seed)+troi+rest.filterNot{it.url in seen}
}

@Composable
fun DailyMix(entries:List<Entry>,play:(List<Entry>)->Unit){
    val today=LocalDate.now().toEpochDay()
    val mix=remember(entries,today){mixFrom(entries,today)}
    var index by remember(mix){mutableIntStateOf(0)}
    LaunchedEffect(mix){
        if(mix.size>1)while(isActive){
            delay(3500)
            index=(index+1)%mix.size
        }
    }
    val current=mix.getOrNull(index)
    val next=mix.getOrNull((index+1)%mix.size.coerceAtLeast(1))
    val requestContext=LocalContext.current
    val scope=rememberCoroutineScope()
    var colors by remember{mutableStateOf(Color(0xff1d2b24) to Color(0xff9ef7c8))}
    val start by animateColorAsState(colors.first,tween(950),label="mix base")
    val end by animateColorAsState(colors.second,tween(950),label="mix glow")
    val phase by rememberInfiniteTransition(label="dotWave").animateFloat(
        0f,(2.0*PI).toFloat(),
        infiniteRepeatable(tween(4600,easing=LinearEasing),RepeatMode.Restart),label="wavePhase"
    )
    val boost=remember{Animatable(0f)}
    fun launchMix(){
        scope.launch{boost.animateTo(boost.value+2.6f*PI.toFloat(),tween(1300,easing=FastOutSlowInEasing))}
        play(mix.drop(index)+mix.take(index))
    }
    val shape=RoundedCornerShape(24.dp)
    BoxWithConstraints(Modifier.padding(top=20.dp).fillMaxWidth().height(200.dp).clip(shape)
        .bounce("Микс дня"){launchMix()}.drawBehind{
        val darkBase=lerp(Color(0xff0b0f0d),start,.32f)
        val dotTint=lerp(Color(0xffc9ffe2),end,.52f)
        drawRect(Brush.radialGradient(
            listOf(lerp(darkBase,dotTint,.24f),darkBase,Color(0xff080a09)),
            Offset(size.width*.46f,size.height*.52f),size.width*.85f
        ))
        // 36 x 18 oval 3D dot-matrix wave with intersecting sine waves & rotating spiral
        val cols=36;val rows=18
        val t=phase+boost.value
        val padX=size.width*.03f;val padY=size.height*.06f
        val stepX=(size.width-padX*2)/(cols-1)
        val stepY=(size.height-padY*2)/(rows-1)
        val minR=0.5.dp.toPx() // 1.dp diameter
        val maxR=2.25.dp.toPx() // 4.5.dp diameter
        for(r in 0 until rows){
            val ny=r/((rows-1)/2f)-1f
            val y=padY+r*stepY
            for(c in 0 until cols){
                val nx=c/((cols-1)/2f)-1f
                val d=hypot(nx,ny)
                val edge=(1f-(d-.42f)/.60f).coerceIn(0f,1f)
                val mask=edge*edge*(3f-2f*edge)
                if(mask<.03f)continue
                val angle=atan2(ny,nx)
                val w1=sin(nx*4.1f-ny*2.2f+t)
                val w2=sin(nx*2.5f+ny*3.6f-t)
                val spiral=sin(d*5.0f-angle*2f-t)
                val z=((w1*.48f+w2*.27f+spiral*.25f)*.5f+.5f).coerceIn(0f,1f)
                val zPeak=z*z
                val radius=(minR+(maxR-minR)*zPeak)*(.35f+.65f*mask)
                val alpha=(.12f+.88f*z)*mask
                val color=lerp(dotTint,Color(0xfff4fff8),zPeak*.68f)
                val x=padX+c*stepX
                if(z>.72f)drawCircle(color.copy(alpha=alpha*.24f),radius*2.05f,Offset(x,y))
                drawCircle(color.copy(alpha=alpha),radius,Offset(x,y))
            }
        }
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(.46f),Color.Transparent,Color.Black.copy(.18f))))
    }.border(1.dp,Color.White.copy(.12f),shape)){
        val side=minOf(145.dp,maxWidth*.415f)
        val sleeve=RoundedCornerShape(17.dp)
        Column(Modifier.fillMaxHeight().padding(start=18.dp,end=side+26.dp,top=21.dp,bottom=19.dp)){
            Text("Микс дня",style=title.copy(fontWeight=FontWeight.Black,fontSize=24.sp),maxLines=1,modifier=Modifier.basicMarquee())
            Spacer(Modifier.height(7.dp))
            Crossfade(current,animationSpec=tween(360),label="mix caption"){song->
                Text(song?.title?:"Найти музыку",Modifier.basicMarquee(iterations=Int.MAX_VALUE),maxLines=1,
                    fontSize=14.sp,fontWeight=FontWeight.ExtraBold,color=Color.White.copy(.88f))
            }
            Spacer(Modifier.weight(1f))
            Press("Слушать микс дня",{launchMix()},Modifier.size(48.dp).background(Color.White,CircleShape)){
                Glyph("play",Color(0xff121212))
            }
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end=14.dp).size(side)){
            Crossfade(next,animationSpec=tween(650),label="next sleeve"){song->
                Cover(song,Modifier.fillMaxSize().graphicsLayer{rotationZ=-4f;translationX=-9.dp.toPx();translationY=-7.dp.toPx()}
                    .clip(sleeve))
            }
            val latest by rememberUpdatedState(current)
            Crossfade(current,Modifier.fillMaxSize().shadow(12.dp,sleeve).clip(sleeve),
                animationSpec=tween(670),label="mix sleeve"){song->
                val zoom=remember(song){Animatable(1f)}
                LaunchedEffect(song){zoom.animateTo(1.08f,tween(3500,easing=LinearEasing))}
                var image by remember(song){mutableStateOf<android.graphics.Bitmap?>(null)}
                LaunchedEffect(song,image){
                    val bitmap=image
                    if(bitmap==null){
                        if(song?.art==null && latest==song)colors=Color(0xff1d2b24) to Color(0xff9ef7c8)
                        return@LaunchedEffect
                    }
                    val pair=withContext(Dispatchers.Default){
                        val p=Palette.from(bitmap).maximumColorCount(14).generate()
                        val base=p.getDominantColor(0xff5634ad.toInt())
                        Color(p.getDarkMutedColor(base)) to Color(p.getVibrantColor(p.getLightMutedColor(base)))
                    }
                    if(latest==song)colors=pair
                }
                Box(Modifier.fillMaxSize().graphicsLayer{scaleX=zoom.value;scaleY=scaleX}){
                    Art(if(song==null)2 else song.url.hashCode().mod(2),Modifier.fillMaxSize())
                    if(song?.art!=null){
                        val request=remember(song.art){ImageRequest.Builder(requestContext).data(song.art).size(480).allowHardware(false).build()}
                        AsyncImage(request,song.title,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,
                            onSuccess={image=(it.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap})
                    }
                }
            }
        }
    }
}

@Composable
fun PulsePlay(playing:Boolean,tone:Color,action:()->Unit){
    val form=animateFloatAsState(if(playing)1f else 0f,spring(.72f,330f),label="button")
    val power=remember{mutableFloatStateOf(0f)}
    LaunchedEffect(playing){
        if(!playing){power.floatValue=0f;return@LaunchedEffect}
        while(isActive){
            val target=(Bass.rmsEnergy*4f).coerceIn(0f,1f)
            power.floatValue+=(target-power.floatValue)*.36f
            delay(32)
        }
    }
    val label=if(playing)"Пауза" else "Воспроизвести"
    Box(Modifier.size(78.dp,68.dp).bounce(label,action).semantics{contentDescription=label}.drawBehind{
        val f=form.value.coerceIn(0f,1.08f)
        val energy=power.floatValue
        val r=(60+energy*21).dp.toPx()
        val glow=lerp(tone,Color.White,.14f).copy(alpha=.27f+.15f*f+energy*.32f)
        drawCircle(Brush.radialGradient(listOf(glow,glow.copy(alpha=glow.alpha*.62f),Color.Transparent),center,r),r)
        val w=(68+6*f).dp.toPx()
        val corner=(34-9*f).dp.toPx()
        drawRoundRect(Color.White,Offset(center.x-w/2,0f),androidx.compose.ui.geometry.Size(w,size.height),androidx.compose.ui.geometry.CornerRadius(corner))
    },contentAlignment=Alignment.Center){
        Morph(playing,Color(0xff121212))
    }
}
