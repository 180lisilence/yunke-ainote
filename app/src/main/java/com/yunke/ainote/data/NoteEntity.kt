package com.yunke.ainote.data

import com.yunke.ainote.core.config.AppConfig
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 记忆条目。M1 仅落地原文与基础字段；
 * cleanedText / title / summary / tags / people / places / mood / todo
 * 预留供 M3 本地 LLM 结构化整理填充。
 */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val rawText: String,
    val cleanedText: String? = null,
    val title: String? = null,
    val summary: String? = null,
    val tags: String? = null,
    val people: String? = null,
    val places: String? = null,
    val mood: String? = null,
    val todo: String? = null,
    /** text / voice */
    val source: String = AppConfig.SOURCE_TEXT,
    /** 内容形态，见 [NoteType]；旧数据默认 NOTE。 */
    val type: String = NoteType.NOTE.key,
    val folderId: String? = null,
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val isEncrypted: Boolean = false,
    /** 遗留兼容字段：现行 AES-GCM 盐已随密文 blob 前缀保存，本字段不参与密钥派生，仅为旧备份回搬保留。 */
    val encryptionSalt: String? = null,
    /** 形态子项 JSON 数组（清单/购物/计数/书签/时间线等）。 */
    val itemsJson: String? = null,
    /** 块堆叠 JSON 数组（正文段 / 清单块纵向排列）；为空时由 rawText/itemsJson 归一。 */
    val blocksJson: String? = null,
    /** 提醒触发时间戳（毫秒）；null 表示无提醒。 */
    val reminderAt: Long? = null,
    /** 单条加锁：列表显示锁标，点开需验证（本轮先落字段与标识）。 */
    val locked: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    /** 最近一次打开时间戳；null 表示从未回看。 */
    val lastOpenedAt: Long? = null,
    /** 累计打开次数，用于久未回看打分。 */
    val accessCount: Int = 0,
    /** 软删除时间戳；null 表示未删除 */
    val deletedAt: Long? = null,
    /** 治理置信度 0~1：本地规则/模型评估后对条目可靠性的打分，默认中性 0.5。 */
    val confidence: Float = 0.5f,
    /** 用户标记重要性 0~1，默认 0.5；置顶加权在此基础上叠加。 */
    val importance: Float = 0.5f,
    /** 信任级：trusted（本人记录）/ imported（外部导入）/ untrusted（隔离上下文，不进问答）。 */
    val trustLevel: String = TRUST_TRUSTED,
    /** 衰减分 0~1：随时间与低访问衰减，越低越倾向归档；由治理规则刷新。 */
    val decayScore: Float = 1f,
    /** 被「忽略」推荐位的次数；次数越多浮现权重越低。 */
    val dismissCount: Int = 0,
    /** 自动归档标记：低价值条目归置后不进默认列表，可在归档区恢复。 */
    val archived: Boolean = false,
    /** 墓碑标记：永久删除/过期条目留一条可验证删除记录，不参与检索与浮现。 */
    val tombstoned: Boolean = false,
) {
    companion object {
        const val TRUST_TRUSTED = "trusted"
        const val TRUST_IMPORTED = "imported"
        const val TRUST_UNTRUSTED = "untrusted"
    }
}
