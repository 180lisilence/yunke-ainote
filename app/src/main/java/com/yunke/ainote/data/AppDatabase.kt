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
 * 迁移策略：当前 schema 为 version 6。新增/调整列时：
 * 1. 递增 version；2. 在 [Migration] 中写列变更并迁移存量数据；
 * 3. 通过 addMigrations 注册；4. 保留 fallbackToDestructiveMigration 仅作为最后兜底。
 * 启动时由 NoteRepository.cleanDirtyData() 归一未知形态、修复非法 itemsJson。
 *
 * MIGRATION_5_6：新增 attachments 附件元数据表（二进制存私有目录，不入库）。
 */
@Database(
    entities = [NoteEntity::class, RevisionEntity::class, ChatMessageEntity::class, FolderEntity::class, AttachmentEntity::class],
    version = 6,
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

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ainote.db",
                )
                    .addMigrations(MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
