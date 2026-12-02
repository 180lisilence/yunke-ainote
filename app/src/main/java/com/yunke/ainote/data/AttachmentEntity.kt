package com.yunke.ainote.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 文档附件元数据。二进制文件存于应用私有目录 files/attachments/，
 * [storageName] 为该目录下的实际文件名；[displayName] 保留用户原始文件名。
 * [noteId] 预留关联到具体笔记，独立附件可为 null。
 */
@Entity(tableName = "attachments")
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val noteId: String? = null,
    val displayName: String,
    val mimeType: String? = null,
    val size: Long,
    val storageName: String,
    val createdAt: Long,
)
