package app.muse.mobile.ui

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.styleStore by preferencesDataStore("appearance")
val covers=listOf("Квадрат","Круг","Винил","Во всю ширину","Полароид","Стекло")
val sectionNames=listOf("Быстрый старт","Сделано для вас","Микс дня","В тренде","Новая волна","Недавно прослушано")
data class Appearance(
    val layout:Int=1,val theme:Int=1,val accent:Int=0,val radius:Int=1,
    val cover:Int=0,val slider:Int=0,val pulse:Boolean=false,val lyrics:Boolean=true,val blur:Int=2,
    val reveal:Boolean=true,val order:List<Int> = sectionNames.indices.toList(),val hidden:Set<Int> = emptySet(),val ring:Int=2,
    val pixel:Boolean=false,val tilt:Boolean=true,val nav:Boolean=true,val podcasts:Boolean=true,
    val download:Boolean=true,val speed:Boolean=true,val musicOnly:Boolean=false
){
    val corner get()=((radius+1)*8).dp
    val background get()=listOf(Color.Black,ObsidianTokens.Background,Color(0xff12100e))[theme]
    fun color(dynamic:Color)=listOf(dynamic,Color(0xff9381ff),Color(0xff1ed760),Color(0xffff4d4d),Color.White)[accent]
}
val LocalStyle=compositionLocalOf{Appearance()}
val LocalAccent=compositionLocalOf{Color(0xff9381ff)}
val LocalSave=staticCompositionLocalOf<(Appearance)->Unit>{{}}
val LocalArtColor=staticCompositionLocalOf<(Color)->Unit>{{}}

private fun Preferences.readStyle():Appearance{
    fun num(key:String,default:Int,max:Int=2)=(get(intPreferencesKey(key))?:default).coerceIn(0,max)
    fun ids(key:String)=get(stringPreferencesKey(key)).orEmpty().split(",").mapNotNull{it.toIntOrNull()}.filter{it in sectionNames.indices}
    return Appearance(num("layout",1),num("theme",1),num("accent",0,4),num("radius",1),
        num("cover",0,5),num("slider",if(get(intPreferencesKey("wave"))==0)2 else 0),false,num("lyrics",1,1)==1,num("blur",2,4),num("reveal",1,1)==1,
        (ids("order")+sectionNames.indices).distinct(),ids("hidden").toSet(),num("ring31",2),
        num("pixel",0)==1,num("tilt",1)==1,num("nav",1)==1,num("podcasts",1)==1,
        num("download",1)==1,num("speed",1)==1,num("musicOnly",0)==1)
}
@Composable
fun Styled(content:@Composable ()->Unit){
    val context=androidx.compose.ui.platform.LocalContext.current.applicationContext
    val store=context.styleStore
    val scope=rememberCoroutineScope()
    val style by remember(store){store.data.catch{if(it is IOException)emit(emptyPreferences()) else throw it}.map{it.readStyle()}}.collectAsState(Appearance())
    var dynamic by remember{mutableStateOf(Color(0xff9381ff))}
    val save=remember(store){ {v:Appearance->
        scope.launch{store.edit{p->
            fun put(k:String,n:Int){p[intPreferencesKey(k)]=n}
            put("theme",v.theme);put("layout",v.layout);put("accent",v.accent);put("radius",v.radius)
            put("cover",v.cover);put("slider",v.slider);put("pulse",if(v.pulse)1 else 0);put("lyrics",if(v.lyrics)1 else 0)
            fun flag(k:String,b:Boolean)=put(k,if(b)1 else 0)
            flag("pixel",v.pixel);flag("tilt",v.tilt);flag("nav",v.nav);flag("podcasts",v.podcasts)
            flag("download",v.download);flag("speed",v.speed);flag("musicOnly",v.musicOnly)
            put("ring31",v.ring);put("blur",v.blur);put("reveal",if(v.reveal)1 else 0)
            p[stringPreferencesKey("order")]=v.order.joinToString(",")
            p[stringPreferencesKey("hidden")]=v.hidden.joinToString(",")
        }}
        Unit
    }}
    val update=remember{ {c:Color->dynamic=if(c.luminance()<.28f)lerp(c,Color.White,.45f) else c} }
    CompositionLocalProvider(LocalStyle provides style,LocalAccent provides style.color(dynamic),LocalSave provides save,LocalArtColor provides update,content=content)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Option(label:String,values:List<String>,index:Int,change:(Int)->Unit){
    Text(label,fontWeight=FontWeight.ExtraBold)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        values.forEachIndexed{i,name->
            val active=i==index
            Box(
                Modifier.wrapContentWidth().surface(38,if(active)Color.White else panel)
                    .bounce(name){change(i)}
                    .padding(horizontal=16.dp,vertical=10.dp),
                contentAlignment=Alignment.Center
            ){
                Text(name,maxLines=1,softWrap=false,fontSize=14.sp,fontWeight=FontWeight.ExtraBold,color=if(active)ink else Color.White)
            }
        }
    }
}
@Composable
fun Toggle(text:String,on:Boolean,click:()->Unit){
    Row(Modifier.fillMaxWidth().bounce(text,click).padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
        Text(text,Modifier.weight(1f),fontSize=14.sp)
        Box(Modifier.size(42.dp,25.dp).background(if(on)mint else muted,CircleShape),contentAlignment=if(on)Alignment.CenterEnd else Alignment.CenterStart){
            Box(Modifier.padding(3.dp).size(19.dp).background(ink,CircleShape))
        }
    }
}

