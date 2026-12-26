package com.yunke.ainote.data

/**
 * 对话消息持久化仓库：收口 [ChatMessageDao]，
 * 让 ChatViewModel 只依赖仓库而不直接接触 Room DAO。
 */
class ChatMessageRepository(private val dao: ChatMessageDao) {

    suspend fun loadForSession(sessionId: String): List<ChatMessageEntity> =
        dao.loadForSession(sessionId)

    suspend fun insert(message: ChatMessageEntity) = dao.insert(message)

    /** 仅保留每个会话最近 [keep] 条，超出的最旧记录删除。 */
    suspend fun trimHistory(sessionId: String, keep: Int) =
        dao.trimHistory(sessionId, keep)
}
