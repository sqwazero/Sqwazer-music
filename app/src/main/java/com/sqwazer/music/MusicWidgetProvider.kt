package com.sqwazer.music

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class MusicWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences("sqwazer_prefs", Context.MODE_PRIVATE)
        val title = prefs.getString("widget_title", "SQ-Music") ?: "SQ-Music"
        val artist = prefs.getString("widget_artist", "Выбери трек") ?: "Выбери трек"
        val isPlaying = prefs.getBoolean("widget_playing", false)

        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_music)
            views.setTextViewText(R.id.widgetTitle, title)
            views.setTextViewText(R.id.widgetArtist, artist)
            views.setTextViewText(R.id.widgetPlay, if (isPlaying) "Ⅱ" else "▶")

            val openPi = PendingIntent.getActivity(context, 10, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val prevPi = PendingIntent.getBroadcast(context, 11, Intent("SQWAZER_PREV").setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val playPi = PendingIntent.getBroadcast(context, 12, Intent("SQWAZER_PLAY_PAUSE").setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val nextPi = PendingIntent.getBroadcast(context, 13, Intent("SQWAZER_NEXT").setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

            views.setOnClickPendingIntent(R.id.widgetRoot, openPi)
            views.setOnClickPendingIntent(R.id.widgetPrev, prevPi)
            views.setOnClickPendingIntent(R.id.widgetPlay, playPi)
            views.setOnClickPendingIntent(R.id.widgetNext, nextPi)

            appWidgetManager.updateAppWidget(id, views)
        }
    }
}