@Composable
fun Customize(page:Int){
    val v=LocalStyle.current
    val save=LocalSave.current
    if(page==0){
    Group("Оформление"){
        Toggle("Пиксельный режим",v.pixel){save(v.copy(pixel=!v.pixel))}
        if(v.pixel)Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){Cat()}
        Option("Фон",listOf("AMOLED","Графит","Тёплый"),v.theme){save(v.copy(theme=it))}
        Option("Акцент",listOf("Динамический","Лавандовый","Изумрудный","Красный","Монохром"),v.accent){save(v.copy(accent=it))}
        Option("Скругление",listOf("8 dp","16 dp","24 dp"),v.radius){save(v.copy(radius=it))}
    }
    Group("Конструктор"){
        fun show(id:Int)=save(v.copy(hidden=if(id in v.hidden)v.hidden-id else v.hidden+id))
        Toggle("Летающее меню",v.nav){save(v.copy(nav=!v.nav))}
        Toggle("Строки над Play",v.lyrics){save(v.copy(lyrics=!v.lyrics))}
        Toggle("Микс дня",2 !in v.hidden){show(2)}
        Toggle("Подкасты",v.podcasts){save(v.copy(podcasts=!v.podcasts,musicOnly=false))}
        Toggle("Кнопка скачивания",v.download){save(v.copy(download=!v.download))}
        Toggle("Кнопка скорости",v.speed){save(v.copy(speed=!v.speed))}
    }
    Group("Главная"){
        Option("Треки",listOf("Список","Карточки","Сетка 2 × 2"),v.layout){save(v.copy(layout=it))}
        Toggle("Плавное проявление при скролле",v.reveal){save(v.copy(reveal=!v.reveal))}
        Text("Нажмите на название, чтобы скрыть или вернуть раздел. Стрелки меняют порядок.",color=muted,fontSize=13.sp)
        v.order.forEachIndexed{i,id->
            Row(verticalAlignment=Alignment.CenterVertically){
                val shown=id !in v.hidden
                Text((if(shown)"✓  " else "○  ")+sectionNames[id],modifier=Modifier.weight(1f).bounce(sectionNames[id]){
                    save(v.copy(hidden=if(shown)v.hidden+id else v.hidden-id))
                }.padding(vertical=9.dp),color=if(shown)mint else muted,fontSize=14.sp)
                for(d in listOf(-1,1)){
                    if(i+d in v.order.indices)Press(if(d<0)"Выше" else "Ниже",{
                        val order=v.order.toMutableList()
                        java.util.Collections.swap(order,i,i+d)
                        save(v.copy(order=order))
                    },Modifier.size(38.dp)){Text(if(d<0)"↑" else "↓",fontSize=20.sp)}
                    else Spacer(Modifier.width(38.dp))
                }
            }
        }
    }
    }else Group("Плеер"){
        Option("Обложка",covers,v.cover){save(v.copy(cover=it))}
        Toggle("Кольцо вокруг обложки",v.ring!=2){save(v.copy(ring=if(v.ring==2)0 else 2))}
        Option("Перемотка",listOf("Плавная капсула","Плавная волна","Змейка"),v.slider){save(v.copy(slider=it))}
        Toggle("Наклон от гироскопа",v.tilt){save(v.copy(tilt=!v.tilt))}
        Toggle("Строки над кнопкой Play",v.lyrics){save(v.copy(lyrics=!v.lyrics))}
        Option("Интенсивность света",listOf("Минимум","25%","50%","75%","100%"),v.blur){save(v.copy(blur=it))}
        Text("Сбросить оформление",Modifier.bounce("Сбросить"){save(Appearance())}.padding(vertical=10.dp),color=mint)
    }
}
