package app.muse.mobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import kotlin.math.*

/**
 * Tumbers v6.0 Anti-Slop Design System tokens (True Obsidian Dark + HSL-Filtered Mesh).
 */
object ObsidianTokens {
    val Background = Color(0xFF0A0A0C)
    val SurfaceLevel1 = Color(0xFF131317)
    val SurfaceLevel2 = Color(0xFF1B1B21)
    val MicroBorder = Color.White.copy(alpha = 0.06f)
    val TopSheen = Color.White.copy(alpha = 0.04f)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9E9EA9)
    val TextTertiary = Color(0xFF5A5A66)
    val ShimmerBase = Color(0xFF16161B)
    val ShimmerHighlight = Color(0xFF26262F)
}

/**
 * Clamps extracted cover art color into a safe HSL band (S in 0.35..0.75, L in 0.14..0.32)
 * so white Onest typography always retains crisp contrast even on neon covers.
 */
fun filterHslColor(color:Color,minSat:Float=0.35f,maxSat:Float=0.75f,minLight:Float=0.14f,maxLight:Float=0.32f):Color{
    val r=color.red;val g=color.green;val b=color.blue
    val maxC=maxOf(r,g,b);val minC=minOf(r,g,b)
    val delta=maxC-minC
    var l=(maxC+minC)/2f
    var s=if(delta<1e-5f) 0f else delta/(1f-abs(2f*l-1f))
    val h=when{
        delta<1e-5f->0f
        maxC==r->60f*(((g-b)/delta)%6f)
        maxC==g->60f*(((b-r)/delta)+2f)
        else->60f*(((r-g)/delta)+4f)
    }.let{if(it<0f) it+360f else it}

    s=s.coerceIn(minSat,maxSat)
    l=l.coerceIn(minLight,maxLight)

    val c=(1f-abs(2f*l-1f))*s
    val x=c*(1f-abs((h/60f)%2f-1f))
    val m=l-c/2f
    val (r1,g1,b1)=when{
        h<60f->Triple(c,x,0f)
        h<120f->Triple(x,c,0f)
        h<180f->Triple(0f,c,x)
        h<240f->Triple(0f,x,c)
        h<300f->Triple(x,0f,c)
        else->Triple(c,0f,x)
    }
    return Color(
        red=(r1+m).coerceIn(0f,1f),
        green=(g1+m).coerceIn(0f,1f),
        blue=(b1+m).coerceIn(0f,1f),
        alpha=1f
    )
}

/** 3-layer HSL-filtered orbital radial mesh gradient (14s orbit, 850ms color morph). */
@Composable
fun AdaptiveMeshBackground(primary:Color,secondary:Color,dark:Color,modifier:Modifier=Modifier.fillMaxSize()){
    val c1 by animateColorAsState(filterHslColor(primary,0.40f,0.75f,0.18f,0.32f),tween(850,easing=FastOutSlowInEasing),label="mesh1")
    val c2 by animateColorAsState(filterHslColor(secondary,0.35f,0.68f,0.15f,0.28f),tween(850,easing=FastOutSlowInEasing),label="mesh2")
    val c3 by animateColorAsState(filterHslColor(dark,0.35f,0.60f,0.14f,0.22f),tween(850,easing=FastOutSlowInEasing),label="mesh3")
    val orbit by rememberInfiniteTransition(label="meshOrbit").animateFloat(
        0f,(2.0*PI).toFloat(),
        infiniteRepeatable(tween(14_000,easing=LinearEasing),RepeatMode.Restart),
        label="angle"
    )
    Canvas(modifier){
        val w=size.width;val h=size.height
        drawRect(ObsidianTokens.Background)
        val p1=Offset(w*(0.28f+0.14f*cos(orbit)),h*(0.24f+0.10f*sin(orbit)))
        val p2=Offset(w*(0.76f+0.12f*sin(orbit*0.8f)),h*(0.42f+0.12f*cos(orbit*0.8f)))
        val p3=Offset(w*(0.46f-0.14f*cos(orbit*0.6f)),h*(0.78f-0.08f*sin(orbit*0.6f)))
        val rad=maxOf(w,h)*0.78f
        drawCircle(Brush.radialGradient(listOf(c1.copy(alpha=0.88f),Color.Transparent),p1,rad),rad,p1)
        drawCircle(Brush.radialGradient(listOf(c2.copy(alpha=0.76f),Color.Transparent),p2,rad*0.92f),rad*0.92f,p2)
        drawCircle(Brush.radialGradient(listOf(c3.copy(alpha=0.70f),Color.Transparent),p3,rad*0.85f),rad*0.85f,p3)
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha=0.14f),Color.Black.copy(alpha=0.45f))))
    }
}

/** Smooth diagonal shimmer loading placeholder over #16161B (no CircularProgressIndicator). */
fun Modifier.shimmerPlaceholder(cornerDp:Int=12):Modifier=composed{
    val transition=rememberInfiniteTransition(label="shimmer")
    val shift by transition.animateFloat(
        initialValue=-0.6f,
        targetValue=1.6f,
        animationSpec=infiniteRepeatable(tween(1250,easing=LinearEasing),RepeatMode.Restart),
        label="shimmerShift"
    )
    val shape=RoundedCornerShape(cornerDp.dp)
    clip(shape)
        .background(ObsidianTokens.ShimmerBase)
        .border(1.dp,ObsidianTokens.MicroBorder,shape)
        .drawWithContent{
            drawContent()
            val x=size.width*shift
            drawRect(
                Brush.linearGradient(
                    colors=listOf(Color.Transparent,ObsidianTokens.ShimmerHighlight.copy(alpha=0.72f),Color.Transparent),
                    start=Offset(x-size.width*0.4f,0f),
                    end=Offset(x+size.width*0.4f,size.height)
                )
            )
        }
}

fun timeOfDayGreeting(hour:Int=LocalTime.now().hour):String=when(hour){
    in 5..11->"Доброе утро"
    in 12..17->"Добрый день"
    in 18..22->"Добрый вечер"
    else->"Доброй ночи"
}
