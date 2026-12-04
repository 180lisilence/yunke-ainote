package com.yunke.ainote.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface ChatMessageDao {

    @Insert
    suspend fun insert(msg: ChatMessageEntity)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun loadForSession(sessionId: String): List<ChatMessageEntity>

    /** 仅保留每个会话最近 [keep] 条，超出的最旧记录删除。 */
    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId AND id NOT IN (SELECT id FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt DESC LIMIT :keep)")
    suspend fun trimHistory(sessionId: String, keep: Int)
}
