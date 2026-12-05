package com.yunke.ainote.data

import kotlin.math.abs
import kotlin.math.truncate

/**
 * 纯本地、无脚本引擎的四则表达式求值器。
 * 支持数字（整数 / 小数）、`+ - * /`、括号、前导负号；全角运算符容错转换。
 * 除零、括号不匹配、非法字符、结果非有限数时返回 null，不抛异常到 UI 层。
 */
object CalcEvaluator {

    /** 求值并格式化为可展示字符串；无法计算返回 null。 */
    fun evaluate(expr: String?): String? {
        val source = normalize(expr) ?: return null
        val parser = Parser(source)
        val value = runCatching { parser.parseExpression() }.getOrNull() ?: return null
        if (!parser.atEnd()) return null
        if (!value.isFinite()) return null
        return format(value)
    }

    private fun normalize(expr: String?): String? {
        if (expr.isNullOrBlank()) return null
        var s = expr.trim()
            .replace('＋', '+').replace('－', '-').replace('×', '*').replace('÷', '/')
            .replace('（', '(').replace('）', ')')
            .replace(" ", "")
        if (s.isEmpty()) return null
        // 仅保留合法字符，其余直接判非法。
        if (!s.all { it.isDigit() || it in "+-*/()." }) return null
        return s
    }

    private fun format(value: Double): String {
        if (abs(value - truncate(value)) < 1e-9) {
            return truncate(value).toLong().toString()
        }
        val rounded = String.format("%.6f", value).trimEnd('0').trimEnd('.')
        return rounded.ifBlank { value.toString() }
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun atEnd(): Boolean = pos >= s.length

        fun parseExpression(): Double {
            var value = parseTerm()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val right = parseTerm()
                value = if (op == '+') value + right else value - right
            }
            return value
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val right = parseFactor()
                value = when (op) {
                    '*' -> value * right
                    else -> {
                        if (right == 0.0) throw IllegalArgumentException("divide by zero")
                        value / right
                    }
                }
            }
            return value
        }

        private fun parseFactor(): Double {
            if (pos >= s.length) throw IllegalArgumentException("unexpected end")
            when (s[pos]) {
                '+' -> { pos++; return parseFactor() }
                '-' -> { pos++; return -parseFactor() }
                '(' -> {
                    pos++
                    val inner = parseExpression()
                    if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("missing )")
                    pos++
                    return inner
                }
            }
            return parseNumber()
        }

        private fun parseNumber(): Double {
            val start = pos
            var dotCount = 0
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                if (s[pos] == '.') dotCount++
                pos++
            }
            if (pos == start || dotCount > 1) throw IllegalArgumentException("bad number")
            return s.substring(start, pos).toDoubleOrNull()
                ?: throw IllegalArgumentException("bad number")
        }
    }
}
