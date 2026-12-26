package com.yunke.ainote.di

import android.content.Context
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.AttachmentRepository
import com.yunke.ainote.data.ChatMessageRepository
import com.yunke.ainote.data.NoteRepository
import com.yunke.ainote.data.ReviewCardRepository

/**
 * 轻量依赖装配点（服务定位器）。
 *
 * 背景：此前每个 ViewModel 各自 [AppDatabase.getInstance] 并手工 new 多个 Repository，
 * 装配逻辑分散，UI 层直接持有数据库与 DAO。这里统一持有 [AppDatabase] 与无状态
 * Repository 单例，ViewModel 只依赖 Repository，不直接接触 Room/DAO。
 *
 * 仅缓存由 applicationContext 派生的实例，不持有 Activity/ViewModel，无泄漏风险。
 * 后续若引入 Hilt/Koin，可把本对象的提供者逐一替换为 @Provides / @Single，
 * ViewModel 调用点无需大改。
 */
object AppContainer {

    @Volatile private var database: AppDatabase? = null
    @Volatile private var noteRepository: NoteRepository? = null
    @Volatile private var attachmentRepository: AttachmentRepository? = null
    @Volatile private var reviewCardRepository: ReviewCardRepository? = null
    @Volatile private var chatMessageRepository: ChatMessageRepository? = null

    private fun database(context: Context): AppDatabase {
        database?.let { return it }
        return synchronized(this) {
            database ?: AppDatabase.getInstance(context.applicationContext).also { database = it }
        }
    }

    fun noteRepository(context: Context): NoteRepository {
        noteRepository?.let { return it }
        return synchronized(this) {
            noteRepository ?: run {
                val db = database(context)
                NoteRepository(db.noteDao(), db.reviewCardDao(), db.noteRelationDao())
                    .also { noteRepository = it }
            }
        }
    }

    fun attachmentRepository(context: Context): AttachmentRepository {
        attachmentRepository?.let { return it }
        return synchronized(this) {
            attachmentRepository ?: run {
                val db = database(context)
                AttachmentRepository(context.applicationContext, db.attachmentDao())
                    .also { attachmentRepository = it }
            }
        }
    }

    fun reviewCardRepository(context: Context): ReviewCardRepository {
        reviewCardRepository?.let { return it }
        return synchronized(this) {
            reviewCardRepository ?: run {
                val db = database(context)
                ReviewCardRepository(db.reviewCardDao(), db.noteDao())
                    .also { reviewCardRepository = it }
            }
        }
    }

    fun chatMessageRepository(context: Context): ChatMessageRepository {
        chatMessageRepository?.let { return it }
        return synchronized(this) {
            chatMessageRepository ?: run {
                val db = database(context)
                ChatMessageRepository(db.chatMessageDao())
                    .also { chatMessageRepository = it }
            }
        }
    }
}
