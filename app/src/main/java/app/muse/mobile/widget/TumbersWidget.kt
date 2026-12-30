package app.muse.mobile.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.muse.mobile.MainActivity
import app.muse.mobile.R

class TumbersWidget: AppWidgetProvider() {
    override fun onUpdate(context:Context,appWidgetManager:AppWidgetManager,appWidgetIds:IntArray){
        for(id in appWidgetIds)updateWidget(context,appWidgetManager,id)
    }

    override fun onReceive(context:Context,intent:Intent){
        super.onReceive(context,intent)
        val cmd=intent.action?:return
        if(cmd in listOf(ACTION_PREV,ACTION_TOGGLE,ACTION_NEXT)){
            context.sendBroadcast(Intent(ACTION_CONTROL).setPackage(context.packageName).putExtra("cmd",cmd))
        }
    }

    companion object {
        const val ACTION_PREV="app.tumbers.widget.PREV"
        const val ACTION_TOGGLE="app.tumbers.widget.TOGGLE"
        const val ACTION_NEXT="app.tumbers.widget.NEXT"
        const val ACTION_CONTROL="app.tumbers.widget.CONTROL"

        fun updateAll(context:Context,title:String,artist:String,playing:Boolean){
            context.getSharedPreferences("widget",Context.MODE_PRIVATE).edit()
                .putString("title",title).putString("artist",artist).putBoolean("playing",playing).apply()
            val mgr=AppWidgetManager.getInstance(context)
            val ids=mgr.getAppWidgetIds(ComponentName(context,TumbersWidget::class.java))
            for(id in ids)updateWidget(context,mgr,id)
        }

        private fun actionIntent(context:Context,action:String,code:Int):PendingIntent =
            PendingIntent.getBroadcast(
                context,code,
                Intent(context,TumbersWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun updateWidget(context:Context,mgr:AppWidgetManager,id:Int){
            val prefs=context.getSharedPreferences("widget",Context.MODE_PRIVATE)
            val title=prefs.getString("title","Tumbers").orEmpty().ifBlank{"Tumbers"}
            val artist=prefs.getString("artist","Моя волна").orEmpty().ifBlank{"Моя волна"}
            val playing=prefs.getBoolean("playing",false)
            val views=RemoteViews(context.packageName,R.layout.widget_player)
            views.setTextViewText(R.id.widget_title,title)
            views.setTextViewText(R.id.widget_artist,artist)
            views.setTextViewText(R.id.widget_play,if(playing)"❚❚" else "▶")
            val open=PendingIntent.getActivity(
                context,0,
                Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root,open)
            views.setOnClickPendingIntent(R.id.widget_prev,actionIntent(context,ACTION_PREV,1))
            views.setOnClickPendingIntent(R.id.widget_play,actionIntent(context,ACTION_TOGGLE,2))
            views.setOnClickPendingIntent(R.id.widget_next,actionIntent(context,ACTION_NEXT,3))
            mgr.updateAppWidget(id,views)
        }
    }
}
