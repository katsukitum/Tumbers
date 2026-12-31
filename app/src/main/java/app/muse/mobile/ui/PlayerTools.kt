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
import android.content.Intent
import android.net.Uri
import app.muse.mobile.playback.Sleep
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun ToolIcon(kind:String,tint:Color=Color.White){
    Canvas(Modifier.size(24.dp)){
        scale(size.width/24f,pivot=Offset.Zero){
            fun line(x:Int,y:Int,u:Int,v:Int)=drawLine(tint,Offset(x.toFloat(),y.toFloat()),Offset(u.toFloat(),v.toFloat()),1.7f,StrokeCap.Round)
            val stroke=Stroke(1.7f,cap=StrokeCap.Round)
            when(kind){
                "queue"->for(y in listOf(5,12,19)){line(8,y,21,y);drawCircle(tint,1.35f,Offset(3f,y.toFloat()))}
                "eq"->for(i in 0..4){val h=listOf(3,7,10,5,3)[i];line(4+i*4,12-h,4+i*4,12+h)}
                "more"->repeat(3){drawCircle(tint,1.8f,Offset(4f+it*8f,12f))}
                "save"->{line(12,3,12,16);line(7,11,12,16);line(12,16,17,11);line(5,20,19,20)}
                "timer"->{drawCircle(tint,8f,Offset(12f,14f),style=stroke);line(10,2,14,2);line(12,14,15,10);line(18,7,20,5)}
                "lyrics"->{line(2,5,12,5);line(7,5,7,16);line(14,10,22,10);line(12,15,22,15);line(5,20,22,20)}
                "tune"->{line(3,7,13,7);line(19,7,21,7);line(3,17,5,17);line(11,17,21,17)
                    for(i in 0..1)drawCircle(tint,3f,Offset(16f-i*8,7f+i*10),style=stroke)}
                "history"->{drawArc(tint,-155f,300f,false,Offset(3f,3f),Size(18f,18f),style=stroke);line(1,6,4,10);line(4,10,8,7);line(12,7,12,12);line(12,12,15,15)}
                "device"->{drawRoundRect(tint,Offset(2f,3f),Size(20f,13f),CornerRadius(3f),style=stroke);line(8,21,15,21);line(12,16,12,21);line(6,7,6,9)}
                "share"->{line(12,14,12,2);line(7,7,12,2);line(12,2,17,7);line(3,12,3,21);line(3,21,21,21);line(21,21,21,12)}
                "reject"->{drawArc(tint,-110f,120f,false,Offset(3f,4f),Size(18f,16f),style=stroke);line(20,14,13,21);line(13,21,3,11);line(3,11,3,7);line(2,2,22,22)}
            }
        }
    }
}

