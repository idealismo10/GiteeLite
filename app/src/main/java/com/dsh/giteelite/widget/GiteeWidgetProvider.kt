package com.dsh.giteelite.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dsh.giteelite.GiteeLiteApp
import com.dsh.giteelite.MainActivity
import com.dsh.giteelite.R

/** 桌面小组件：显示未读数，提供搜索/通知/收藏快捷入口。 */
class GiteeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? GiteeLiteApp
        val unread = app?.graph?.store?.widgetUnread() ?: 0
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context, unread))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val app = context.applicationContext as? GiteeLiteApp
            refresh(context, app?.graph?.store?.widgetUnread() ?: 0)
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "widget_action"
        const val ACTION_SEARCH = "search"
        const val ACTION_NOTIFICATIONS = "notifications"
        const val ACTION_BOOKMARKS = "bookmarks"

        fun refresh(context: Context, unread: Int) {
            val manager = AppWidgetManager.getInstance(context.applicationContext)
            val ids = manager.getAppWidgetIds(ComponentName(context.applicationContext, GiteeWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(context.applicationContext, unread)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildViews(context: Context, unread: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_giteelite)
            views.setTextViewText(
                R.id.widget_unread,
                if (unread > 0) "$unread 条未读" else "暂无未读",
            )
            views.setOnClickPendingIntent(R.id.widget_search, pending(context, ACTION_SEARCH, 11))
            views.setOnClickPendingIntent(R.id.widget_notifications, pending(context, ACTION_NOTIFICATIONS, 12))
            views.setOnClickPendingIntent(R.id.widget_bookmarks, pending(context, ACTION_BOOKMARKS, 13))
            views.setOnClickPendingIntent(R.id.widget_title, pending(context, null, 10))
            return views
        }

        private fun pending(context: Context, action: String?, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (action != null) putExtra(EXTRA_WIDGET_ACTION, action)
            }
            return PendingIntent.getActivity(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
