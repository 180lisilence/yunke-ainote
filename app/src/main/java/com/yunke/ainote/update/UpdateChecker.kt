package com.yunke.ainote.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.yunke.ainote.data.AppConfig
import com.yunke.ainote.settings.SettingsStore
import com.yunke.ainote.log.AppLog
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** 服务端版本清单条目，字段名与更新器清单严格一致。 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val size: Long,
    val sha256: String,
    val notes: String,
    val force: Boolean,
)

/** 首次启动公告：清单中本应用最新条目的版本名与更新说明。 */
data class ReleaseNotice(
    val versionName: String,
    val notes: String,
)

/**
 * 统一更新器接入：拉取清单 JSON，比对本地 versionCode，
 * 下载 APK 后拉起系统安装器（Android 不做静默安装）。
 */
class UpdateChecker(private val context: Context) {

    private val store = SettingsStore(context)

    /** 本应用在统一商城的编号与包名，清单由更新器扫描后写入 manifest。 */
    companion object {
        const val APP_NO = AppConfig.APP_NO
        const val PACKAGE = AppConfig.PACKAGE_NAME
    }

    /** 拉取清单并返回比本地更新的条目；无更新或失败返回 null。 */
    fun check(): UpdateInfo? {
        val localCode = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        }.getOrDefault(0)

        val text = fetchManifestText()
            ?: throw IllegalStateException("更新清单暂时不可达，或所有来源验签未通过")

        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: throw IllegalStateException("更新清单解析失败")
        val apps = root.optJSONArray("apps") ?: throw IllegalStateException("更新清单缺少 apps 段")
        var target: JSONObject? = null
        for (i in 0 until apps.length()) {
            val item = apps.optJSONObject(i) ?: continue
            if (item.optString("packageName") == PACKAGE || item.optString("id") == PACKAGE) {
                target = item
                break
            }
        }
        val obj = target ?: return null

        val remoteCode = obj.optInt("versionCode", 0)
        if (remoteCode <= localCode) return null

        return UpdateInfo(
            versionCode = remoteCode,
            versionName = obj.optString("versionName", ""),
            url = obj.optString("url", ""),
            size = obj.optLong("size", 0L),
            sha256 = obj.optString("sha256", "").lowercase(),
            notes = obj.optString("notes", ""),
            force = obj.optBoolean("force", false),
        )
    }

    /**
     * 拉取清单中本应用条目的最新公告（版本名 + 更新说明），不做版本比对。
     * 清单不可达、验签未通过或条目缺失时返回 null，由界面走兜底文案。
     */
    fun fetchNotice(): ReleaseNotice? {
        val text = fetchManifestText() ?: return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val apps = root.optJSONArray("apps") ?: return null
        var entry: JSONObject? = null
        for (i in 0 until apps.length()) {
            val item = apps.optJSONObject(i) ?: continue
            if (item.optString("packageName") == PACKAGE || item.optString("id") == PACKAGE) {
                entry = item
                break
            }
        }
        val obj = entry ?: return null
        return ReleaseNotice(
            versionName = obj.optString("versionName", ""),
            notes = obj.optString("notes", ""),
        )
    }

    /**
     * 按兜底顺序依次请求清单端点：拉取正文 raw 字节与对应 .sig 签名，
     * 验签通过才采用该源；无签名或验签失败的源跳过。全部不可信返回 null。
     */
    private fun fetchManifestText(): String? {
        for (url in store.manifestUrls()) {
            val bodyBytes = fetchBytes(url) ?: continue
            val sig = fetchSignature("$url.sig")
            if (sig == null) {
                AppLog.w("Update", "清单缺少签名：$url")
                continue
            }
            if (!ManifestVerifier.verify(bodyBytes, sig)) {
                AppLog.w("Update", "清单验签失败：$url")
                continue
            }
            return String(bodyBytes, Charsets.UTF_8)
        }
        return null
    }

    private fun fetchBytes(url: String): ByteArray? {
        val conn = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull()
            ?: return null
        conn.apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code in 200..299 && bytes.isNotEmpty()) bytes else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchSignature(sigUrl: String): ByteArray? {
        val conn = runCatching { URL(sigUrl).openConnection() as HttpURLConnection }.getOrNull()
            ?: return null
        conn.apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code in 200..299 && bytes.isNotEmpty()) bytes else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /** 下载 APK 到应用私有缓存，返回文件；失败抛异常。支持断点续传由服务端保证。 */
    fun download(info: UpdateInfo, onProgress: (Int) -> Unit): File {
        if (info.url.isBlank()) throw IllegalStateException("清单缺少下载地址")
        val outDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val out = File(outDir, "${AppConfig.PACKAGE_NAME}-${info.versionCode}-${info.versionName}.apk")
        val tmp = File(outDir, out.name + ".part")

        val conn = (URL(info.url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 60000
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("下载失败 HTTP $code")
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.size
        var read = 0L
        tmp.outputStream().use { os ->
            conn.inputStream.use { input ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    os.write(buf, 0, n)
                    read += n
                    if (total > 0) onProgress((read * 100 / total).toInt().coerceIn(0, 100))
                }
            }
        }
        conn.disconnect()

        if (info.size > 0 && tmp.length() != info.size) {
            tmp.delete()
            throw IllegalStateException("安装包体积不符（期望 ${info.size}，实际 ${tmp.length()}）")
        }
        if (info.sha256.isNotBlank()) {
            val actual = sha256(tmp)
            if (actual != info.sha256) {
                tmp.delete()
                throw IllegalStateException("安装包校验失败（sha256 不一致）")
            }
        }
        verifySignature(tmp)
        if (out.exists()) out.delete()
        if (!tmp.renameTo(out)) {
            tmp.copyTo(out, overwrite = true)
            tmp.delete()
        }
        onProgress(100)
        return out
    }

    /** 拉起系统安装器；不做静默安装。 */
    fun install(apk: File) {
        val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        } else {
            Uri.fromFile(apk)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1048576)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** 校验下载包签名证书与当前安装包一致，防止被替换为篡改包。 */
    private fun verifySignature(apk: File) {
        val pm = context.packageManager
        val current = currentFingerprints(pm)
        val archive = archiveFingerprints(pm, apk)
        if (archive.isEmpty()) throw IllegalStateException("安装包签名无法解析")
        if (current.isEmpty() || archive != current) {
            apk.delete()
            throw IllegalStateException("安装包签名与当前应用不一致，已拒绝安装")
        }
    }

    private fun currentFingerprints(pm: PackageManager): Set<String> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.let { it.apkContentsSigners.map { s -> fingerprint(s.toByteArray()) }.toSet() }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                    ?.map { fingerprint(it.toByteArray()) }?.toSet()
            }
        }.getOrNull().orEmpty()
    }

    private fun archiveFingerprints(pm: PackageManager, apk: File): Set<String> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                    ?.signingInfo?.let { it.apkContentsSigners.map { s -> fingerprint(s.toByteArray()) }.toSet() }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNATURES)?.signatures
                    ?.map { fingerprint(it.toByteArray()) }?.toSet()
            }
        }.getOrNull().orEmpty()
    }

    private fun fingerprint(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
