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

import app.muse.mobile.playback.Bass

@androidx.annotation.RequiresApi(33)
private class LightField{
    val shader=android.graphics.RuntimeShader("""
        uniform float2 bounds;
        uniform float phase; uniform float drag; uniform float3 arrival; uniform float spread;
        uniform float3 bright;
        uniform float3 muted;
        uniform float3 deep;
        float pool(float2 uv, float2 origin, float radius) {
            float2 d = uv-origin;
            d.y *= bounds.y/bounds.x;
            return 1.0-smoothstep(0.0, radius*spread, length(d));
        }
        half4 main(float2 xy) {
            float2 p=xy/bounds;
            float t=phase;
            float pull=abs(drag);
            float2 finger=float2(.5+sign(drag)*(.57-.74*pull),.40);
            float2 delta=p-finger;
            float force=pull/(.16+dot(delta,delta));
            p+=delta*.16*force;
            p.x+=drag*.35+sin(p.y*10.0+drag*5.0)*pull*.09;
            p.x+=.048*sin(6.0*p.y+2.0*t);
            p.y+=.038*cos(5.0*p.x-t);
            float a=pool(p,float2(.32+.27*sin(t),.27+.14*cos(2.0*t)),.87);
            float b=pool(p,float2(.77+.21*cos(t),.51+.20*sin(t)),.98);
            float c=pool(p,float2(.37+.18*sin(2.0*t),.62+.23*cos(t)),1.38);
            float3 rgb=mix(float3(.028,.03,.046),deep,c);
            rgb=mix(rgb,muted,b*.83);
            rgb=mix(rgb,bright,a*(.77));
            float field=force*.35+pull*(a*b+c*.35);
            rgb=mix(rgb,arrival,smoothstep(.15,1.5,field)*.9);
            return half4(rgb*(1.0-.76*smoothstep(.57,1.08,p.y)),1.0);
        }
    """.trimIndent())
    val paint=android.graphics.Paint().also{it.shader=shader}
    fun color(name:String,c:Color)=shader.setFloatUniform(name,c.red,c.green,c.blue)
}

@androidx.annotation.RequiresApi(33)
@Composable
fun ShaderAura(light:Color,middle:Color,deep:Color,phase:State<Float>,spread:Float,flow:FloatState,arrival:State<Color>):Boolean{
    val field=remember{runCatching{LightField()}.getOrNull()}?:return false
    Canvas(Modifier.fillMaxSize()){
        field.color("bright",light);field.color("muted",middle);field.color("deep",deep)
        field.shader.setFloatUniform("bounds",size.width,size.height)
        field.shader.setFloatUniform("phase",phase.value)
        field.shader.setFloatUniform("drag",flow.floatValue)
        field.color("arrival",arrival.value)
        field.shader.setFloatUniform("spread",spread)
        if(drawContext.canvas.nativeCanvas.isHardwareAccelerated){
            drawIntoCanvas{it.nativeCanvas.drawRect(0f,0f,size.width,size.height,field.paint)}
        }else{
            // Software captures and remote displays can't execute an Android RuntimeShader.
            drawRect(Brush.verticalGradient(listOf(deep,Color(0xff100f18))))
            val t=phase.value
            drawRect(Brush.radialGradient(listOf(light.copy(.82f),Color.Transparent),
                Offset(size.width*(.3f+.18f*cos(t)),size.height*.32f),size.width*1.1f))
            drawRect(Brush.radialGradient(listOf(middle.copy(.74f),Color.Transparent),
                Offset(size.width*(.7f-.16f*cos(t)),size.height*.57f),size.width*.94f))
        }
        drawRect(Color.Black.copy(.42f))
    }
    return true
}

@Composable
fun Orbit(side:Dp,playing:Boolean,tone:Color){
    val style=LocalStyle.current
    val enabled=style.ring!=2
    val turn=remember{Animatable(0f)}
    val strength=animateFloatAsState(if(playing)1f else 0f,tween(580),label="decay")
    LaunchedEffect(playing,enabled){
        while(isActive && enabled && playing){
            turn.animateTo(360f,tween(((360-turn.value)*40000/360).roundToInt().coerceAtLeast(1),easing=LinearEasing))
            turn.snapTo(0f)
        }
    }
    val coords=remember{List(72){val t=it*PI/36;Offset(cos(t).toFloat(),sin(t).toFloat())}}
    Canvas(Modifier.padding(vertical=10.dp).size(side).graphicsLayer{rotationZ=turn.value}){
        if(!enabled)return@Canvas
        val base=size.minDimension*.45f
        val energy=strength.value*.13f
        val light=lerp(tone,Color.White,.52f)
        val dot=1.32.dp.toPx()
        val t=turn.value*PI.toFloat()/15
        coords.forEachIndexed{i,v->
            val r=base*(1+energy*(.035f+.026f*sin(i*PI.toFloat()/9+t)+.017f*cos(i*PI.toFloat()/4-t)))
            val p=center+v*r
            drawCircle(light.copy(.14f+energy*.14f),dot*2.35f,p)
            drawCircle(Color.White.copy(.65f+.35f*strength.value),dot,p)
            if(style.ring==0){
                val q=center+v*(r+base*.052f)
                drawCircle(light.copy(.14f),dot*1.7f,q)
                drawCircle(light.copy(.72f),dot*.68f,q)
            }
        }
    }
}
