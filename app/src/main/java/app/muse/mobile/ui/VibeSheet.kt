package app.muse.mobile.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import app.muse.mobile.domain.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VibeSheet(
    initial:TasteState,
    onApply:(genres:List<String>,artists:List<String>)->Unit,
    onDismiss:()->Unit
){
    var genres by remember(initial){mutableStateOf(initial.favoriteGenres.toSet())}
    var artists by remember(initial){mutableStateOf(initial.favoriteArtists.toSet())}
    var customArtist by remember{mutableStateOf("")}
    val allArtists=remember(artists){(TasteEngine.vibeArtists+artists).distinct()}
    val rise=remember{Animatable(0f)}
    LaunchedEffect(Unit){rise.animateTo(1f,spring(.84f,360f))}

    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter){
            Box(Modifier.matchParentSize().background(Color.Black.copy(.55f)).clickable{onDismiss()})
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(.84f)
                    .graphicsLayer{translationY=(1f-rise.value)*size.height}
                    .clip(RoundedCornerShape(topStart=30.dp,topEnd=30.dp))
                    .background(Brush.verticalGradient(listOf(lerp(ink,LocalAccent.current,.14f).copy(.98f),ink)))
                    .border(1.dp,Color.White.copy(.12f),RoundedCornerShape(topStart=30.dp,topEnd=30.dp))
                    .padding(horizontal=22.dp,vertical=16.dp)
            ){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("Мой вайб",style=title.copy(fontSize=24.sp,fontWeight=FontWeight.Black))
                        Text("Выбери жанры и 3–5 любимых артистов",fontSize=13.sp,color=muted)
                    }
                    Press("Закрыть",onDismiss){Icon(Icons.Default.Close,null)}
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)){
                    Text("Жанры",style=title.copy(fontSize=17.sp))
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        TasteEngine.vibeGenres.forEach{g->
                            val picked=g in genres
                            Box(
                                Modifier.clip(CircleShape)
                                    .background(if(picked)mint else panel)
                                    .border(1.dp,if(picked)mint else Color.White.copy(.12f),CircleShape)
                                    .bounce(g){genres=if(picked)genres-g else genres+g}
                                    .padding(horizontal=15.dp,vertical=10.dp)
                            ){
                                Text(g,fontSize=13.sp,fontWeight=FontWeight.ExtraBold,color=if(picked)ink else Color.White)
                            }
                        }
                    }

                    Text("Любимые артисты (${artists.size}/5)",style=title.copy(fontSize=17.sp))
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        allArtists.forEach{a->
                            val picked=a in artists
                            Box(
                                Modifier.clip(CircleShape)
                                    .background(if(picked)Color.White else panel)
                                    .border(1.dp,if(picked)Color.White else Color.White.copy(.12f),CircleShape)
                                    .bounce(a){
                                        artists=when{
                                            picked->artists-a
                                            artists.size<5->artists+a
                                            else->artists.drop(1).toSet()+a
                                        }
                                    }
                                    .padding(horizontal=14.dp,vertical=9.dp)
                            ){
                                Text(a,fontSize=13.sp,fontWeight=FontWeight.ExtraBold,color=if(picked)ink else Color.White)
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        BasicTextField(
                            value=customArtist,
                            onValueChange={customArtist=it.take(40)},
                            singleLine=true,
                            textStyle=LocalTextStyle.current.copy(color=Color.White,fontSize=14.sp),
                            cursorBrush=SolidColor(mint),
                            modifier=Modifier.weight(1f).surface(18).padding(horizontal=14.dp,vertical=12.dp),
                            decorationBox={inner->
                                Box{
                                    if(customArtist.isEmpty())Text("Свой артист…",color=muted,fontSize=14.sp)
                                    inner()
                                }
                            }
                        )
                        val clean=customArtist.trim()
                        if(clean.isNotEmpty()){
                            Box(
                                Modifier.clip(CircleShape).background(mint).bounce("Добавить артиста"){
                                    if(!ContentFilter.isBlockedText(clean)){
                                        artists=(artists+clean).toList().takeLast(5).toSet()
                                    }
                                    customArtist=""
                                }.padding(horizontal=16.dp,vertical=12.dp)
                            ){
                                Text("+",color=ink,fontWeight=FontWeight.Black,fontSize=16.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Box(
                        Modifier.weight(1f).clip(CircleShape).background(panel)
                            .bounce("Пропустить",onDismiss).padding(vertical=14.dp),
                        contentAlignment=Alignment.Center
                    ){
                        Text("Пропустить",color=Color.White,fontWeight=FontWeight.ExtraBold,fontSize=14.sp)
                    }
                    Box(
                        Modifier.weight(1.7f).clip(CircleShape).background(mint)
                            .bounce("Сохранить волну"){onApply(genres.toList(),artists.toList())}
                            .padding(vertical=14.dp),
                        contentAlignment=Alignment.Center
                    ){
                        Text("Обновить волну",color=ink,fontWeight=FontWeight.Black,fontSize=14.sp)
                    }
                }
            }
        }
    }
}
