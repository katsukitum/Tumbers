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

import androidx.compose.ui.semantics.Role

private data class Spectrum(val high:Color,val middle:Color,val low:Color)
private val spectra=listOf(
    Spectrum(Color(0xff9dffdc),Color(0xff36b8be),Color(0xff6644d9)),
    Spectrum(Color(0xffffefa0),Color(0xffff643f),Color(0xffd11d78)),
    Spectrum(Color(0xffd6fffc),Color(0xff5fbcc5),Color(0xff1666ac)),
    Spectrum(Color(0xffffa4df),Color(0xff9f58ff),Color(0xff455aff)),
    Spectrum(Color(0xffefffa5),Color(0xff61dba1),Color(0xff147258))
)

/** A family of closed cubic contours. Only the draw layer reads the animation clock. */
@Composable
private fun WaveSilk(palette:Spectrum,playing:Boolean,modifier:Modifier){
    val phase=rememberInfiniteTransition(label="drift").animateFloat(0f,2*PI.toFloat(),
        infiniteRepeatable(tween(if(playing)12500 else 21000,easing=LinearEasing)),label="phase")
    val path=remember{Path()}
    Canvas(modifier){
        val w=size.width
        val h=size.height
        val t=phase.value
        val ax=sin(t)
        val ay=cos(t*2f)
        val c=Offset(w*(.77f+.05f*ax),h*(.41f+.064f*ay))
        val r=max(w*.56f,h*.8f)
        drawRect(Brush.radialGradient(listOf(palette.middle.copy(.52f),palette.low.copy(.27f),Color.Transparent),c,r))
        val paint=Brush.linearGradient(listOf(palette.low,palette.middle,palette.high,Color.White,palette.middle,palette.low),
            Offset(w*.26f,h*.84f),Offset(w*(1.09f+.07f*ax),h*.15f))
        val strands=54
        repeat(strands){i->
            val k=i.toFloat()/strands
            val wave=sin(k*PI.toFloat()+t)*.1f
            val edge=sin(k*PI.toFloat())
            path.reset()
            path.moveTo(-.12f*w,(.51f+.49f*k+wave)*h)
            path.cubicTo(.35f*w,(.17f+1.26f*k+.12f*ax)*h,.48f*w,(1.13f-.8f*k+wave)*h,
                (.71f+.04f*ax)*w,(.37f+.13f*edge-.14f*k+wave)*h)
            path.cubicTo((.87f-.22f*k)*w,(-.23f+.62f*k+.13f*ay)*h,
                (1.25f-.42f*k)*w,(.18f+.15f*k)*h,
                (.98f-.25f*k)*w,(.59f+.24f*edge+wave)*h)
            path.cubicTo((.72f-.12f*k)*w,(1.12f-.24f*k)*h,(.32f+.4f*k)*w,(-.04f+.93f*k-wave)*h,
                w*1.25f,h*(.12f+.85f*k))
            drawPath(path,paint,alpha=.27f+edge*.38f,style=Stroke((.48f+edge*.28f).dp.toPx()))
        }
        drawRect(Brush.horizontalGradient(0f to Color.Black.copy(.43f),.52f to Color.Black.copy(.15f),1f to Color.Transparent))
        drawRect(Brush.verticalGradient(0f to Color.Transparent,.51f to Color.Transparent,1f to Color.Black.copy(.73f)))
    }
}

