package com.yunke.ainote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcEvaluatorTest {

    @Test
    fun `加减乘除与括号`() {
        assertEquals("6", CalcEvaluator.evaluate("(1+2)*2"))
        assertEquals("1", CalcEvaluator.evaluate("4/4"))
        assertEquals("7", CalcEvaluator.evaluate("1+2*3"))
    }

    @Test
    fun `小数与全角运算符`() {
        assertEquals("2.5", CalcEvaluator.evaluate("1.25＋1.25"))
    }

    @Test
    fun `除零与非法字符返回 null`() {
        assertNull(CalcEvaluator.evaluate("1/0"))
        assertNull(CalcEvaluator.evaluate("1+a"))
        assertNull(CalcEvaluator.evaluate("(1+2"))
        assertNull(CalcEvaluator.evaluate(""))
        assertNull(CalcEvaluator.evaluate(null))
    }
}
