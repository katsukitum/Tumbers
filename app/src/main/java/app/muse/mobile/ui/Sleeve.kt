package app.muse.mobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import app.muse.mobile.domain.Entry
import kotlin.math.*

// Stable album art while an image loads or a local recording has no embedded picture.
private val sleeves=listOf(
    Tones(Color(0xff96f4ff),Color(0xff216ab1),Color(0xff130f31)),
    Tones(Color(0xffffdac0),Color(0xffe2513d),Color(0xff321629)),
    Tones(Color(0xfff8db82),Color(0xff979268),Color(0xff241c35)),
    Tones(Color(0xffffc9ed),Color(0xffa772ff),Color(0xff29154d)),
    Tones(Color(0xfffc8d6a),Color(0xffc33370),Color(0xff241339)),
    Tones(Color(0xffb3f7c4),Color(0xff29777e),Color(0xff0a222e)),
    Tones(Color(0xffb0c1ff),Color(0xff4f56b6),Color(0xff181734))
)
internal fun sleeveColors(e:Entry)=sleeves[e.url.hashCode().mod(sleeves.size)]

@Composable
internal fun Sleeve(entry:Entry,modifier:Modifier){
    val hash=entry.url.hashCode()
    val art=(hash*5+1).mod(8)
    if(art<4){
        Art(art,modifier)
        return
    }
    val swatch=sleeveColors(entry)
    Box(modifier.drawWithCache{
        val w=size.width
        val h=size.height
        val (pearl,sky,night)=swatch
        val horizon=Brush.verticalGradient(0f to night,.52f to sky,.83f to pearl,1f to sky)
        val sun=Offset(.35f*w+(hash ushr 4).mod(33)*w*.01f,h*.45f)
        val bloom=Brush.radialGradient(listOf(pearl.copy(.64f),Color.Transparent),sun,w*.54f)
        val ridges=(0..6).map{i->
            val phase=i*2.7f+art
            val y=h*(.55f+i*.064f)
            Path().apply{
                moveTo(0f,h);lineTo(0f,y)
                for(x in 0..50){
                    val k=x*.02f
                    lineTo(k*w,y+h*(.07f*sin(k*6f+phase)+.023f*sin(k*17f+phase)+.005f*cos(k*85f+phase)))
                }
                lineTo(w,h);close()
            }
        }
        onDrawBehind{
            drawRect(horizon);drawRect(bloom)
            drawCircle(lerp(pearl,Color.White,.45f),w*.195f,sun)
            drawCircle(pearl.copy(.45f),w*.237f,sun,style=Stroke(w*.003f))
            ridges.forEachIndexed{i,p->drawPath(p,lerp(sky,night,.20f+.13f*i))}
        }
    })
}
