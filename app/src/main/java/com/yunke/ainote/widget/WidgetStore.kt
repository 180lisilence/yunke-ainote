package com.yunke.ainote.widget

import android.content.Context
import android.appwidget.AppWidgetManager
import com.yunke.ainote.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** Widget 取数：协程内读最近一条活跃笔记。 */
object WidgetStore {

    data class Latest(val title: String, val body: String)

    suspend fun latest(context: Context): Latest = withContext(Dispatchers.IO) {
        val dao = AppDatabase.getInstance(context).noteDao()
        val recent = runCatching { dao.recent(1).firstOrNull() }.getOrNull()
        Latest(
            title = recent?.title ?: "",
            body = recent?.rawText ?: "",
        )
    }

    /** 进入应用后异步刷新桌面 Widget。 */
    fun refreshAsync(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            val latest = latest(context)
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(
                android.content.ComponentName(context, NoteWidgetProvider::class.java),
            )
            ids.forEach { NoteWidgetProvider.update(context, it, latest.title, latest.body) }
        }
    }
}
