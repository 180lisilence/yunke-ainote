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
 * MIGRATION_7_8：新增 review_cards 复习卡表；notes 补 lastOpenedAt / accessCount 访问统计列。
 * MIGRATION_8_9：notes 补 blocksJson 块堆叠列。
 * MIGRATION_9_10：review_cards 由 SM-2 状态迁移到 FSRS 状态（stability/difficulty/elapsedDays/scheduledDays）。
 */
@Database(
    entities = [NoteEntity::class, RevisionEntity::class, ChatMessageEntity::class, FolderEntity::class, AttachmentEntity::class, ReviewCardEntity::class],
    version = 10,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun reviewCardDao(): ReviewCardDao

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

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS review_cards (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "noteId TEXT NOT NULL, " +
                        "front TEXT NOT NULL, " +
                        "back TEXT NOT NULL, " +
                        "sourceText TEXT NOT NULL, " +
                        "state INTEGER NOT NULL, " +
                        "dueAt INTEGER NOT NULL, " +
                        "intervalMin INTEGER NOT NULL, " +
                        "ease REAL NOT NULL, " +
                        "reps INTEGER NOT NULL, " +
                        "lapses INTEGER NOT NULL, " +
                        "lastReviewAt INTEGER, " +
                        "createdAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, " +
                        "deleted INTEGER NOT NULL" +
                        ")"
                )
                db.execSQL("ALTER TABLE notes ADD COLUMN lastOpenedAt INTEGER")
                db.execSQL("ALTER TABLE notes ADD COLUMN accessCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN blocksJson TEXT")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // FSRS 状态列：稳定度/难度/经过天数/调度间隔天数。
                db.execSQL("ALTER TABLE review_cards ADD COLUMN stability REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE review_cards ADD COLUMN difficulty REAL NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE review_cards ADD COLUMN elapsedDays REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE review_cards ADD COLUMN scheduledDays REAL NOT NULL DEFAULT 0")
                // 存量卡片按旧 intervalMin 回填初始稳定度（天），难度取中性 5；下次复习起走 FSRS。
                db.execSQL(
                    "UPDATE review_cards SET stability = CASE " +
                        "WHEN intervalMin > 0 THEN MIN(intervalMin / 1440.0, 36500.0) ELSE 0 END " +
                        "WHERE deleted = 0"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    AppConfig.DB_NAME,
                )
                    .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
