package com.ben.kolcalendar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.ben.kolcalendar.MainActivity
import com.ben.kolcalendar.R

/**
 * Home-screen widget that is just a much bigger app button: a yellow tile with the icon and
 * "יומן". Tapping anywhere on it opens the app. It shows no data, so it never needs updating.
 */
class OpenAppWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val views = RemoteViews(context.packageName, R.layout.widget_open_app).apply {
            setOnClickPendingIntent(R.id.widget_root, open)
        }
        widgetIds.forEach { manager.updateAppWidget(it, views) }
    }
}
