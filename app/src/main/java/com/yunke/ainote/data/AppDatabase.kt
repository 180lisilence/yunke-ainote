package com.yunke.ainote.data

import com.yunke.ainote.core.config.AppConfig
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 本地数据库。
 *
 * 迁移策略：当前 schema 为 version 11。新增/调整列时：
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
 * MIGRATION_10_11：notes 补治理字段（confidence/importance/trustLevel/decayScore/dismissCount/archived/tombstoned）；
 *                  新增 note_relations 演化关系表。
 */
@Database(
    entities = [NoteEntity::class, RevisionEntity::class, ChatMessageEntity::class, FolderEntity::class, AttachmentEntity::class, ReviewCardEntity::class, NoteRelationEntity::class],
    version = 11,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun reviewCardDao(): ReviewCardDao
    abstract fun noteRelationDao(): NoteRelationDao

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
                // 旧 SM-2 表带 ease 列且列默认值/口径与 FSRS 实体不一致；
                // ALTER 无法删列，故按实体当前结构重建表，拷贝存量数据后替换旧表。
                // 不丢任何复习卡：ease 为废弃状态量，不再迁移。
                db.execSQL(
                    "CREATE TABLE review_cards_new (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "noteId TEXT NOT NULL, " +
                        "front TEXT NOT NULL, " +
                        "back TEXT NOT NULL, " +
                        "sourceText TEXT NOT NULL, " +
                        "state INTEGER NOT NULL, " +
                        "dueAt INTEGER NOT NULL, " +
                        "intervalMin INTEGER NOT NULL DEFAULT 0, " +
                        "stability REAL NOT NULL DEFAULT 0, " +
                        "difficulty REAL NOT NULL DEFAULT 5, " +
                        "elapsedDays REAL NOT NULL DEFAULT 0, " +
                        "scheduledDays REAL NOT NULL DEFAULT 0, " +
                        "reps INTEGER NOT NULL DEFAULT 0, " +
                        "lapses INTEGER NOT NULL DEFAULT 0, " +
                        "lastReviewAt INTEGER, " +
                        "createdAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, " +
                        "deleted INTEGER NOT NULL DEFAULT 0" +
                        ")"
                )
                // 存量卡片按旧 intervalMin 回填初始稳定度（天），难度取中性 5；下次复习起走 FSRS。
                db.execSQL(
                    "INSERT INTO review_cards_new (" +
                        "id, noteId, front, back, sourceText, state, dueAt, intervalMin, " +
                        "stability, difficulty, elapsedDays, scheduledDays, reps, lapses, " +
                        "lastReviewAt, createdAt, updatedAt, deleted) " +
                        "SELECT id, noteId, front, back, sourceText, state, dueAt, intervalMin, " +
                        "CASE WHEN intervalMin > 0 THEN MIN(intervalMin / 1440.0, 36500.0) ELSE 0 END, " +
                        "5, 0, 0, reps, lapses, lastReviewAt, createdAt, updatedAt, deleted " +
                        "FROM review_cards"
                )
                db.execSQL("DROP TABLE review_cards")
                db.execSQL("ALTER TABLE review_cards_new RENAME TO review_cards")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 治理字段：存量条目按中性默认值回填。
                db.execSQL("ALTER TABLE notes ADD COLUMN confidence REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE notes ADD COLUMN importance REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE notes ADD COLUMN trustLevel TEXT NOT NULL DEFAULT 'trusted'")
                db.execSQL("ALTER TABLE notes ADD COLUMN decayScore REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE notes ADD COLUMN dismissCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN tombstoned INTEGER NOT NULL DEFAULT 0")
                // 外部来源（AI/悬浮速记）条目标记为 imported，本人手动录入保持 trusted。
                db.execSQL(
                    "UPDATE notes SET trustLevel = 'imported' " +
                        "WHERE source IS NOT NULL AND source != 'text'"
                )
                // 演化关系表。
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS note_relations (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "sourceId TEXT NOT NULL, " +
                        "targetId TEXT NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "source TEXT NOT NULL DEFAULT 'rule', " +
                        "confidence REAL NOT NULL DEFAULT 0.5, " +
                        "resolved INTEGER NOT NULL DEFAULT 0, " +
                        "createdAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL" +
                        ")"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_relations_sourceId ON note_relations(sourceId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_relations_targetId ON note_relations(targetId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_relations_type ON note_relations(type)")
            }
        }

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    AppConfig.DB_NAME,
                )
                    .addMigrations(
                        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                        MIGRATION_9_10, MIGRATION_10_11,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
