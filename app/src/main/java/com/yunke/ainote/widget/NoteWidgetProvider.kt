package com.yunke.ainote.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.yunke.ainote.MainActivity
import com.yunke.ainote.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 桌面 Widget：展示最近一条笔记标题/摘要，点击打开主界面。
 * 数据在进程内刷新，下次进入应用时由主界面更新。
 */
class NoteWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.yunke.ainote.widget.REFRESH"

        fun update(ctx: Context, widgetId: Int, title: String, body: String) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val views = RemoteViews(ctx.packageName, R.layout.widget_note)
            views.setTextViewText(R.id.widget_title, title.ifBlank { "云笺" })
            views.setTextViewText(R.id.widget_body, body.ifBlank { "暂无笔记" })

            val openIntent = Intent(ctx, MainActivity::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M)
                    PendingIntent.FLAG_IMMUTABLE else 0
            val pending = PendingIntent.getActivity(ctx, 0, openIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_root, pending)

            mgr.updateAppWidget(widgetId, views)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            CoroutineScope(Dispatchers.IO).launch {
                val latest = WidgetStore.latest(context)
                NoteWidgetProvider.update(context, id, latest.title, latest.body)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: return
            onUpdate(context, AppWidgetManager.getInstance(context), ids)
        }
    }
}
