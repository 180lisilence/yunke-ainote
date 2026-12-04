package com.yunke.ainote.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 本地数据库。
 *
 * 迁移策略：当前 schema 为 version 7。新增/调整列时：
 * 1. 递增 version；2. 在 [Migration] 中写列变更并迁移存量数据；
 * 3. 通过 addMigrations 注册。不使用破坏性兜底：漏 Migration 应在编译/测试期暴露，
 *    而不是在用户设备上静默清库。
 * 启动时由 NoteRepository.cleanDirtyData() 归一未知形态、修复非法 itemsJson。
 *
 * MIGRATION_5_6：新增 attachments 附件元数据表（二进制存私有目录，不入库）。
 * MIGRATION_6_7：chat_messages 新增 reasoning 思维链列。
 */
@Database(
    entities = [NoteEntity::class, RevisionEntity::class, ChatMessageEntity::class, FolderEntity::class, AttachmentEntity::class],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun attachmentDao(): AttachmentDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS attachments (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "noteId TEXT, " +
                        "displayName TEXT NOT NULL, " +
                        "mimeType TEXT, " +
                        "size INTEGER NOT NULL, " +
                        "storageName TEXT NOT NULL, " +
                        "createdAt INTEGER NOT NULL" +
                        ")"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN reasoning TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ainote.db",
                )
                    .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
