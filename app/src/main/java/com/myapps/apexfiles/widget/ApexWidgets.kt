package com.myapps.apexfiles.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.myapps.apexfiles.MainActivity
import com.myapps.apexfiles.R
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.engine.FileOpsEngine
import com.myapps.apexfiles.engine.StorageAnalyzerEngine
import java.io.File

class StorageWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val (total, free) = StorageAnalyzerEngine.getStatFs()
        val used = total - free
        val pct = if (total > 0) ((used * 100) / total).toInt() else 0
        val text = "${FileOpsEngine.formatSize(used)} used of ${FileOpsEngine.formatSize(total)} ($pct%)"

        val pi = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_storage)
            views.setProgressBar(R.id.widget_progress, 100, pct, false)
            views.setTextViewText(R.id.widget_details, text)
            views.setOnClickPendingIntent(R.id.widget_storage_root, pi)
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}

class PinnedFoldersWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val bookmarks = PrefsStore(context).getBookmarks().take(4).joinToString(" • ") { File(it).name.ifEmpty { "Storage" } }
        val pi = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_pinned)
            views.setTextViewText(R.id.widget_pinned_list, bookmarks.ifEmpty { "Tap to open Apex" })
            views.setOnClickPendingIntent(R.id.widget_pinned_root, pi)
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}
