package com.yunke.ainote.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 复习卡（本地 FSRS 间隔重复调度）。卡片与源笔记隔离：不往源笔记正文写卡片标记，
 * 删除源笔记时连带清理其卡片。调度为本地 FSRS-6，断网可用，不调模型、不连服务端。
 *
 * @param state 0=新学，1=学习中，2=已进入复习循环，3=遗忘后重学。
 * @param dueAt 下次到期时间戳（毫秒）。
 * @param intervalMin 当前间隔（分钟），由 FSRS 调度结果换算。
 * @param stability 记忆稳定度（天）：R 从 100% 降到目标保持率所需天数，FSRS 状态量。
 * @param difficulty 记忆难度（1~10），FSRS 状态量。
 * @param elapsedDays 上次复习到本次复习经过的天数（浮点，FSRS 计算用）。
 * @param scheduledDays 上次调度出的间隔天数（FSRS 计算用）。
 * @param reps 成功复习次数；lapses 遗忘次数。
 * @param lastReviewAt 最近一次复习时间戳（毫秒）；null 表示尚未复习。
 */
@Entity(tableName = "review_cards")
data class ReviewCardEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val front: String,
    val back: String,
    /** 成卡来源原文短句，用于去重。 */
    val sourceText: String,
    val state: Int = 0,
    val dueAt: Long,
    val intervalMin: Long = 0,
    /** FSRS 稳定度（天）。 */
    val stability: Float = 0f,
    /** FSRS 难度（1~10）。 */
    val difficulty: Float = 5f,
    /** 距上次复习经过天数（浮点）。 */
    val elapsedDays: Float = 0f,
    /** 上次调度间隔天数（浮点）。 */
    val scheduledDays: Float = 0f,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
)
