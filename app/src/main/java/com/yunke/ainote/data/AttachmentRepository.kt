package com.yunke.ainote.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.yunke.ainote.core.config.AppConfig
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID

/**
 * 附件仓库：把 SAF 选取的文件复制到应用私有目录 files/attachments/，
 * 元数据入库；删除时同时清理私有文件与库记录。
 */
class AttachmentRepository(
    private val context: Context,
    private val dao: AttachmentDao,
) {
    val attachments: Flow<List<AttachmentEntity>> = dao.observeAll()

    /** 某条笔记下的附件。 */
    fun attachmentsForNote(noteId: String): Flow<List<AttachmentEntity>> =
        dao.observeForNote(noteId)

    private val baseDir: File
        get() = File(context.filesDir, AppConfig.DIR_ATTACHMENTS).apply { mkdirs() }

    /** 单个附件大小上限：50 MB，超限拒绝入库。 */
    private val maxSizeBytes: Long = 50L * 1024 * 1024

    fun fileFor(attachment: AttachmentEntity): File =
        File(baseDir, attachment.storageName)

    /** 从 SAF Uri 复制到私有目录并入库；返回新建的附件记录。可挂到具体笔记。 */
    suspend fun importUri(uri: Uri, noteId: String? = null): AttachmentEntity {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(resolver, uri) ?: "附件"
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()

        val ext = extensionOf(displayName, mimeType)
        val id = UUID.randomUUID().toString()
        val storageName = "$id.$ext"
        val target = File(baseDir, storageName)
        val tmp = File(baseDir, "$storageName.tmp")

        val input = runCatching { resolver.openInputStream(uri) }.getOrNull()
            ?: throw IllegalStateException("无法读取所选文件")
        input.use { stream ->
            requireNotNull(stream) { "无法读取所选文件" }
            tmp.outputStream().use { out -> stream.copyTo(out) }
        }
        if (!tmp.exists() || tmp.length() == 0L) {
            tmp.delete()
            throw IllegalStateException("所选文件为空或不可读")
        }
        if (tmp.length() > maxSizeBytes) {
            tmp.delete()
            throw IllegalStateException("附件超过 50 MB 上限，请压缩后再添加")
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }

        val entity = AttachmentEntity(
            id = id,
            noteId = noteId,
            displayName = displayName,
            mimeType = mimeType,
            size = target.length(),
            storageName = storageName,
            createdAt = System.currentTimeMillis(),
        )
        dao.upsert(entity)
        return entity
    }

    /** 删除附件：先删私有文件，再清库记录；文件缺失不阻断库清理。 */
    suspend fun delete(id: String) {
        val existing = dao.getById(id) ?: return
        runCatching { File(baseDir, existing.storageName).delete() }
        dao.delete(id)
    }

    private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? {
        return runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun extensionOf(name: String, mimeType: String?): String {
        val dot = name.lastIndexOf('.')
        if (dot in 0 until name.length - 1) {
            return name.substring(dot + 1).lowercase().take(16).ifBlank { "bin" }
        }
        return when (mimeType) {
            "application/pdf" -> "pdf"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "audio/mpeg" -> "mp3"
            "audio/ogg" -> "ogg"
            "text/plain" -> "txt"
            "application/zip" -> "zip"
            else -> "bin"
        }
    }
}
