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

import android.hardware.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable
fun Modifier.appear(index:Int=0):Modifier{
    if(!LocalStyle.current.reveal)return this
    val enter=remember{Animatable(0f)}
    val visibility=remember{mutableFloatStateOf(1f)}
    val window=LocalView.current
    LaunchedEffect(Unit){
        delay(index.coerceIn(0,5)*26L)
        enter.animateTo(1f,tween(330))
    }
    return onGloballyPositioned{node->
        visibility.floatValue=revealFraction(window.height,node.positionInWindow().y.roundToInt(),
            minOf(node.size.height.toFloat(),window.height*.145f))
    }.graphicsLayer{
        val p=enter.value*visibility.floatValue
        alpha=.22f+.78f*p
        scaleX=.95f+.05f*p;scaleY=scaleX
        translationY=(1-p)*22.dp.toPx()
    }
}

val Steps=GenericShape{size,_->
    val w=size.width;val h=size.height;val u=minOf(10f,size.minDimension/6)
    moveTo(2*u,0f)
    lineTo(w-2*u,0f);lineTo(w-2*u,u);lineTo(w-u,u);lineTo(w-u,2*u);lineTo(w,2*u)
    lineTo(w,h-2*u);lineTo(w-u,h-2*u);lineTo(w-u,h-u);lineTo(w-2*u,h-u);lineTo(w-2*u,h)
    lineTo(2*u,h);lineTo(2*u,h-u);lineTo(u,h-u);lineTo(u,h-2*u);lineTo(0f,h-2*u)
    lineTo(0f,2*u);lineTo(u,2*u);lineTo(u,u);lineTo(2*u,u);close()
}

private val marks=listOf(
    listOf(8,28,62,127,99,107,107),listOf(60,66,66,66,60,6,3),listOf(31,17,17,17,115,119,6),
    listOf(82,82,82,81,81,81,81),listOf(28,34,34,28,62,65,65),
    listOf(119,119,119,0,119,119,119),listOf(28,107,65,93,65,107,28))
@Composable fun PixelMark(i:Int,color:Color){
    Canvas(Modifier.size(21.dp)){
        val u=size.width/7
        marks[i].forEachIndexed{y,row->repeat(7){x->
            if(row and (64 shr x)!=0)drawRect(color,Offset(u*x,u*y),Size(u,u))
        }}
    }
}

internal fun tiltStep(current:Float,delta:Float,elapsed:Float):Float{
    val wrapped=atan2(sin(delta),cos(delta))
    val target=(wrapped*24f).coerceIn(-10f,10f)
    return current+(target-current)*(1f-exp(-elapsed.coerceIn(0f,.12f)*12f))
}

@Composable
fun rememberTilt(enabled:Boolean):State<Offset>{
    val tilt=remember{mutableStateOf(Offset.Zero)}
    val manager=LocalContext.current.getSystemService(SensorManager::class.java)
    val view=LocalView.current
    LifecycleResumeEffect(enabled,manager){
        val sensor=manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener=object:SensorEventListener{
            val matrix=FloatArray(9)
            val rotated=FloatArray(9)
            val angles=FloatArray(3)
            var last=0L
            var start=Offset.Zero
            override fun onAccuracyChanged(s:Sensor?,a:Int){}
            override fun onSensorChanged(e:SensorEvent){
                SensorManager.getRotationMatrixFromVector(matrix,e.values)
                val axes=when(view.display?.rotation){
                    1->SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    2->SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    3->SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else->SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(matrix,axes.first,axes.second,rotated)
                SensorManager.getOrientation(rotated,angles)
                if(last==0L)start=Offset(angles[2],angles[1])
                val dt=(e.timestamp-last)*1e-9f
                last=e.timestamp
                val old=tilt.value
                tilt.value=Offset(tiltStep(old.x,angles[2]-start.x,dt),tiltStep(old.y,angles[1]-start.y,dt))
            }
        }
        if(enabled && sensor!=null)manager.registerListener(listener,sensor,10000)
        onPauseOrDispose{manager?.unregisterListener(listener);tilt.value=Offset.Zero}
    }
    return tilt
}
