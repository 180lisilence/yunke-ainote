package com.yunke.ainote.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 条目间的认知演化关系（方向九：时间演化知识图谱）。
 *
 * 区别于静态归属双链：一条笔记如何被补充、证实、推翻、取代。
 * 关系方向：source → target。
 *  - Replaces：source 取代 target（旧结论被新记录替换）
 *  - Enriches：source 补充 target（细化/扩展原条目）
 *  - Confirms：source 印证 target（独立记录相互印证）
 *  - Challenges：source 质疑 target（说法冲突，需用户裁决）
 *
 * 只标注与并排呈现，不自动选边、不静默改删；confidence 为规则/模型抽取置信度。
 */
@Entity(
    tableName = "note_relations",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["targetId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sourceId"), Index("targetId"), Index("type")],
)
data class NoteRelationEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val targetId: String,
    /** 关系类型，见 [RelationType]。 */
    val type: String,
    /** 抽取来源：rule / model / manual。 */
    val source: String = REL_SOURCE_RULE,
    /** 抽取置信度 0~1。 */
    val confidence: Float = 0.5f,
    /** 用户是否已确认/裁决；未确认时仅并排展示。 */
    val resolved: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
) {
    companion object {
        const val REPLACES = "replaces"
        const val ENRICHES = "enriches"
        const val CONFIRMS = "confirms"
        const val CHALLENGES = "challenges"

        const val REL_SOURCE_RULE = "rule"
        const val REL_SOURCE_MODEL = "model"
        const val REL_SOURCE_MANUAL = "manual"

        val ALL = listOf(REPLACES, ENRICHES, CONFIRMS, CHALLENGES)

        fun label(type: String): String = when (type) {
            REPLACES -> "取代"
            ENRICHES -> "补充"
            CONFIRMS -> "印证"
            CHALLENGES -> "冲突"
            else -> type
        }
    }
}
