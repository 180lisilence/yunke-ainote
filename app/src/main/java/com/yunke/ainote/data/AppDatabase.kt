package com.yunke.ainote.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 本地数据库。
 *
 * 迁移策略：当前 schema 为 version 5，本轮未变更表结构。下次新增/调整列时：
 * 1. 递增 version；2. 在 [Migration] 中写列变更并迁移存量数据；
 * 3. 通过 addMigrations 注册；4. 保留 fallbackToDestructiveMigration 仅作为最后兜底。
 * 启动时由 NoteRepository.cleanDirtyData() 归一未知形态、修复非法 itemsJson。
 */
@Database(
    entities = [NoteEntity::class, RevisionEntity::class, ChatMessageEntity::class, FolderEntity::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ainote.db",
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
