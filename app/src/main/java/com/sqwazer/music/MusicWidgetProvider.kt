package com.sqwazer.music

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class MusicWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context)

    companion object {
        private fun render(ctx: Context) {
            val prefs = ctx.getSharedPreferences("widget", Context.MODE_PRIVATE)
            val manager = AppWidgetManager.getInstance(ctx)
            val ids = manager.getAppWidgetIds(ComponentName(ctx, MusicWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            fun command(action: String) = PendingIntent.getService(ctx, 10,
                Intent(ctx, MusicService::class.java).setAction(action), flags)
            val views = RemoteViews(ctx.packageName, R.layout.widget_music).apply {
                setTextViewText(R.id.widgetTitle, prefs.getString("title", "Sq Music"))
                setTextViewText(R.id.widgetArtist, prefs.getString("artist", "Ночной драйв"))
                setTextViewText(R.id.widgetPlay, if (prefs.getBoolean("playing", false)) "Ⅱ" else "▶")
                setOnClickPendingIntent(R.id.widgetRoot, PendingIntent.getActivity(ctx, 11,
                    Intent(ctx, MainActivity::class.java), flags))
                setOnClickPendingIntent(R.id.widgetPrev, command(MusicService.PREVIOUS))
                setOnClickPendingIntent(R.id.widgetPlay, command(MusicService.TOGGLE))
                setOnClickPendingIntent(R.id.widgetNext, command(MusicService.NEXT))
            }
            manager.updateAppWidget(ids, views)
        }
        fun show(ctx: Context, song: Track, playing: Boolean) {
            ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putString("title",song.title)
                .putString("artist", song.artist).putBoolean("playing", playing).apply()
            render(ctx)
        }
    }
}
