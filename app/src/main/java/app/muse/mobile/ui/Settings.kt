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
import coil.imageLoader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

@Composable
fun Group(label:String,body:@Composable ColumnScope.()->Unit){
    Column(Modifier.appear()){
    Text(label,style=title.copy(fontSize=18.sp),modifier=Modifier.padding(top=16.dp,bottom=11.dp))
    Column(Modifier.fillMaxWidth().surface(24,panel.copy(.68f)).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=body)
    }
}

@Composable
private fun Setting(label:String,detail:String,action:(()->Unit)?=null,end:@Composable ()->Unit={}){
    Row(Modifier.fillMaxWidth().then(if(action!=null)Modifier.bounce(label,action) else Modifier),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.weight(1f)){
            Text(label,fontWeight=FontWeight.Bold,fontSize=15.sp)
            Text(detail,color=muted,fontSize=13.sp,lineHeight=18.sp)
        }
        end()
    }
}

@Composable
private fun Pill(label:String,action:()->Unit){
    Text(label,Modifier.surface(24,purple.copy(.24f)).bounce(label,action).padding(horizontal=16.dp,vertical=11.dp),
        fontWeight=FontWeight.Bold,color=Color.White,fontSize=14.sp)
}

@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable
fun Settings(vm:PlayerModel){
    var page by rememberSaveable{mutableIntStateOf(0)}
    Chips(listOf("Внешний вид","Плеер","Звук и сеть","О проекте"),page){page=it}
    // early return must stay outside key{}: returning from inside the inline key group
    // leaves the Compose group open ("Start/end imbalance") and crashes the app
    if(page<2){key(page){Customize(page)};return}
    if(page==3){key(page){Rise(0){AboutProject()}};return}
    val context=LocalContext.current
    val loader=context.imageLoader
    val scope=rememberCoroutineScope()
    val low by vm.economy.collectAsStateWithLifecycle()
    val fade by vm.fade.collectAsStateWithLifecycle()
    val crossfade by vm.crossfade.collectAsStateWithLifecycle()
    val normalize by vm.normalize.collectAsStateWithLifecycle()
    val autoCache by vm.autoCacheLikes.collectAsStateWithLifecycle()
    val maxCacheMb by vm.maxCacheMb.collectAsStateWithLifecycle()
    val connected by vm.connected.collectAsStateWithLifecycle()
    var confirm by rememberSaveable{mutableStateOf(false)}
    var network by remember{mutableStateOf("")}
    var size by remember{mutableStateOf("Подсчёт…")}
    var busy by remember{mutableStateOf(false)}
    fun measure(clear:Boolean){
        busy=true
        scope.launch{
            try {
                if(clear)vm.clearLinks()
                size=withContext(Dispatchers.IO){
                    if(clear){loader.diskCache?.clear();loader.memoryCache?.clear()}
                    val disk=loader.diskCache?.size?:0L
                    val ram=loader.memoryCache?.size?:0
                    "%.1f МБ на диске · %.1f МБ в памяти".format(disk/1048576.0,ram/1048576.0)
                }
                if(clear)vm.message.value="Кэш очищен"
            }catch(e:java.io.IOException){size="Не удалось открыть кэш"}
            finally{busy=false}
        }
    }
    LaunchedEffect(loader){measure(false)}
    val v=LocalStyle.current
    val save=LocalSave.current
    val silent by vm.silence.collectAsStateWithLifecycle()
    val sponsor by vm.sponsor.collectAsStateWithLifecycle()
    Group("Источники"){
        Chips(listOf("Авто","Только музыка"),if(v.musicOnly)1 else 0){save(v.copy(musicOnly=it==1))}
        Text(if(v.musicOnly)"Только треки от 1 до 10 минут" else "Автоподбор записи и резервного потока",fontSize=13.sp,color=muted)
        Toggle("Пропуск тишины",silent){vm.option("silence",vm.silence)}
        Toggle("Пропуск рекламных вставок",sponsor){vm.option("sponsor",vm.sponsor)}
    }
    Group("Аудио и качество"){
        Text("Приоритет битрейта",fontWeight=FontWeight.ExtraBold)
        Chips(listOf("Максимальный","Экономия трафика"),if(low)1 else 0){vm.quality(it==1)}
        Text("Применяется к доступным вариантам качества со следующего трека.",fontSize=12.sp,color=muted)
        Text("Плавный переход  ·  ${if(crossfade==0)"Выкл." else "$crossfade сек"}",fontWeight=FontWeight.ExtraBold,modifier=Modifier.padding(top=6.dp))
        Slider(
            value=crossfade.toFloat(),
            onValueChange={vm.setCrossfade(it.roundToInt())},
            valueRange=0f..8f,
            steps=7,
            colors=SliderDefaults.colors(thumbColor=Color.White,activeTrackColor=mint,inactiveTrackColor=Color.White.copy(.18f))
        )
        Toggle("Выравнивание громкости",normalize){vm.option("normalize",vm.normalize)}
        Setting("Плавная пауза","Для кнопок в приложении",{vm.setFade(!fade)}){
            val offset by animateDpAsState(if(fade)21.dp else 3.dp,spring(.7f,440f),label="toggle")
            Box(Modifier.size(46.dp,28.dp).background(if(fade)mint else muted,CircleShape)){
                Box(Modifier.offset(offset,3.dp).size(22.dp).background(ink,CircleShape))
            }
        }
    }

    Group("Кэш и память"){
        Toggle("Кэшировать избранные файлы с устройства",autoCache){vm.option("autoCacheLikes",vm.autoCacheLikes)}
        Text("Максимальный размер кэша",fontWeight=FontWeight.ExtraBold,modifier=Modifier.padding(top=4.dp))
        val limitIdx=app.muse.mobile.playback.SmartOfflineManager.limitOptionsMb.indexOf(maxCacheMb).coerceAtLeast(0)
        Chips(app.muse.mobile.playback.SmartOfflineManager.limitLabels,limitIdx){idx->
            vm.setMaxCacheMb(app.muse.mobile.playback.SmartOfflineManager.limitOptionsMb[idx])
        }
        Setting("Обложки",size)
        Setting("Ссылки","Известных адресов для очистки — "+vm.linkCount()+". Размер в байтах недоступен.")
        if(!busy)Pill("Очистить кэш"){confirm=true}
    }
    Group("Состояние"){
        Setting("Плеер",if(connected)"Сессия подключена" else "Нет подключения к сервису"){
            Box(Modifier.size(10.dp).background(if(connected)mint else muted,CircleShape))
        }
        Pill("Проверить соединение"){
            val manager=context.getSystemService(ConnectivityManager::class.java)
            val caps=manager?.getNetworkCapabilities(manager.activeNetwork)
            network=if(caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true)
                "Android подтверждает доступ в интернет" else "Нет подтверждённого доступа в интернет"
        }
        if(network.isNotEmpty())Text(network,color=muted,fontSize=13.sp)
    }
    if(confirm)androidx.compose.ui.window.Dialog(onDismissRequest={confirm=false}){
        Column(Modifier.surface(24).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Text("Очистить кэш?",style=title)
            Text("Удалим временные обложки и известные ссылки. Файлы, плейлисты и история сохранятся.",color=muted)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Pill("Отмена"){confirm=false}
                Pill("Очистить"){confirm=false;vm.clearOfflineCache();measure(true)}
            }
        }
    }
}
