package com.yunke.ainote.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReviewCardDao {

    /** 到期队列：未删除且到期时间已到，按到期时间升序。 */
    @Query("SELECT * FROM review_cards WHERE deleted = 0 AND dueAt <= :now ORDER BY dueAt ASC")
    fun observeDue(now: Long): Flow<List<ReviewCardEntity>>

    /** 全部未删除卡片，按更新时间倒序。 */
    @Query("SELECT * FROM review_cards WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<ReviewCardEntity>>

    @Query("SELECT * FROM review_cards WHERE deleted = 0 AND noteId = :noteId ORDER BY createdAt ASC")
    fun observeForNote(noteId: String): Flow<List<ReviewCardEntity>>

    @Query("SELECT * FROM review_cards WHERE id = :id")
    suspend fun getById(id: String): ReviewCardEntity?

    /** 某笔记现有卡片的来源短句，用于成卡去重。 */
    @Query("SELECT sourceText FROM review_cards WHERE noteId = :noteId AND deleted = 0")
    suspend fun sourceTextsForNote(noteId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: ReviewCardEntity)

    @Query("UPDATE review_cards SET deleted = 1, updatedAt = :ts WHERE id = :id")
    suspend fun softDelete(id: String, ts: Long)

    @Query("DELETE FROM review_cards WHERE noteId = :noteId")
    suspend fun deleteForNote(noteId: String)

    @Query("SELECT COUNT(*) FROM review_cards WHERE deleted = 0 AND dueAt <= :now")
    suspend fun countDue(now: Long): Int

    @Query("SELECT COUNT(*) FROM review_cards WHERE deleted = 0 AND state = 0")
    suspend fun countNew(): Int
}