@Composable
fun PlayerHeader(text:Boolean,down:()->Unit,queue:()->Unit,wave:Boolean=false){
    Row(Modifier.fillMaxWidth().height(52.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
        Press("Свернуть",down){Glyph("down")}
        Text(if(text)"ТЕКСТ ПЕСНИ" else if(wave)"МОЯ ВОЛНА" else "СЕЙЧАС ИГРАЕТ",fontSize=12.sp,letterSpacing=1.8.sp,fontWeight=FontWeight.Bold)
        Press("Очередь",queue){ToolIcon("queue")}
    }
}

fun shareTrack(context:android.content.Context,e:Entry){
            val send=Intent(Intent.ACTION_SEND)
            if(e.source==Source.Local){
                send.type="audio/*";send.putExtra(Intent.EXTRA_STREAM,Uri.parse(e.url))
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }else{
                send.type="text/plain";send.putExtra(Intent.EXTRA_TEXT,e.title+" · "+e.by+"\n"+e.url)
            }
            runCatching{context.startActivity(Intent.createChooser(send,"Поделиться"))}
}

@Composable
fun Reject(e:Entry,vm:PlayerModel){
    val scope=rememberCoroutineScope()
    val shake=remember(e.url){Animatable(0f)}
    Press("Не рекомендовать",{
        if(!shake.isRunning)scope.launch{
            shake.snapTo(0f);shake.animateTo(1f,tween(290,easing=LinearEasing));vm.dislike(e)
        }
    }){Box(Modifier.graphicsLayer{translationX=6.dp.toPx()*sin(4*PI.toFloat()*shake.value)}){ToolIcon("reject")}}
}

@Composable
private fun Action(text:String,click:()->Unit){
    Text(text,Modifier.fillMaxWidth().bounce(text,click).padding(vertical=13.dp),fontWeight=FontWeight.Bold)
}

@Composable
fun PlayerDialog(page:String,e:Entry,vm:PlayerModel,state:State<Now>,open:(String)->Unit){
    val queue by remember{derivedStateOf{state.value.queue}}
    val position by remember{derivedStateOf{state.value.index}}
    val history by vm.history.collectAsStateWithLifecycle()
    val liked by vm.liked.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val low by vm.economy.collectAsStateWithLifecycle()
    val wave by vm.autoWave.collectAsStateWithLifecycle()
    val shuffle by vm.shuffle.collectAsStateWithLifecycle()
    val timer by Sleep.deadline.collectAsStateWithLifecycle()
    var name by remember{mutableStateOf("")}
    val rise=remember{Animatable(0f)}
    LaunchedEffect(Unit){rise.animateTo(1f,spring(.84f,360f))}
    Dialog({open("")},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter){
            Box(Modifier.matchParentSize().clickable{open("")})
            Column(Modifier.fillMaxWidth().fillMaxHeight(.72f).graphicsLayer{translationY=(1-rise.value)*size.height}
                .clip(RoundedCornerShape(topStart=30.dp,topEnd=30.dp))
                .background(Brush.verticalGradient(listOf(lerp(ink,LocalAccent.current,.12f).copy(.96f),ink.copy(.99f))))
                .border(1.dp,Color.White.copy(.1f),RoundedCornerShape(topStart=30.dp,topEnd=30.dp))
                .padding(horizontal=20.dp,vertical=10.dp)){
                Box(Modifier.fillMaxWidth().height(24.dp).pointerInput(page){
                    var dy=0f
                    detectVerticalDragGestures(onDragStart={dy=0f},onDragEnd={if(dy>32.dp.toPx())open("")}){change,d->change.consume();dy+=d}
                },contentAlignment=Alignment.Center){
                    Spacer(Modifier.size(38.dp,4.dp).background(Color.White.copy(.38f),CircleShape))
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(page,style=title,modifier=Modifier.weight(1f))
                    Press("Закрыть",{open("")}){Icon(Icons.Default.Close,null)}
                }
                key(page){
                    val scroll=rememberLazyListState(if(page=="Очередь" && position>1)position else 0)
                    LazyColumn(Modifier.fillMaxWidth(),state=scroll){
                    when(page){
                        "Ещё"->item{MoreTools(e,vm,open)}
                        "Звук"->item{SoundTools(vm)}
                        "Вид плеера"->item{LookTools()}
                        "Об артисте"->item{
                            Cover(e,Modifier.size(104.dp).clip(CircleShape))
                            Text(e.by,style=title)
                            Action("Найти треки артиста"){open("Артист")}
                        }
                        "Артист"->item{ArtistTracks(e,vm,open)}
                        "Плейлисты"->{
                            item{
                                BasicTextField(name,{name=it.take(56)},singleLine=true,textStyle=LocalTextStyle.current.copy(color=Color.White),
                                    cursorBrush=SolidColor(mint),modifier=Modifier.fillMaxWidth().surface().padding(15.dp),
                                    decorationBox={field->Box{if(name.isEmpty())Text("Новый плейлист",color=muted);field()}})
                                if(name.isNotBlank())Action("Создать и добавить"){vm.addTo(name,e);open("")}
                            }
                            items(lists){label->Action(label){vm.addTo(label,e);open("")}}
                        }
                        "Волна"->item{
                            Text("Моя волна учитывает лайки, историю, фиты и быстрые пропуски.",color=muted)
                            Action("Продолжать очередь · "+if(wave)"вкл." else "выкл."){vm.wave(!wave)}
                            Action("Перемешивание · "+if(shuffle)"вкл." else "выкл."){vm.shuffleMode()}
                            Text("Качество звука",fontWeight=FontWeight.Bold)
                            Chips(listOf("Максимум","Экономия"),if(low)1 else 0){vm.quality(it==1)}
                            Text("Для потоков с несколькими дорожками",color=muted,fontSize=13.sp)
                        }
                        "Таймер сна"->item{
                            Text(when{timer<0->"До конца трека";timer>0->"Остановка через "+((timer-android.os.SystemClock.elapsedRealtime()+59999)/60000)+" мин";else->"Выключен"},color=mint)
                            for(n in listOf(15,30,45,60,-1,0))Action(when(n){0->"Выключить";-1->"В конце трека";else->"$n минут"}){Sleep.set(n);open("")}
                        }
                        else->{
                            val list=if(page=="История")history else queue
                            if(page=="Очередь")item{
                                Toggle("Автоподбор похожих",wave){vm.wave(!wave)}
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                    Text("Трек ${position+1} из ${queue.size}",Modifier.weight(1f),fontSize=14.sp,color=muted)
                                    Press("Перемешать очередь",vm::shuffleMode){Mode(true,if(shuffle)mint else Color.White)}
                                }
                                BasicTextField(name,{name=it.take(56)},singleLine=true,textStyle=LocalTextStyle.current.copy(color=Color.White),cursorBrush=SolidColor(mint),
                                    modifier=Modifier.fillMaxWidth().surface().padding(12.dp),decorationBox={field->Box{if(name.isEmpty())Text("Название плейлиста",color=muted);field()}})
                                if(name.isNotBlank())Action("Сохранить очередь"){vm.saveQueue(name);name=""}
                            }
                            itemsIndexed(list){i,t->
                                if(page=="Очередь")QueueTrack(t,i,position,vm){open("")}
                                else RowTrack(t,liked.any{it.url==t.url},{vm.play(list,i);open("")},{vm.like(t)},false,e.url==t.url)
                            }
                        }
                    }
                }}
            }
        }
    }
}
