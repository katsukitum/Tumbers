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


fun trackTime(seconds:Long):String=if(seconds<3600)"%d:%02d".format(seconds/60,seconds%60)
    else "%d:%02d:%02d".format(seconds/3600,seconds%3600/60,seconds%60)

@Composable fun HomeWash(color:Color){
    Canvas(Modifier.fillMaxWidth().height(360.dp)){
        drawRect(Brush.radialGradient(listOf(color.copy(.105f),Color.Transparent),Offset(size.width*.18f,0f),size.height))
    }
}

@Composable fun HomeHeading(search:()->Unit,settings:()->Unit,library:()->Unit,state:LazyListState,reveal:Boolean){
    val greeting=remember{timeOfDayGreeting()}
    Row(Modifier.fillMaxWidth().headerMotion(state,reveal).padding(bottom=10.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).bounce("Моя музыка",library).padding(vertical=4.dp)){
            Text(greeting,style=title.copy(fontSize=24.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=(-.5).sp),maxLines=1,softWrap=false)
        }
        Press("История",library,Modifier.size(40.dp).background(ObsidianTokens.SurfaceLevel1,CircleShape).border(1.dp,ObsidianTokens.MicroBorder,CircleShape)){ToolIcon("history",Color.White)}
        Spacer(Modifier.width(8.dp))
        Press("Поиск",search,Modifier.size(40.dp).background(ObsidianTokens.SurfaceLevel1,CircleShape).border(1.dp,ObsidianTokens.MicroBorder,CircleShape)){Icon(Icons.Default.Search,null,Modifier.size(22.dp))}
        Spacer(Modifier.width(8.dp))
        Press("Настройки",settings,Modifier.size(40.dp).background(ObsidianTokens.SurfaceLevel1,CircleShape).border(1.dp,ObsidianTokens.MicroBorder,CircleShape)){Mark(6,Color.White)}
    }
}

@Composable fun ChannelTabs(filter:Int,select:(Int)->Unit){
    Row(Modifier.padding(bottom=6.dp).clip(CircleShape).background(Color.White.copy(.063f)).padding(4.dp),
        horizontalArrangement=Arrangement.spacedBy(3.dp)){
        channels.forEachIndexed{i,name->
            val fill by animateColorAsState(if(i==filter) Color.White else Color.Transparent,tween(220),label="channel")
            Text(name,modifier=Modifier.clip(CircleShape).background(fill).bounce(name){select(i)}.padding(horizontal=16.dp,vertical=8.dp),
                fontSize=14.sp,fontWeight=FontWeight.Bold,color=if(i==filter)Color.Black else Color.White.copy(.72f))
        }
    }
}

@Composable fun BoxScope.PlaybackNotice(vm:PlayerModel){
    val error by PlaybackReport.error.collectAsStateWithLifecycle()
    val why=error ?: return
    val code=Regex("""\b[45]\d\d\b""").find(why)?.value
    val description=when{
        why.contains("UnknownHost",true) || why.contains("ConnectException")->"Проверьте подключение к сети"
        why.contains("timeout",true)->"Сервер долго не отвечает"
        code!=null -> "Источник не ответил · HTTP $code"
        else -> why.take(100)
    }
    Column(Modifier.align(Alignment.TopCenter).padding(10.dp).fillMaxWidth()
        .shadow(12.dp,tile).background(Color(0xff20212a),tile).border(1.dp,Color.White.copy(.12f),tile).padding(start=16.dp,end=8.dp,bottom=4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("Не удалось запустить трек",Modifier.weight(1f),fontSize=16.sp)
            Press("Закрыть сообщение",{PlaybackReport.error.value=null}){Icon(Icons.Default.Close,null)}
        }
        Text(description,color=Color.White.copy(.7f),fontWeight=FontWeight.Medium,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        Row{
            Text("Повторить",Modifier.bounce("Повторить",vm::retryPlayback).padding(vertical=14.dp),color=mint,fontSize=14.sp)
            val state=vm.now.collectAsStateWithLifecycle()
            val more by remember{derivedStateOf{state.value.queue.size>1}}
            if(more)Text("Следующий",Modifier.padding(start=20.dp).bounce("Следующий"){
                PlaybackReport.error.value=null;vm.next()
            }.padding(vertical=14.dp),fontSize=14.sp)
        }
    }
}

@Composable fun QueueTrack(e:Entry,index:Int,current:Int,vm:PlayerModel,open:()->Unit){
    val active=index==current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
        .background(if(active)mint.copy(.10f) else Color.Transparent)
        .bounce(e.title){if(!active)vm.jump(index);open()}.padding(start=6.dp,top=6.dp,bottom=6.dp),
        verticalAlignment=Alignment.CenterVertically){
        Cover(e,Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)))
        Column(Modifier.weight(1f).padding(horizontal=10.dp)){
            Text(e.title,fontSize=15.sp,color=if(active)mint else Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(e.by+if(e.seconds>0)"  ·  "+trackTime(e.seconds) else "",fontSize=12.sp,color=muted,
                fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        if(active)Box(Modifier.padding(end=16.dp)){ToolIcon("eq",mint)}
        else{
            if(index>current+1)Press("Играть следующим",{vm.moveNext(index)},Modifier.size(40.dp)){
                Icon(Icons.Default.KeyboardArrowUp,null)
            }
            Press("Убрать из очереди",{vm.removeQueued(index)},Modifier.size(40.dp)){
                Icon(Icons.Default.Close,null,Modifier.size(19.dp),tint=muted)
            }
        }
    }
}
