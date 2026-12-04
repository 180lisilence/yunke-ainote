package com.yunke.ainote.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY isPinned DESC, updatedAt DESC")
    fun observeActive(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND folderId IS :folderId ORDER BY isPinned DESC, updatedAt DESC")
    fun observeInFolder(folderId: String?): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM folders ORDER BY createdAt ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getFolder(id: String): FolderEntity?

    @Query("UPDATE notes SET folderId = :folderId, updatedAt = :ts WHERE id = :id")
    suspend fun moveToFolder(id: String, folderId: String?, ts: Long)

    @Query("UPDATE notes SET folderId = NULL, updatedAt = :ts WHERE folderId = :folderId")
    suspend fun detachNotes(folderId: String, ts: Long)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: String)

    @Query("SELECT COUNT(*) FROM notes WHERE folderId = :folderId AND deletedAt IS NULL")
    suspend fun countNotesInFolder(folderId: String): Int

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND " +
        "(rawText LIKE :q ESCAPE '\\' OR title LIKE :q ESCAPE '\\' OR cleanedText LIKE :q ESCAPE '\\' OR tags LIKE :q ESCAPE '\\' " +
        "OR people LIKE :q ESCAPE '\\' OR places LIKE :q ESCAPE '\\' OR summary LIKE :q ESCAPE '\\' OR mood LIKE :q ESCAPE '\\' " +
        "OR todo LIKE :q ESCAPE '\\' OR itemsJson LIKE :q ESCAPE '\\') " +
        "ORDER BY isPinned DESC, updatedAt DESC LIMIT :limit")
    suspend fun search(q: String, limit: Int): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Query("UPDATE notes SET deletedAt = :ts WHERE id = :id")
    suspend fun softDelete(id: String, ts: Long)

    @Query("UPDATE notes SET deletedAt = NULL, updatedAt = :ts WHERE id = :id")
    suspend fun restore(id: String, ts: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun permanentDelete(id: String)

    @Query("UPDATE notes SET isPinned = :pinned, updatedAt = :ts WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, ts: Long)

    /** 导出活动笔记；回收站（已软删）不纳入备份。 */
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY updatedAt ASC")
    suspend fun exportAll(): List<NoteEntity>

    @Query("SELECT * FROM folders ORDER BY createdAt ASC")
    suspend fun exportFolders(): List<FolderEntity>

    @Query("SELECT * FROM revisions ORDER BY createdAt ASC")
    suspend fun exportRevisions(): List<RevisionEntity>

    @Insert
    suspend fun insertRevision(rev: RevisionEntity)

    @Query("SELECT * FROM revisions WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun revisionsForNote(noteId: String): Flow<List<RevisionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importRevision(rev: RevisionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChatMessage(msg: ChatMessageEntity)

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    suspend fun exportChatMessages(): List<ChatMessageEntity>
}
