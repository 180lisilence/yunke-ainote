package com.yunke.ainote.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 记忆生命周期治理规则引擎（纯本地、无模型依赖）。
 *
 * 衰减分 decayScore：随时间流逝与低访问频次衰减；访问频次与置顶/重要性反向补偿。
 * 推荐浮现分：久未打开 + 标签/人物/地点共现 + 置顶/重要性，忽略次数越多权重越低。
 * 相似度：标题/正文的字符级 Jaccard 与关键词重合，用于近重复分组（模型增强后置）。
 */
object GovernanceEngine {

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * 计算一条条目当前衰减分（0~1），不落库；调用方按结果决定是否归档。
     * @param rate 衰减速率系数，来自设置。
     */
    fun decayScore(note: NoteEntity, now: Long, rate: Float): Float {
        val last = note.lastOpenedAt ?: note.createdAt
        val days = max(0L, (now - last) / DAY_MS)
        // 时间衰减：指数半衰，半衰基准 30 天，乘 rate 调节快慢。
        val halfLife = 30f / rate.coerceAtLeast(0.1f)
        val timeFactor = 0.5f.pow(days / halfLife)
        // 访问频次补偿：每回看一次小幅抬升，上限 1。
        val visitBoost = min(1f, note.accessCount / 8f)
        // 重要性补偿：置顶或高重要性延缓衰减。
        val importanceBoost = note.importance * 0.3f + if (note.isPinned) 0.2f else 0f
        val score = timeFactor * (0.55f + visitBoost * 0.25f) + importanceBoost * timeFactor
        return score.coerceIn(0f, 1f)
    }

    /**
     * 浮现推荐分（0~1）：越久未打开越高；共现标签/人物/地点越多越高；忽略次数反向压低。
     * @param contextTags/contextPeople/contextPlaces 近 7 天笔记的结构化集合，用于共现加分。
     */
    fun recommendationScore(
        note: NoteEntity,
        now: Long,
        contextTags: Set<String>,
        contextPeople: Set<String>,
        contextPlaces: Set<String>,
    ): Float {
        val last = note.lastOpenedAt ?: note.createdAt
        val days = max(0L, (now - last) / DAY_MS)
        // 久未打开：7 天后开始加分，90 天趋近饱和。
        val staleness = (min(days, 90L) / 90f).coerceIn(0f, 1f)
        val overlap = overlapRatio(note, contextTags, contextPeople, contextPlaces)
        val pinned = if (note.isPinned) 0.15f else 0f
        val ignorePenalty = min(0.6f, note.dismissCount * 0.15f)
        val score = staleness * 0.55f + overlap * 0.3f + pinned - ignorePenalty
        return score.coerceIn(0f, 1f)
    }

    /** 结构化字段共现率：与近期上下文集合的重合比例（0~1）。 */
    fun overlapRatio(
        note: NoteEntity,
        contextTags: Set<String>,
        contextPeople: Set<String>,
        contextPlaces: Set<String>,
    ): Float {
        if (contextTags.isEmpty() && contextPeople.isEmpty() && contextPlaces.isEmpty()) return 0f
        val noteTags = note.tags?.split(',').orEmpty().map { it.trim().lowercase() }.filter { it.isNotBlank() }
        val notePeople = note.people?.split(',').orEmpty().map { it.trim().lowercase() }.filter { it.isNotBlank() }
        val notePlaces = note.places?.split(',').orEmpty().map { it.trim().lowercase() }.filter { it.isNotBlank() }
        var hit = 0
        var total = 0
        noteTags.forEach { total++; if (it in contextTags) hit++ }
        notePeople.forEach { total++; if (it in contextPeople) hit++ }
        notePlaces.forEach { total++; if (it in contextPlaces) hit++ }
        if (total == 0) return 0f
        return hit.toFloat() / total
    }

    /** 近重复相似度（0~1）：标题相等 + 正文词面 Jaccard 加权。 */
    fun similarity(a: NoteEntity, b: NoteEntity): Float {
        if (a.id == b.id) return 0f
        val titleSim = titleSimilarity(a.title, b.title)
        val bodySim = jaccard(tokenize(a.rawText), tokenize(b.rawText))
        return (titleSim * 0.4f + bodySim * 0.6f).coerceIn(0f, 1f)
    }

    private fun titleSimilarity(a: String?, b: String?): Float {
        val ta = a?.trim()?.lowercase().orEmpty()
        val tb = b?.trim()?.lowercase().orEmpty()
        if (ta.isBlank() || tb.isBlank()) return 0f
        if (ta == tb) return 1f
        return jaccard(tokenize(ta), tokenize(tb))
    }

    /** 中文按 2 字滑窗 + 英文按词切分；粗粒度即可满足 MVP 分组。 */
    internal fun tokenize(text: String): Set<String> {
        val words = mutableSetOf<String>()
        val lower = text.lowercase()
        Regex("[a-z0-9]+").findAll(lower).forEach { words.add(it.value) }
        val cn = Regex("[一-鿿]+").findAll(lower).map { it.value }.joinToString("")
        for (i in 0..cn.length - 2) words.add(cn.substring(i, i + 2))
        return words
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val inter = (a intersect b).size
        val union = (a union b).size
        return inter.toFloat() / union
    }

    /** 把结构化字段拆成小写集合（供共现上下文构建）。 */
    fun fieldSets(note: NoteEntity): Triple<Set<String>, Set<String>, Set<String>> {
        val tags = note.tags?.split(',').orEmpty().map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val people = note.people?.split(',').orEmpty().map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val places = note.places?.split(',').orEmpty().map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        return Triple(tags, people, places)
    }
}
