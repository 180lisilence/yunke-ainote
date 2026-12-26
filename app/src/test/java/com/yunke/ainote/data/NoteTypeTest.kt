package com.yunke.ainote.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTypeTest {

    @Test
    fun `未知类型回退笔记`() {
        assertEquals(NoteType.NOTE, NoteType.fromKey(null))
        assertEquals(NoteType.NOTE, NoteType.fromKey("NOT_EXIST"))
    }

    @Test
    fun `已知类型精确匹配`() {
        assertEquals(NoteType.LIST, NoteType.fromKey("LIST"))
    }
}
