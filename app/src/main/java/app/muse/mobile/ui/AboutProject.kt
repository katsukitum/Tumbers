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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.*

private val cat=listOf(
    "....................",
    "....................",
    "...LL.......LL......",
    "...LPL.....LPL......",
    "...LPPLLLLLPPL......",
    "...LPPVVVVVPPL......",
    "..LVVVVVVVVVVVL.....",
    "..LVVEEVVVVEEVL.....",
    "..LVVEEVVVVEEVL.....",
    "..LVPPVVPVVPPVL.....",
    "...LVVVVVVVVVL......",
    "....DDVVVVVVD.......",
    "....DVVVLLVVVD......",
    "....DVVLLLLVVD......",
    "...DVVVLLLLVVVD.....",
    "...DVVVDLLDVVVD.....",
    "...DVVVDVVDVVVD.....",
    "...DLLVDVVDVLLD.....",
    "....DDDDDDDDDD......",
    "...................."
)
private val heart=listOf(".##.##.","#######","#######",".#####.","..###..","...#...")

@Composable
fun Cat(){
    val phase=rememberInfiniteTransition(label="cat").animateFloat(0f,1f,
        infiniteRepeatable(tween(4200,easing=LinearEasing)),label="blink")
    val jump=remember{Animatable(1f)}
    val scope=rememberCoroutineScope()
    Canvas(Modifier.size(116.dp).semantics{contentDescription="Погладить котика"}.bounce("Погладить котика"){
        scope.launch{jump.snapTo(0f);jump.animateTo(1f,tween(850,easing=LinearEasing))}
    }){
        val u=floor(size.minDimension/25f).coerceAtLeast(1f)
        val t=jump.value
        val y0=((size.height-20*u)-4*u*sin(PI*(t*2).coerceAtMost(1f)).toFloat()).roundToInt()
        val x0=((size.width-20*u)/2).roundToInt()
        val violet=Color(0xff7963ae)
        val lilac=Color(0xffc7afff)
        val shade=Color(0xff493866)
        fun pixel(x:Int,y:Int,c:Color){
            drawRect(c,Offset(x0+x*u,y0+y*u),Size(u,u))
        }
        val blink=phase.value in .69f.. .73f || phase.value in .78f.. .81f
        val tip=(sin(phase.value*4*PI)*1.6).roundToInt()
        for(i in 0..5){
            val x=17+(tip*i/5f).roundToInt()
            for(j in 0..1)pixel(x+j,16-i,if(i>=4)lilac else violet)
        }
        for(x in 14..17)pixel(x,17,shade)
        cat.forEachIndexed{y,row->row.forEachIndexed{x,k->
            val color=when(k){
                'V'->violet
                'D'->shade
                'L'->lilac
                'P'->Color(0xffff9cc9)
                'E'->if(blink && y==7)violet else if(!blink && y==7 && x in listOf(5,11))Color.White else Color(0xff211c30)
                else->null
            }
            if(color!=null)pixel(x,y,color)
        }}
        if(t<1f)heart.forEachIndexed{y,row->row.forEachIndexed{x,k->
            if(k=='#')pixel(x+13,y-(t*9).roundToInt(),Color(0xffff79a7).copy((2f-2*t).coerceIn(0f,1f)))
        }}
    }
}

@Composable
fun AboutProject(){
    val context=LocalContext.current
    val shape=RoundedCornerShape(22.dp)
    val address="mekh11@inbox.ru"
    Text("О проекте",style=title,modifier=Modifier.padding(top=28.dp,bottom=12.dp))
    Column(Modifier.fillMaxWidth().background(Color(0xff19191f),shape)
        .border(1.dp,Color.White.copy(.09f),shape).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Cat()
        Text("Tumbers",style=title.copy(fontWeight=FontWeight.ExtraBold,fontSize=23.sp))
        Text("Музыкальный плеер нового поколения без рекламы и границ",
            Modifier.padding(vertical=12.dp),fontSize=14.sp,color=muted,textAlign=TextAlign.Center)
        Text("Сделал: "+address,color=Color(0xffd8c6ff),fontSize=14.sp,
            modifier=Modifier.background(Color(0xff302941),CircleShape).bounce("Скопировать почту"){
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Email",address))
                Toast.makeText(context,"Почта скопирована",Toast.LENGTH_SHORT).show()
            }.padding(horizontal=14.dp,vertical=12.dp))
        Text("Движок подборок построен по архитектуре MetaBrainz Troi (troi-recommendation-playground)",
            Modifier.padding(top=14.dp),fontSize=12.sp,color=muted,textAlign=TextAlign.Center)
        Text("v3.5",color=muted,fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
    }
}
