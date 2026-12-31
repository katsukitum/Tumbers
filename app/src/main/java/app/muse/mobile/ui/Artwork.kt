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

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.drop

data class Tones(val vibrant:Color=Color(0xff9381ff),val mutedTone:Color=Color(0xff724e75),val dark:Color=Color(0xff19353b),val blur:ImageBitmap?=null,val dominant:Color=mutedTone)

@Composable
fun Modifier.bounce(label:String,action:()->Unit):Modifier{
    val events=remember{MutableInteractionSource()}
    val down by events.collectIsPressedAsState()
    val scale by animateFloatAsState(if(down).94f else 1f,spring(.68f,670f),label="press")
    val feedback=LocalHapticFeedback.current
    return graphicsLayer{scaleX=scale;scaleY=scale}.clickable(events,null,onClickLabel=label,onClick={feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove);action()})
}

@Composable
fun Morph(playing:Boolean,tint:Color){
    val p by animateFloatAsState(if(playing)1f else 0f,spring(.88f,580f),label="pause")
    Canvas(Modifier.size(28.dp)){
        scale(size.width/24f,pivot=Offset.Zero){
            fun part(l:Float,r:Float,top:Float,end:Float){
                drawPath(Path().apply{
                    moveTo(l,top);lineTo(r,end);lineTo(r,24-end);lineTo(l,24-top);close()
                },tint)
            }
            part(5f,12.6f-2.6f*p,4f,8f-4f*p)
            part(12.4f+1.6f*p,20f-p,8f-4f*p,12f-8f*p)
        }
    }
}


