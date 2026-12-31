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

internal fun glidePosition(previous:Float,sample:Long,frameMs:Float,speed:Float,age:Float):Float{
    val target=sample+age.coerceIn(0f,150f)*speed
    if(abs(previous-target)>350f)return target
    val advanced=previous+frameMs*speed
    return max(previous,advanced+(target-advanced)*(1f-exp(-frameMs/110f)))
}

@Composable
fun timeline(state:State<Now>,key:String,running:Boolean):MutableFloatState{
    val position=remember(key){mutableFloatStateOf(state.value.position.toFloat())}
    LaunchedEffect(key,running){
        if(!running){
            snapshotFlow{state.value.position}.collect{position.floatValue=it.toFloat()}
        }else{
            var last=0L
            var age=0f
            var sample=-1L
            while(isActive)withFrameNanos{frame->
                val now=state.value
                val dt=if(last==0L)0f else (frame-last)/1e6f
                last=frame
                age=if(sample!=now.position)0f else age+dt
                sample=now.position
                position.floatValue=if(age>180f)position.floatValue else glidePosition(position.floatValue,sample,dt,now.speed,age)
            }
        }
    }
    return position
}

@Composable
fun TrackRail(state:State<Now>,clock:MutableFloatState,seek:(Long)->Unit){
    val style=LocalStyle.current.slider
    val duration by remember{derivedStateOf{state.value.duration}}
    val id by remember{derivedStateOf{state.value.item?.url}}
    var scrub by remember(id){mutableStateOf<Float?>(null)}
    val haptic=LocalHapticFeedback.current
    val amount=animateFloatAsState(if(scrub!=null)1f else 0f,spring(.83f,520f),label="scrub")
    val phase=remember{mutableFloatStateOf(0f)}
    val playing by remember{derivedStateOf{state.value.playing}}
    LaunchedEffect(style,playing){
        if(style==2 && playing)while(isActive)withFrameNanos{phase.floatValue=(it%1600000000L)/1600000000f*6.283185f}
    }
    fun fraction()=scrub?:(clock.floatValue/duration.coerceAtLeast(1)).coerceIn(0f,1f)
    val wave=remember(id){FloatArray(8){i->kotlin.random.Random(id.hashCode()+i).nextFloat()*6.28f}}
    val path=remember{Path()}
    Canvas(Modifier.fillMaxWidth().height(44.dp).semantics{
        contentDescription="Перемотка"
        progressBarRangeInfo=ProgressBarRangeInfo(fraction(),0f..1f)
        setProgress{seek((it.coerceIn(0f,1f)*duration).toLong());true}
    }.pointerInput(duration,id){
        if(duration<=0)return@pointerInput
        awaitEachGesture{
            val down=awaitFirstDown()
            fun move(x:Float){
                val p=(x/size.width).coerceIn(0f,1f)
                if(scrub==null || (p!=scrub && (p==0f || p==1f)))haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scrub=p
            }
            down.consume();move(down.position.x)
            try{
                while(true){
                    val change=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                    if(change.isConsumed)break
                    move(change.position.x);change.consume()
                    if(!change.pressed){
                        val ms=(fraction()*duration).toLong()
                        clock.floatValue=ms.toFloat()
                        seek(ms)
                        break
                    }
                }
            }finally{scrub=null}
        }
    }){
        val w=size.width
        val x=fraction()*w
        val y=center.y
        val a=amount.value
        val ghost=Color.White.copy(.20f)
        when(style){
            0->{
                val h=(4+4*a).dp.toPx()
                fun bar(c:Color)=drawRoundRect(c,Offset(0f,y-h/2),Size(w,h),CornerRadius(h/2))
                bar(ghost)
                val buffered=w*(state.value.buffered.toFloat()/duration.coerceAtLeast(1)).coerceIn(0f,1f)
                clipRect(right=buffered){bar(Color.White.copy(.23f))}
                clipRect(right=x){bar(Color.White)}
            }
            1->{
                fun envelope(color:Color){
                    val step=4.dp.toPx()
                    for(i in 0..(w/step).toInt()){
                        val h=(4f+abs(sin(i*.23f+wave[0])*.48f+sin(i*.46f+wave[2])*.27f+cos(i*.13f+wave[6])*.25f)*13f).dp.toPx()
                        drawLine(color,Offset(i*step,y-h),Offset(i*step,y+h),2.6.dp.toPx(),StrokeCap.Round)
                    }
                }
                envelope(ghost)
                clipRect(right=x){envelope(Color.White)}
            }
            else->{
                val span=36.dp.toPx()
                val amp=(4+2*a).dp.toPx()
                drawLine(ghost,Offset(x,y),Offset(w,y),3.dp.toPx(),StrokeCap.Round)
                path.reset();path.moveTo(0f,y)
                val p=phase.floatValue
                var u=0f
                while(u<x){
                    val ramp=(min(u,x-u)/(span*.36f)).coerceIn(0f,1f)
                    path.lineTo(u,y+amp*ramp*sin(u/span*6.283185f-p))
                    u+=density
                }
                path.lineTo(x,y)
                drawPath(path,Color.White,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
        }
        if(a>0f || style!=1){
            val knob=Offset(x,y)
            if(a>0f)drawCircle(Color.White.copy(.14f*a),15.dp.toPx(),knob)
            drawCircle(Color.White,((if(style!=1)4f else 0f)+a*4f).dp.toPx(),knob)
        }
    }
    val seconds by remember(id,duration){derivedStateOf{(fraction()*duration).toLong()/1000}}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        for(t in listOf(seconds,(duration/1000-seconds).coerceAtLeast(0)).withIndex())
            Text((if(t.index==1)"−" else "")+"%d:%02d".format(t.value/60,t.value%60),
                style=LocalTextStyle.current.copy(fontFeatureSettings="tnum"),fontSize=12.sp,color=Color.White.copy(.76f))
    }
}
