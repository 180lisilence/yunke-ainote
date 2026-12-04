package com.yunke.ainote.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 复习卡（本地间隔重复调度）。卡片与源笔记隔离：不往源笔记正文写卡片标记，
 * 删除源笔记时连带清理其卡片。调度为本地 SM-2 简化版，断网可用。
 *
 * @param state 0=新学，1=学习中，2=已进入复习循环。
 * @param dueAt 下次到期时间戳（毫秒）。
 * @param intervalMin 当前间隔（分钟）。
 * @param ease 难度系数（初始 2.5，下限 1.3）。
 * @param reps 成功复习次数；lapses 遗忘次数。
 * @param deleted 软删/暂停标记，便于误删恢复；回收站笔记的卡片不参与到期队列。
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
    val ease: Float = 2.5f,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
)