@Composable
fun ArtworkPager(now:Now,flow:MutableFloatState,arrival:MutableState<Color>,visible:Boolean,open:Float,modifier:Modifier,tone:Tones,onColor:(Tones)->Unit,jump:(Int)->Unit,expand:()->Unit){
    if(now.queue.isEmpty())return
    val style=LocalStyle.current
    val tilt=rememberTilt(visible && style.tilt)
    val current=now.index.coerceIn(now.queue.indices)
    val pager=rememberPagerState(initialPage=current){now.queue.size}
    val shades=remember{mutableStateMapOf<Int,Tones>()}
    LaunchedEffect(current,pager){
        snapshotFlow{(pager.currentPage-current+pager.currentPageOffsetFraction).coerceIn(-1f,1f)}.collect{
            flow.floatValue=it
        }
    }
    LaunchedEffect(current,shades,pager){
        snapshotFlow{shades[current+if(flow.floatValue>=0f)1 else -1]?.vibrant?:shades[current]?.vibrant?:tone.vibrant}.collect{arrival.value=it}
    }
    val interaction=LocalHapticFeedback.current
    val index by rememberUpdatedState(current)
    val context=LocalContext.current
    val turn=remember{Animatable(0f)}
    LaunchedEffect(style.cover,open,now.playing){
        if(style.cover==2 && open>0f && now.playing){
            while(isActive){
                turn.animateTo(360f,tween(((360f-turn.value)*45).toInt().coerceAtLeast(1),easing=LinearEasing))
                turn.snapTo(0f)
            }
        }
    }
    val playingScale by animateFloatAsState(if(now.playing)1f else 1f-.09f*open,spring(.74f,245f),label="sleeve")
    LaunchedEffect(current){
        if(pager.currentPage!=current){
            if(visible && abs(pager.currentPage-current)==1)pager.animateScrollToPage(current) else pager.scrollToPage(current)
        }
    }
    LaunchedEffect(pager){
        snapshotFlow{pager.settledPage}.drop(1).collect{page->
            if(page!=index){interaction.performHapticFeedback(HapticFeedbackType.LongPress);jump(page)}
        }
    }
    Box(modifier.graphicsLayer{scaleX=playingScale;scaleY=playingScale}.drawBehind{
        val halo=size.width*(.54f+.20f*playingScale)
        drawCircle(Brush.radialGradient(listOf(tone.vibrant.copy(.36f*open*((playingScale-.89f)*8).coerceIn(0f,1f)),Color.Transparent),
            center+Offset(0f,size.height*.17f),halo),halo,center+Offset(0f,size.height*.17f))
    }){
        HorizontalPager(pager,Modifier.fillMaxSize(),beyondViewportPageCount=if(visible)1 else 0,contentPadding=PaddingValues(horizontal=36.dp),pageSpacing=14.dp){page->
            val entry=now.queue.getOrNull(page)?:return@HorizontalPager
            val offset by remember(page,pager){derivedStateOf{(pager.currentPage-page)+pager.currentPageOffsetFraction}}
            val image=remember(entry.art){ImageRequest.Builder(context).data(entry.art).size(960).allowHardware(false).crossfade(240).build()}
            var bitmap by remember(entry.art){mutableStateOf<android.graphics.Bitmap?>(null)}
            LaunchedEffect(bitmap,current,entry.url){
                
                val b=bitmap
                if(b==null){
                    val fallback=sleeveColors(entry)
                    shades[page]=fallback
                    if(page==current)onColor(fallback)
                    return@LaunchedEffect
                }
                val p=withContext(Dispatchers.Default){
                    Palette.from(b).maximumColorCount(18).generate()
                }
                val palette=Tones(
                    Color(p.getVibrantColor(p.getDominantColor(0xff9381ff.toInt()))),
                    Color(p.getMutedColor(p.getDominantColor(0xff775465.toInt()))),
                    Color(p.getDarkVibrantColor(0xff162629.toInt())),null,Color(p.getDominantColor(0xff9381ff.toInt())))
                shades[page]=palette
                if(page==current)onColor(palette)
            }
            Box(Modifier.fillMaxSize().graphicsLayer{val d=abs(offset).coerceAtMost(1f);rotationX=-tilt.value.y;rotationY=(offset*8f+tilt.value.x).coerceIn(-10f,10f);cameraDistance=14f*density;scaleX=1f-.12f*d;scaleY=scaleX;translationX=offset*size.width*.06f+tilt.value.x*density*.32f;translationY=6.dp.toPx()*d+tilt.value.y*density*.3f;shadowElevation=18.dp.toPx()*open*(1f-d);shape=if(style.cover in 1..2)CircleShape else RoundedCornerShape(20.dp);ambientShadowColor=tone.vibrant;spotShadowColor=tone.vibrant;alpha=1f-d*d}
                .graphicsLayer{if(style.cover==2&&open>0f)rotationZ=turn.value}
                .clip(if(open>0f && style.cover in 1..2)CircleShape else RoundedCornerShape(if(open>0f)20.dp else 65.dp))
                .drawWithContent{
                    drawContent()
                    if(visible && style.tilt){
                        val h=tilt.value
                        val x=size.width*(.35f+h.x*.05f)
                        drawRect(Brush.radialGradient(listOf(Color.White.copy(.145f),Color.Transparent),Offset(x,size.height*(.16f+h.y*.04f)),size.width*.72f))
                    }
                    if(style.cover==2 && open>0f){
                        repeat(18){drawCircle(Color.White.copy(.12f),size.width*(.27f+it*.012f),style=Stroke(1.dp.toPx()))}
                        drawCircle(Color.Black.copy(.8f),size.width*.105f)
                        drawCircle(tone.vibrant,size.width*.026f)
                    }
                }.background(when{
                    open>0f && style.cover==4->Color(0xfffff8ec)
                    open>0f && style.cover==5->Color.White.copy(.2f)
                    else->Color(0xff202c2b)
                })
                .clickable(enabled=open<.5f,onClick=expand)){
                val frame=open>0 && style.cover==4
                val glass=open>0 && style.cover==5
                if(frame)Text(entry.title,Modifier.align(Alignment.BottomCenter).padding(horizontal=14.dp,vertical=9.dp),maxLines=1,color=Color.Black,fontSize=14.sp,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Box(Modifier.fillMaxSize().then(when{
                    frame->Modifier.padding(12.dp,12.dp,12.dp,42.dp).clip(RoundedCornerShape(9.dp))
                    glass->Modifier.border(1.dp,Color.White.copy(.66f),RoundedCornerShape(20.dp)).padding(9.dp).clip(RoundedCornerShape(14.dp))
                    else->Modifier
                })){
                if(bitmap==null)Sleeve(entry,Modifier.fillMaxSize())
                if(entry.art!=null)AsyncImage(image,entry.title,Modifier.fillMaxSize().graphicsLayer{
                    translationX=-offset*size.width*.18f
                    scaleX=1f+abs(offset)*.35f;scaleY=scaleX
                },contentScale=ContentScale.Crop,onSuccess={result->
                    bitmap=(result.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                })
                }
            }
        }
    }
}
