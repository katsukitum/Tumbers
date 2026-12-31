package app.muse.mobile.ui

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import app.muse.mobile.domain.Entry
import java.io.File
import java.io.FileOutputStream

private val lrcSearchHttp by lazy{
    okhttp3.OkHttpClient.Builder().callTimeout(6,java.util.concurrent.TimeUnit.SECONDS).build()
}

/** Parses LRCLIB JSON response and returns "Artist - Track" for the best matching lyric snippet. */
internal fun parseLrcSearchMatch(json:String):String? = runCatching{
    val rows=org.json.JSONArray(json)
    if(rows.length()==0)return null
    val first=rows.getJSONObject(0)
    val track=first.optString("trackName").trim()
    val artist=first.optString("artistName").trim()
    if(track.isBlank()) null else if(artist.isBlank()) track else "$artist $track"
}.getOrNull()

/** Parallel lookup on LRCLIB when user searches by a lyric line instead of track title. */
internal fun findTrackByLyricLine(phrase:String):String? = runCatching{
    val url=okhttp3.HttpUrl.Builder().scheme("https").host("lrclib.net").addPathSegments("api/search")
        .addQueryParameter("q",phrase).build()
    val req=okhttp3.Request.Builder().url(url).header("User-Agent","Tumbers/5.0 (Android)").build()
    lrcSearchHttp.newCall(req).execute().use{r->
        if(!r.isSuccessful)return null
        parseLrcSearchMatch(r.body?.string()?:"[]")
    }
}.getOrNull()

/** Renders a 1080x1920 vertical lyric quote card for sharing to Telegram/TikTok. */
fun createQuoteCardBitmap(entry:Entry,lines:List<String>,accentInt:Int):Bitmap{
    val w=1080;val h=1920
    val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bmp)
    val darkTop=Color.argb(255,(Color.red(accentInt)*0.32f).toInt(),(Color.green(accentInt)*0.32f).toInt(),(Color.blue(accentInt)*0.32f).toInt())
    val bgPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),intArrayOf(darkTop,Color.parseColor("#0B0D10"),Color.parseColor("#111418")),floatArrayOf(0f,0.62f,1f),Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),bgPaint)

    val glowPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        shader=RadialGradient(w*0.5f,h*0.36f,w*0.72f,intArrayOf(Color.argb(120,Color.red(accentInt),Color.green(accentInt),Color.blue(accentInt)),Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
    }
    canvas.drawCircle(w*0.5f,h*0.36f,w*0.72f,glowPaint)

    val cardRect=RectF(84f,340f,w-84f,h-340f)
    val cardPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.argb(165,16,19,24)}
    canvas.drawRoundRect(cardRect,56f,56f,cardPaint)
    val borderPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        style=Paint.Style.STROKE;strokeWidth=3f;color=Color.argb(55,255,255,255)
    }
    canvas.drawRoundRect(cardRect,56f,56f,borderPaint)

    val quoteText=lines.take(4).joinToString("\n")
    val textPaint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.WHITE
        textSize=64f
        typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
    }
    val textWidth=(w-280)
    val layout=StaticLayout.Builder.obtain(quoteText,0,quoteText.length,textPaint,textWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(18f,1f)
        .build()
    canvas.save()
    canvas.translate(140f,cardRect.top+140f)
    layout.draw(canvas)
    canvas.restore()

    val metaPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.WHITE
        textSize=44f
        typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
    }
    val subPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.argb(185,255,255,255)
        textSize=34f
    }
    canvas.drawText(entry.title.take(36),140f,cardRect.bottom-165f,metaPaint)
    canvas.drawText(entry.by.take(40),140f,cardRect.bottom-110f,subPaint)

    val brandPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.argb(210,255,255,255)
        textSize=40f
        typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
        textAlign=Paint.Align.CENTER
    }
    canvas.drawText("Tumbers",w/2f,h-160f,brandPaint)
    return bmp
}

fun shareQuoteCard(context:Context,entry:Entry,lines:List<String>,accentInt:Int){
    runCatching{
        val bmp=createQuoteCardBitmap(entry,lines,accentInt)
        val dir=File(context.cacheDir,"quotes").apply{mkdirs()}
        val file=File(dir,"tumbers_quote.png")
        FileOutputStream(file).use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
        bmp.recycle()
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.files",file)
        val send=Intent(Intent.ACTION_SEND).apply{
            type="image/png"
            putExtra(Intent.EXTRA_STREAM,uri)
            putExtra(Intent.EXTRA_TEXT,"${entry.title} — ${entry.by}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send,"Поделиться цитатой"))
    }
}
