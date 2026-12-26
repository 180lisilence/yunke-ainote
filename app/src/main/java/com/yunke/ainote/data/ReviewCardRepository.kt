package com.yunke.ainote.data

import java.util.UUID

/** 复习评分档位。 */
enum class ReviewRating { AGAIN, HARD, GOOD }

/**
 * 复习卡仓库：规则从笔记成卡 + 本地 FSRS-6 间隔调度。全程离线，不调模型、不连服务端。
 */
class ReviewCardRepository(
    private val dao: ReviewCardDao,
    private val noteDao: NoteDao,
) {

    fun observeDue(now: Long) = dao.observeDue(now)
    fun observeActive() = dao.observeActive()
    suspend fun countDue(now: Long) = dao.countDue(now)
    suspend fun countNew() = dao.countNew()

    /**
     * 从一篇（已解密的明文）笔记生成复习卡；同来源短句去重。返回本次新增卡片数。
     */
    suspend fun generateForNote(note: NoteEntity): Int {
        val existing = dao.sourceTextsForNote(note.id).toSet()
        val candidates = extractCandidates(note).filter { it.text.isNotBlank() && it.text !in existing }
        if (candidates.isEmpty()) return 0

        val now = System.currentTimeMillis()
        var added = 0
        candidates.take(MAX_CARDS_PER_NOTE).forEach { c ->
            val front = c.text.take(FRONT_MAX)
            val back = c.text
            dao.upsert(
                ReviewCardEntity(
                    id = UUID.randomUUID().toString(),
                    noteId = note.id,
                    front = front,
                    back = back,
                    sourceText = c.text,
                    state = STATE_NEW,
                    dueAt = now,
                    intervalMin = 0,
                    stability = 0f,
                    difficulty = 5f,
                    elapsedDays = 0f,
                    scheduledDays = 0f,
                    reps = 0,
                    lapses = 0,
                    lastReviewAt = null,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            added++
        }
        return added
    }

    /** 评分后按 FSRS-6 规则重排下次到期时间与记忆状态。 */
    suspend fun review(cardId: String, rating: ReviewRating) {
        val card = dao.getById(cardId) ?: return
        val now = System.currentTimeMillis()

        val result = if (card.reps == 0 && card.lastReviewAt == null) {
            // 新卡首次评分：用评分对应的初始稳定度/难度
            FsrsScheduler.initialState(rating)
        } else {
            val elapsedDays = if (card.lastReviewAt != null) {
                ((now - card.lastReviewAt) / 86_400_000.0).toFloat()
            } else 0f
            FsrsScheduler.schedule(
                stability = card.stability,
                difficulty = card.difficulty,
                elapsedDays = elapsedDays,
                rating = rating,
            )
        }

        val newReps = card.reps + 1
        val newLapses = card.lapses + if (rating == ReviewRating.AGAIN) 1 else 0
        val newState = when {
            rating == ReviewRating.AGAIN -> STATE_RELEARNING
            card.state == STATE_NEW || card.state == STATE_LEARNING -> STATE_REVIEW
            else -> STATE_REVIEW
        }

        dao.upsert(
            card.copy(
                state = newState,
                dueAt = now + result.intervalMin * 60_000L,
                intervalMin = result.intervalMin,
                stability = result.stability,
                difficulty = result.difficulty,
                elapsedDays = result.elapsedDays,
                scheduledDays = result.scheduledDays,
                reps = newReps,
                lapses = newLapses,
                lastReviewAt = now,
                updatedAt = now,
            ),
        )
    }

    /** 按主键取笔记实体，供复习页校验/跳转；避免 ViewModel 直接持有 NoteDao。 */
    suspend fun noteById(id: String): NoteEntity? = noteDao.getById(id)

    suspend fun softDelete(id: String) = dao.softDelete(id, System.currentTimeMillis())

    /** 笔记永久删除时连带清理其复习卡。 */
    suspend fun deleteForNote(noteId: String) = dao.deleteForNote(noteId)

    /** 抽取成卡候选：待办 → 子项 → 正文短句。 */
    private fun extractCandidates(note: NoteEntity): List<CardCandidate> {
        val out = LinkedHashSet<CardCandidate>()
        splitField(note.todo).forEach { out += CardCandidate(it) }
        note.itemsJson.toItems().forEach { item ->
            val text = listOfNotNull(item.text.ifBlank { null }, item.extra?.ifBlank { null })
                .joinToString("：")
            if (text.isNotBlank()) out += CardCandidate(text)
        }
        val body = note.cleanedText?.ifBlank { null } ?: note.rawText
        splitSentences(body).forEach { out += CardCandidate(it) }
        return out.toList()
    }

    private fun splitField(raw: String?): List<String> =
        raw?.split(Regex("[，,、;；/]+"))?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()

    private fun splitSentences(text: String?): List<String> {
        val t = text?.trim().orEmpty()
        if (t.isBlank()) return emptyList()
        return t.split(Regex("[。！？；\n]"))
            .map { it.trim() }
            .filter { it.length in 4..80 }
    }

    private data class CardCandidate(val text: String)

    companion object {
        private const val STATE_NEW = 0
        private const val STATE_LEARNING = 1
        private const val STATE_REVIEW = 2
        private const val STATE_RELEARNING = 3

        private const val MAX_CARDS_PER_NOTE = 8
        private const val FRONT_MAX = 16
    }
}
