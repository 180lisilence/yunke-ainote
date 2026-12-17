package com.yunke.ainote.data

import kotlin.math.E
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 本地 FSRS-6 间隔重复调度器（纯 Kotlin，无外部依赖，断网可用）。
 *
 * 公式与默认权重对齐开源 py-fsrs（FSRS-6，21 个权重）；权重取公开默认值，不自行调参。
 * 界面三档评分映射到 FSRS 评分：忘记=Again(1)、模糊=Hard(2)、认识=Good(3)；
 * 不单独提供 Easy 档。
 *
 * 记忆状态：稳定度 S（天，R 从 100% 降到目标保持率所需天数）、难度 D（1~10）、
 * 可提取性 R（距上次复习经过 t 天后的回忆概率）。
 */
object FsrsScheduler {

    /** FSRS-6 公开默认权重（w0~w20）。 */
    private val W = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001,
        1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014,
        1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
    )

    private const val STABILITY_MIN = 0.001
    private const val DIFFICULTY_MIN = 1.0
    private const val DIFFICULTY_MAX = 10.0
    private const val INTERVAL_MIN_DAYS = 1L
    private const val INTERVAL_MAX_DAYS = 36500L

    /** 目标保持率：下次复习时预测回忆概率不低于该值。 */
    private const val DESIRED_RETENTION = 0.9

    /** 遗忘曲线衰减系数（-w20）。 */
    private val DECAY: Double = -W[20]

    /** 曲线缩放因子：R(S, S) ≈ 0.9。 */
    private val FACTOR: Double = 0.9.pow(1.0 / DECAY) - 1.0

    /** 评分档位对应的 FSRS 评分编号：Again=1，Hard=2，Good=3。 */
    fun ratingCode(rating: ReviewRating): Int = when (rating) {
        ReviewRating.AGAIN -> 1
        ReviewRating.HARD -> 2
        ReviewRating.GOOD -> 3
    }

    /** 计算当前可提取性 R：距上次复习 elapsedDays 天后回忆概率。 */
    fun retrievability(stability: Float, elapsedDays: Float): Float {
        if (stability <= 0f) return 0f
        val t = max(0.0, elapsedDays.toDouble())
        val r = (1.0 + FACTOR * t / stability) * DECAY
        return r.coerceIn(0.0, 1.0).toFloat()
    }

    /**
     * 对一张已存在的卡片做一次评分调度，返回更新后的记忆状态与下次间隔（分钟）。
     * 新学卡片在首次评分前由 [initialState] 给出初值。
     */
    fun schedule(
        stability: Float,
        difficulty: Float,
        elapsedDays: Float,
        rating: ReviewRating,
    ): FsrsResult {
        val g = ratingCode(rating)
        val s0 = stability.toDouble()
        val d0 = difficulty.toDouble()
        val r = retrievability(s0.toFloat(), elapsedDays)

        // 难度更新（含均值回归）
        val nextDifficulty = nextDifficulty(d0, g)
        // 稳定度更新：遗忘走 forget，其余走 recall
        val nextStability = if (rating == ReviewRating.AGAIN) {
            nextForgetStability(d0, s0, r.toDouble())
        } else {
            nextRecallStability(d0, s0, r.toDouble(), g)
        }

        val stabilityClamped = nextStability.coerceAtLeast(STABILITY_MIN).toFloat()
        val difficultyClamped = nextDifficulty.coerceIn(DIFFICULTY_MIN, DIFFICULTY_MAX).toFloat()

        val intervalDays = nextIntervalDays(stabilityClamped)
        return FsrsResult(
            stability = stabilityClamped,
            difficulty = difficultyClamped,
            elapsedDays = 0f,
            scheduledDays = intervalDays.toFloat(),
            intervalMin = intervalDays * 60L,
        )
    }

    /** 新学卡片首次评分前的初始记忆状态（稳定度/难度按评分编号取初值）。 */
    fun initialState(rating: ReviewRating): FsrsResult {
        val g = ratingCode(rating)
        val s = W[g - 1].coerceAtLeast(STABILITY_MIN)
        val d = initialDifficulty(g)
        val intervalDays = nextIntervalDays(s.toFloat())
        return FsrsResult(
            stability = s.toFloat(),
            difficulty = d.toFloat(),
            elapsedDays = 0f,
            scheduledDays = intervalDays.toFloat(),
            intervalMin = intervalDays * 60L,
        )
    }

    private fun initialDifficulty(g: Int): Double {
        val d = W[4] - exp(W[5] * (g - 1.0)) + 1.0
        return d.coerceIn(DIFFICULTY_MIN, DIFFICULTY_MAX)
    }

    private fun nextDifficulty(d: Double, g: Int): Double {
        val target = initialDifficulty(4) // Easy(4) 对应的初始难度
        val deltaD = -(W[6] * (g - 3.0))
        val linear = (DIFFICULTY_MAX - d) * deltaD / 9.0
        val dPrime = d + linear
        val next = W[7] * target + (1.0 - W[7]) * dPrime
        return next.coerceIn(DIFFICULTY_MIN, DIFFICULTY_MAX)
    }

    private fun nextForgetStability(d: Double, s: Double, r: Double): Double {
        val longTerm = W[11] * d.pow(-W[12]) * (((s + 1.0).pow(W[13])) - 1.0) *
            exp((1.0 - r) * W[14])
        val shortTerm = s / exp(W[17] * W[18])
        return min(longTerm, shortTerm)
    }

    private fun nextRecallStability(d: Double, s: Double, r: Double, g: Int): Double {
        val hardPenalty = if (g == 2) W[15] else 1.0
        val easyBonus = 1.0 // 三档无 Easy；保留公式位
        return s * (
            1.0 + exp(W[8]) * (11.0 - d) * s.pow(-W[9]) *
                (exp((1.0 - r) * W[10]) - 1.0) * hardPenalty * easyBonus
        )
    }

    private fun nextIntervalDays(stability: Float): Long {
        val interval = (stability / FACTOR) * (DESIRED_RETENTION.pow(1.0 / DECAY) - 1.0)
        val rounded = Math.round(interval)
        return rounded.coerceIn(INTERVAL_MIN_DAYS, INTERVAL_MAX_DAYS)
    }
}

/** 一次调度后的输出状态。 */
data class FsrsResult(
    val stability: Float,
    val difficulty: Float,
    val elapsedDays: Float,
    val scheduledDays: Float,
    val intervalMin: Long,
)
