package com.yunke.ainote.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteRelationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(relation: NoteRelationEntity)

    @Query("SELECT * FROM note_relations WHERE sourceId = :noteId OR targetId = :noteId ORDER BY createdAt DESC")
    fun observeForNote(noteId: String): Flow<List<NoteRelationEntity>>

    @Query("SELECT * FROM note_relations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<NoteRelationEntity>>

    @Query("SELECT * FROM note_relations ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<NoteRelationEntity>

    @Query("SELECT * FROM note_relations WHERE type = :type AND resolved = 0 ORDER BY createdAt DESC")
    fun observeUnresolvedByType(type: String): Flow<List<NoteRelationEntity>>

    @Query("SELECT * FROM note_relations WHERE id = :id")
    suspend fun getById(id: String): NoteRelationEntity?

    @Query("UPDATE note_relations SET resolved = :resolved, updatedAt = :ts WHERE id = :id")
    suspend fun setResolved(id: String, resolved: Boolean, ts: Long)

    @Query("DELETE FROM note_relations WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM note_relations WHERE sourceId = :noteId OR targetId = :noteId")
    suspend fun deleteForNote(noteId: String)
}
