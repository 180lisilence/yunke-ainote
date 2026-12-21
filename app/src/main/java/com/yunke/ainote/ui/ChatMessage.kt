package com.yunke.ainote.ui

import java.util.UUID

data class ChatMessage(
    val role: String, // user / assistant
    val content: String,
    val reasoning: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val id: String = UUID.randomUUID().toString(),
    /** 问答引用的本地笔记 id 列表（逗号分隔），供来源卡片展示。 */
    val refs: String? = null,
)
