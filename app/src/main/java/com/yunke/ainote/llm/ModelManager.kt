package com.yunke.ainote.llm

import android.content.Context
import android.os.StatFs
import com.yunke.ainote.data.AppConfig
import com.yunke.ainote.log.AppLog
import com.yunke.ainote.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class ModelState { IDLE, LOADING, LOADED, ERROR }

/** 内置模型就位状态：未下载 / 下载中 / 就绪 / 失败。 */
enum class BuiltinStatus { NOT_COPIED, COPYING, READY, ERROR }

/**
 * 模型与推理引擎管理：内置模型按需下载到私有目录、模型目录扫描、加载状态、加载/释放/对话。
 * 模型不打进 APK，首次使用本地通道时从内置/可配置端点列表下载（支持断点续传由服务端保证）。
 * native 侧通过 LlmEngine 桥接 llama.cpp 加载 GGUF。
 */
class ModelManager(context: Context) {

    private val appContext = context.applicationContext
    private val engine = LlmEngine()
    private val store = SettingsStore(appContext)

    private val _state = MutableStateFlow(ModelState.IDLE)
    val state: StateFlow<ModelState> = _state.asStateFlow()

    private val _currentModel = MutableStateFlow<String?>(null)
    val currentModel: StateFlow<String?> = _currentModel.asStateFlow()

    private val _builtinStatus = MutableStateFlow(BuiltinStatus.NOT_COPIED)
    val builtinStatus: StateFlow<BuiltinStatus> = _builtinStatus.asStateFlow()

    private val _builtinProgress = MutableStateFlow(0f)
    val builtinProgress: StateFlow<Float> = _builtinProgress.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    /** 最近一次本地模型加载/对话失败原因，供界面透出。 */
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    val modelDir: File = File(appContext.filesDir, AppConfig.DIR_MODELS).apply { mkdirs() }

    /** 引擎锁：llama.cpp 上下文非线程安全，加载/推理/释放必须串行，杜绝并发 decode 竞争。 */
    private val engineLock = Any()

    companion object {
        /** 内置 GGUF 落地文件名、下载地址与校验哈希。 */
        const val BUILTIN_MODEL_NAME = "Qwen3-0.6B-Q4_0.gguf"
        const val MODEL_SHA256 = "33bcc57074ec7b6eada5a90651ee546ec0c2b271002c22baf9f1b2dd1e8f75cb"
        /** 下载前预留的最低可用空间（字节）。 */
        private const val MIN_FREE_BYTES = 300L * 1024 * 1024
        /** 对外脱敏文案：详细原因只进日志页。 */
        const val ERR_DOWNLOAD = "下载失败，请移步至日志页面查看详情"
        const val ERR_LOAD = "加载失败，请移步至日志页面查看详情"
    }

    /**
     * 确保内置模型已下载到私有模型目录。
     * 已就位则直接返回；否则流式下载并更新进度。须在 IO 线程调用。
     */
    fun ensureBuiltin() {
        val target = File(modelDir, BUILTIN_MODEL_NAME)
        if (target.exists() && target.length() > 0) {
            _builtinStatus.value = BuiltinStatus.READY
            _builtinProgress.value = 1f
            return
        }

        _builtinStatus.value = BuiltinStatus.COPYING
        _builtinProgress.value = 0f

        runCatching {
            val avail = availableBytes()
            if (avail in 1 until MIN_FREE_BYTES) {
                throw IllegalStateException("存储空间不足，请清理后重试")
            }
            val tmp = File(modelDir, BUILTIN_MODEL_NAME + ".part")
            var lastErr: Throwable? = null
            var downloaded = false
            for (url in store.modelUrls()) {
                if (downloaded) continue
                tmp.delete()
                runCatching { downloadModelFrom(url, tmp) }
                    .onFailure { lastErr = it; tmp.delete(); AppLog.e("Model", "模型端点失败：$url", it) }
                    .onSuccess { downloaded = true }
            }
            if (!downloaded) throw lastErr ?: IllegalStateException("模型下载失败")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            if (target.length() <= 0) throw IllegalStateException("模型文件为空")
            if (MODEL_SHA256.isNotBlank() && sha256(target) != MODEL_SHA256) {
                target.delete()
                throw IllegalStateException("模型校验失败（sha256 不一致）")
            }
            _builtinStatus.value = BuiltinStatus.READY
            _builtinProgress.value = 1f
        }.onFailure {
            File(modelDir, BUILTIN_MODEL_NAME + ".part").delete()
            AppLog.e("Model", "内置模型下载失败", it)
            _builtinStatus.value = BuiltinStatus.ERROR
            _builtinProgress.value = 0f
            _lastError.value = ERR_DOWNLOAD
        }
    }

    /** 从单个端点把模型读到临时文件；失败抛异常，由调用方换下一个端点兜底。 */
    private fun downloadModelFrom(url: String, tmp: File) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 60000
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("模型下载失败 HTTP $code")
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: 0L
        var read = 0L
        tmp.outputStream().use { out ->
            conn.inputStream.use { input ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    read += n
                    _builtinProgress.value = if (total > 0) read.toFloat() / total else 0f
                }
            }
        }
        conn.disconnect()
    }

    fun listModels(): List<File> =
        modelDir.listFiles { f -> f.isFile && f.extension == "gguf" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun load(modelPath: String) = synchronized(engineLock) {
        _state.value = ModelState.LOADING
        try {
            engine.load(modelPath)
            _currentModel.value = File(modelPath).name
            _lastError.value = null
            _state.value = ModelState.LOADED
        } catch (t: Throwable) {
            _currentModel.value = null
            AppLog.e("Model", "模型加载失败", t)
            _lastError.value = ERR_LOAD
            _state.value = ModelState.ERROR
        }
    }

    /** 内置模型文件是否已就位。 */
    fun builtinFile(): File = File(modelDir, BUILTIN_MODEL_NAME)

    /** 内置模型就位且尚未加载时，自动下载并加载；须在 IO 线程调用。 */
    fun autoLoadBuiltin() {
        if (_state.value == ModelState.LOADED) return
        ensureBuiltin()
        val f = builtinFile()
        if (f.exists() && f.length() > 0) {
            load(f.absolutePath)
        }
    }

    fun chat(prompt: String): String = synchronized(engineLock) { engine.chat(prompt) }

    private fun availableBytes(): Long =
        runCatching { StatFs(modelDir.absolutePath).availableBytes }.getOrDefault(0L)

    private fun sha256(file: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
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

    fun release() = synchronized(engineLock) {
        engine.release()
        _currentModel.value = null
        _lastError.value = null
        _state.value = ModelState.IDLE
    }
}
