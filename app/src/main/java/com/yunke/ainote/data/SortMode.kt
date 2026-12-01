package com.yunke.ainote.data

/** 笔记排序：修改/创建时间 × 新到旧/旧到新。 */
enum class SortMode(val key: String, val label: String) {
    UPDATED_DESC("updated_desc", "按修改时间：新到旧"),
    UPDATED_ASC("updated_asc", "按修改时间：旧到新"),
    CREATED_DESC("created_desc", "按创建时间：新到旧"),
    CREATED_ASC("created_asc", "按创建时间：旧到新");

    companion object {
        val DEFAULT = UPDATED_DESC
        fun fromKey(key: String?): SortMode =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