@Composable
fun WaveStage(vm:PlayerModel,preset:TroiPreset,configure:()->Unit,play:()->Unit){
    val now=vm.now.collectAsStateWithLifecycle()
    val waiting by vm.waveWaiting.collectAsStateWithLifecycle()
    val active by vm.waveActive.collectAsStateWithLifecycle()
    val running by remember{derivedStateOf{now.value.intended && active}}
    val track by remember{derivedStateOf{now.value.item}}
    val palette=spectra[preset.ordinal%spectra.size]
    val high by animateColorAsState(palette.high,tween(680),label="pearl")
    val middle by animateColorAsState(palette.middle,tween(680),label="tide")
    val low by animateColorAsState(palette.low,tween(680),label="depth")
    val shape=if(LocalStyle.current.pixel)Steps else RoundedCornerShape(28.dp)
    val profile by vm.taste.collectAsStateWithLifecycle()
    val artists=profile.favoriteArtists.take(2).joinToString("  ·  ")
    val text=when{
        waiting->"Собираем подборку…"
        running->track?.by?.takeIf{it.isNotBlank()}?:"Сейчас играет"
        preset.ordinal!=0->preset.label
        artists.isNotBlank()->artists
        else->profile.favoriteGenres.firstOrNull()?:"Для вас"
    }
    Column(Modifier.fillMaxWidth().padding(top=7.dp)){
        Box(Modifier.fillMaxWidth().height(222.dp).clip(shape).background(Color(0xff10131c))
            .border(1.dp,Color.White.copy(.12f),shape)){
            WaveSilk(Spectrum(high,middle,low),running,Modifier.matchParentSize())
            Column(Modifier.fillMaxSize().padding(20.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    if(running)Equalizer() else ToolIcon("eq",high)
                    Text(text,Modifier.weight(1f).padding(start=8.dp),fontSize=13.sp,fontWeight=FontWeight.Bold,
                        color=Color.White.copy(.92f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(active && !waiting)Press("Собрать новую волну",play,Modifier.size(37.dp).background(Color.Black.copy(.35f),CircleShape)){
                        Icon(Icons.Default.Refresh,null,Modifier.size(20.dp))
                    }
                }
                Text("Моя волна",style=title.copy(fontSize=34.sp,letterSpacing=(-1.5).sp),modifier=Modifier.padding(top=6.dp).basicMarquee(),maxLines=1)
                val caption=if(active && !waiting)track?.title else if(preset!=TroiPreset.MY_WAVE)
                    when(preset){
                        TroiPreset.CALM->"Акустика, инди и чилл"
                        TroiPreset.ENERGETIC->"Энергичные треки"
                        TroiPreset.NIGHT_DRIVE->"Глубокий бас и электроника"
                        else->"Открывайте новых артистов"
                    } else null
                if(!caption.isNullOrBlank())Text(caption,Modifier.fillMaxWidth(.8f),color=Color.White.copy(.82f),fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    val label=when{waiting->"Отменить";running->"Пауза";active->"Продолжить";else->"Слушать"}
                    Row(Modifier.clip(CircleShape).background(Color.White).bounce("Моя волна"){
                        if(active && !waiting)vm.uiToggle() else play()
                    }.padding(horizontal=16.dp).height(48.dp),verticalAlignment=Alignment.CenterVertically){
                        if(waiting)CircularProgressIndicator(Modifier.size(18.dp),color=Color.Black,strokeWidth=2.dp)
                        else Glyph(if(running)"pause" else "play",Color(0xff0d0e13))
                        Text(label,color=Color(0xff0d0e13),fontWeight=FontWeight.ExtraBold,fontSize=14.sp,modifier=Modifier.padding(start=5.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.clip(CircleShape).background(Color.Black.copy(.45f))
                        .border(1.dp,Color.White.copy(.22f),CircleShape).bounce("Настроить волну",configure)
                        .padding(horizontal=11.dp).height(44.dp),verticalAlignment=Alignment.CenterVertically){
                        ToolIcon("tune")
                        Text("Настроить волну",maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=12.sp,modifier=Modifier.padding(start=6.dp))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top=14.dp,bottom=3.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp)){
            TroiPreset.entries.forEach{item->
                val selected=item==preset
                val color=spectra[item.ordinal%spectra.size].high
                val fill by animateColorAsState(if(selected)color.copy(.155f) else Color.White.copy(.045f),label="mood")
                Row(Modifier.clip(CircleShape).background(fill)
                    .border(1.dp,if(selected)color.copy(.50f) else Color.White.copy(.08f),CircleShape)
                    .bounce(item.label){vm.selectWavePreset(item)}
                    .padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(6.dp).background(color,CircleShape))
                    Text(item.label,Modifier.padding(start=7.dp),fontSize=13.sp,color=if(selected)color else Color.White)
                }
            }
        }
    }
}

@Composable
fun ResumeCard(song:Entry,ms:Long,restore:()->Unit){
    Row(Modifier.fillMaxWidth().padding(top=16.dp).surface(18,panel.copy(.66f))
        .bounce("Продолжить прослушивание",restore).padding(10.dp),verticalAlignment=Alignment.CenterVertically){
        Cover(song,Modifier.size(54.dp).clip(RoundedCornerShape(13.dp)))
        Column(Modifier.weight(1f).padding(horizontal=12.dp)){
            Text("Продолжить с %d:%02d".format(ms/60000,ms/1000%60),color=mint,fontSize=12.sp)
            Text(song.title,Modifier.padding(top=2.dp),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=16.sp)
            Text(song.by,fontSize=12.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Glyph("play",Color.White)
    }
}
