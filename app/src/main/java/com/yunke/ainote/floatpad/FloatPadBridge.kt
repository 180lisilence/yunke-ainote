package com.yunke.ainote.floatpad

import android.content.Context
import com.yunke.ainote.data.AppConfig
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

/** 悬浮速记保存桥：服务线程直接写库，避免跨进程传 ViewModel。 */
object FloatPadBridge {

    fun onSaveNote(context: Context, text: String) {
        val now = System.currentTimeMillis()
        val note = NoteEntity(
            id = UUID.randomUUID().toString(),
            rawText = text,
            title = text.lineSequence().firstOrNull { it.isNotBlank() }?.take(20) ?: "速记",
            type = NoteType.NOTE.key,
            source = AppConfig.SOURCE_FLOAT,
            createdAt = now,
            updatedAt = now,
        )
        CoroutineScope(Dispatchers.IO).launch {
            AppDatabase.getInstance(context).noteDao().upsert(note)
        }
    }
}
