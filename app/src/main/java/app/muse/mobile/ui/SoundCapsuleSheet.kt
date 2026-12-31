package app.muse.mobile.ui

import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import androidx.core.content.FileProvider
import app.muse.mobile.domain.*
import java.io.File
import java.io.FileOutputStream

/** Renders a 1080x1920 vertical Sound Capsule summary card for Telegram/Stories sharing. */
fun createSoundCapsuleBitmap(stats:CapsuleStats,accentInt:Int):Bitmap{
    val w=1080;val h=1920
    val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bmp)
    val bg=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),
            intArrayOf(Color.parseColor("#0A0A0C"),Color.argb(255,Color.red(accentInt)/4,Color.green(accentInt)/4,Color.blue(accentInt)/4),Color.parseColor("#0A0A0C")),
            floatArrayOf(0f,0.45f,1f),Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),bg)

    val titlePaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.WHITE;textSize=78f;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
    }
    val subPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.parseColor("#9E9EA9");textSize=38f
    }
    val statPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=accentInt;textSize=96f;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
    }
    val itemPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.WHITE;textSize=42f;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
    }

    canvas.drawText("Капсула звука",96f,210f,titlePaint)
    val periodLabel=if(stats.periodDays<=7)"Итоги за 7 дней" else "Итоги за 30 дней"
    canvas.drawText(periodLabel,96f,275f,subPaint)

    val hours=stats.totalMinutes/60
    val mins=stats.totalMinutes%60
    val timeText=if(hours>0)"${hours} ч ${mins} мин" else "${mins} мин"
    canvas.drawText(timeText,96f,450f,statPaint)
    canvas.drawText("Индекс открытий: ${stats.discoveryPercent}%",96f,525f,subPaint)

    var y=670f
    canvas.drawText("Топ артистов",96f,y,subPaint);y+=64f
    stats.topArtists.take(5).forEachIndexed{i,(name,count)->
        canvas.drawText("${i+1}. ${name.take(28)} ($count)",96f,y,itemPaint)
        y+=64f
    }
    y+=50f
    canvas.drawText("Топ треков",96f,y,subPaint);y+=64f
    stats.topTracks.take(5).forEachIndexed{i,(name,count)->
        canvas.drawText("${i+1}. ${name.take(30)} ($count)",96f,y,itemPaint)
        y+=64f
    }

    val brand=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.WHITE;textSize=44f;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD);textAlign=Paint.Align.CENTER
    }
    canvas.drawText("Tumbers 6.0",w/2f,h-130f,brand)
    return bmp
}

fun shareSoundCapsuleCard(context:Context,stats:CapsuleStats,accentInt:Int){
    runCatching{
        val bmp=createSoundCapsuleBitmap(stats,accentInt)
        val dir=File(context.cacheDir,"quotes").apply{mkdirs()}
        val file=File(dir,"tumbers_capsule.png")
        FileOutputStream(file).use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
        bmp.recycle()
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.files",file)
        val send=Intent(Intent.ACTION_SEND).apply{
            type="image/png"
            putExtra(Intent.EXTRA_STREAM,uri)
            putExtra(Intent.EXTRA_TEXT,"Моя капсула звука в Tumbers 6.0")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send,"Поделиться капсулой"))
    }
}

@Composable
fun SoundCapsuleSheet(events:List<ListenEvent>,onDismiss:()->Unit){
    var period by remember{mutableIntStateOf(0)} // 0 = week, 1 = month
    val days=if(period==0) 7 else 30
    val stats=remember(events,days){SoundCapsuleEngine.compute(events,days)}
    val context=LocalContext.current
    val accent=LocalAccent.current

    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter){
            Box(Modifier.matchParentSize().background(ComposeColor.Black.copy(.65f)).clickable{onDismiss()})
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(.86f)
                    .clip(RoundedCornerShape(topStart=28.dp,topEnd=28.dp))
                    .background(ObsidianTokens.Background)
                    .border(1.dp,ObsidianTokens.MicroBorder,RoundedCornerShape(topStart=28.dp,topEnd=28.dp))
                    .padding(horizontal=20.dp,vertical=16.dp)
            ){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("Капсула звука",style=title.copy(fontSize=24.sp,fontWeight=FontWeight.Black))
                        Text("100% локальная статистика на устройстве",fontSize=12.sp,color=ObsidianTokens.TextSecondary)
                    }
                    Press("Закрыть",onDismiss){Icon(Icons.Default.Close,null)}
                }
                Spacer(Modifier.height(10.dp))
                Chips(listOf("За неделю","За месяц"),period){period=it}
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ObsidianTokens.SurfaceLevel1).border(1.dp,ObsidianTokens.MicroBorder,RoundedCornerShape(14.dp)).padding(14.dp)){
                            val h=stats.totalMinutes/60;val m=stats.totalMinutes%60
                            Text(if(h>0)"${h}ч ${m}м" else "${m} мин",style=title.copy(fontSize=22.sp),color=mint)
                            Text("Прослушано",fontSize=12.sp,color=ObsidianTokens.TextSecondary)
                        }
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ObsidianTokens.SurfaceLevel1).border(1.dp,ObsidianTokens.MicroBorder,RoundedCornerShape(14.dp)).padding(14.dp)){
                            Text("${stats.discoveryPercent}%",style=title.copy(fontSize=22.sp),color=ComposeColor.White)
                            Text("Индекс открытий",fontSize=12.sp,color=ObsidianTokens.TextSecondary)
                        }
                    }
                    Text("Топ-5 артистов",style=title.copy(fontSize=17.sp))
                    if(stats.topArtists.isEmpty()) Text("Послушайте пару треков, чтобы собрать статистику",color=ObsidianTokens.TextSecondary,fontSize=13.sp)
                    stats.topArtists.forEachIndexed{i,(name,count)->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ObsidianTokens.SurfaceLevel1).padding(horizontal=14.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
                            Text("${i+1}",color=mint,fontWeight=FontWeight.Black,modifier=Modifier.width(24.dp))
                            Text(name,Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.ExtraBold,maxLines=1)
                            Text("$count×",fontSize=12.sp,color=ObsidianTokens.TextSecondary)
                        }
                    }
                    Text("Топ-5 треков",style=title.copy(fontSize=17.sp))
                    if(stats.topTracks.isEmpty()) Text("Пока нет данных за этот период",color=ObsidianTokens.TextSecondary,fontSize=13.sp)
                    stats.topTracks.forEachIndexed{i,(name,count)->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ObsidianTokens.SurfaceLevel1).padding(horizontal=14.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
                            Text("${i+1}",color=mint,fontWeight=FontWeight.Black,modifier=Modifier.width(24.dp))
                            Text(name,Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.ExtraBold,maxLines=1)
                            Text("$count×",fontSize=12.sp,color=ObsidianTokens.TextSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().clip(CircleShape).background(mint)
                        .bounce("Поделиться карточкой"){shareSoundCapsuleCard(context,stats,accent.toArgb())}
                        .padding(vertical=14.dp),
                    contentAlignment=Alignment.Center
                ){
                    Text("Поделиться карточкой (1080×1920)",color=ink,fontWeight=FontWeight.Black,fontSize=14.sp)
                }
            }
        }
    }
}
