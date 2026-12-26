package com.yunke.ainote.floatpad

import android.content.Context
import com.yunke.ainote.core.config.AppConfig
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteType
import java.util.UUID

/** 悬浮速记保存桥：服务线程直接写库，避免跨进程传 ViewModel。 */
object FloatPadBridge {

    /**
     * 写库保存一条速记。
     * @param onResult true 保存成功；false 保存失败（异常已吞，回调里给用户提示）。
     */
    suspend fun onSaveNote(context: Context, text: String, onResult: (Boolean) -> Unit) {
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
        try {
            AppDatabase.getInstance(context).noteDao().upsert(note)
            onResult(true)
        } catch (e: Exception) {
            onResult(false)
        }
    }
}
