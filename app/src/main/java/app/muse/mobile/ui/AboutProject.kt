package app.muse.mobile.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.*

// Canonical 16x10 pixel matrix for Claude Code mascot (Claw'd, #D97757)
internal val clawdMatrix=listOf(
    "..XXXXXXXXXXXX..",
    "..XXXXXXXXXXXX..",
    "..XX.XXXXXX.XX..",
    "..XX.XXXXXX.XX..",
    "XXXXXXXXXXXXXXXX",
    "XXXXXXXXXXXXXXXX",
    "..XXXXXXXXXXXX..",
    "..XXXXXXXXXXXX..",
    "...XX.XX.XX.XX..",
    "...XX.XX.XX.XX.."
)

internal val clawdPhrases=listOf(
    "Компилирую биты...",
    "Моя волна настроена!",
    "Tumbers 4.0 готов!"
)

private val pixelNote=listOf(
    "..XX",
    "..X.",
    "XXX.",
    "XX.."
)

@Composable
fun Cat(){
    ClawdMascot(showBubble=false)
}

@Composable
fun ClawdMascot(showBubble:Boolean=true){
    val phase by rememberInfiniteTransition(label="clawd").animateFloat(
        0f,1f,infiniteRepeatable(tween(3800,easing=LinearEasing)),label="idle"
    )
    val jump=remember{Animatable(1f)}
    var phraseIndex by remember{mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    val haptic=LocalHapticFeedback.current

    Column(horizontalAlignment=Alignment.CenterHorizontally){
        if(showBubble){
            Box(
                Modifier.padding(bottom=8.dp)
                    .background(Color(0xff25222b),RoundedCornerShape(14.dp))
                    .border(1.dp,Color(0xffD97757).copy(.55f),RoundedCornerShape(14.dp))
                    .padding(horizontal=14.dp,vertical=7.dp)
            ){
                Text(clawdPhrases[phraseIndex],fontSize=12.sp,fontWeight=FontWeight.ExtraBold,color=Color(0xffffd6c7))
            }
        }
        Canvas(
            Modifier.size(136.dp,108.dp)
                .semantics{contentDescription="Погладить Claw'd"}
                .bounce("Погладить Claw'd"){
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    phraseIndex=(phraseIndex+1)%clawdPhrases.size
                    scope.launch{jump.snapTo(0f);jump.animateTo(1f,tween(820,easing=LinearEasing))}
                }
        ){
            val u=floor(minOf(size.width/20f,size.height/14f)).coerceAtLeast(1f)
            val t=jump.value
            val swayX=sin(phase*2f*PI.toFloat())*u*0.45f
            val hopY=-4.5f*u*sin(PI.toFloat()*(t*2f).coerceAtMost(1f))
            val x0=(size.width-16*u)/2f+swayX
            val y0=(size.height-10*u)/2f+u+hopY

            val terracotta=Color(0xffD97757)
            val eyeColor=Color(0xff141218)
            val blink=phase in 0.72f..0.76f || phase in 0.80f..0.83f
            val stepPhase=((phase*8f).toInt())%2

            clawdMatrix.forEachIndexed{y,row->
                row.forEachIndexed{x,ch->
                    val isEyeSlot=(y==2 || y==3) && (x==4 || x==11)
                    if(ch=='X'){
                        val legShift=if(y>=8){
                            val isLeftPair=x in 3..7
                            if((stepPhase==0)==isLeftPair) -u*0.35f else 0f
                        } else 0f
                        drawRect(terracotta,Offset(x0+x*u,y0+y*u+legShift),Size(u+0.5f,u+0.5f))
                    } else if(isEyeSlot){
                        // 2x2 eyes: blink fills with terracotta
                        val c=if(blink) terracotta else eyeColor
                        drawRect(c,Offset(x0+x*u,y0+y*u),Size(u+0.5f,u+0.5f))
                    }
                }
            }

            // Pixel musical notes floating up when tapped
            if(t<1f){
                val noteAlpha=(1f-t).coerceIn(0f,1f)
                val noteColor=Color(0xffD97757).copy(alpha=noteAlpha)
                val nx=x0+13.5f*u
                val ny=y0-2f*u-(t*5.5f*u)
                pixelNote.forEachIndexed{py,prow->
                    prow.forEachIndexed{px,pch->
                        if(pch=='X')drawRect(noteColor,Offset(nx+px*(u*0.65f),ny+py*(u*0.65f)),Size(u*0.65f,u*0.65f))
                    }
                }
            }
        }
    }
}

@Composable
fun AboutProject(){
    val context=LocalContext.current
    val shape=RoundedCornerShape(22.dp)
    val address="mekh11@inbox.ru"
    Text("О проекте",style=title,modifier=Modifier.padding(top=28.dp,bottom=12.dp))
    Column(
        Modifier.fillMaxWidth().background(Color(0xff19191f),shape)
            .border(1.dp,Color.White.copy(.09f),shape).padding(18.dp),
        horizontalAlignment=Alignment.CenterHorizontally
    ){
        ClawdMascot(showBubble=true)
        Text("Tumbers 4.0",style=title.copy(fontWeight=FontWeight.Black,fontSize=24.sp),modifier=Modifier.padding(top=6.dp))
        Text(
            "Музыкальный плеер нового поколения без рекламы и границ",
            Modifier.padding(vertical=10.dp),fontSize=14.sp,color=muted,textAlign=TextAlign.Center
        )
        Text(
            "Сделал: $address",
            color=Color(0xffffd6c7),
            fontSize=14.sp,
            fontWeight=FontWeight.ExtraBold,
            modifier=Modifier.background(Color(0xff38241e),CircleShape)
                .border(1.dp,Color(0xffD97757).copy(.45f),CircleShape)
                .bounce("Скопировать почту"){
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Email",address))
                    Toast.makeText(context,"Почта скопирована",Toast.LENGTH_SHORT).show()
                }.padding(horizontal=16.dp,vertical=12.dp)
        )
        Text(
            "Подборки построены по архитектуре MetaBrainz Troi (troi-recommendation-playground)",
            Modifier.padding(top=14.dp),fontSize=12.sp,color=muted,textAlign=TextAlign.Center
        )
    }
}
