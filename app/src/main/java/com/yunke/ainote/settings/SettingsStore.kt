package com.yunke.ainote.settings

import android.content.Context
import com.yunke.ainote.core.config.AppConfig

/** 对话通道：本地 GGUF 模型 / 云端 OpenAI 兼容 API。 */
enum class ChannelType { LOCAL, REMOTE }

/** 云端 API 配置（用户自填，存本地 SharedPreferences）。 */
data class RemoteConfig(
    val baseUrl: String,
    val apiKey: String,
    val modelName: String,
) {
    /** 未开启鉴权的本地/私有端点 apiKey 可留空；仅要求地址与模型名齐备。 */
    val isReady: Boolean
        get() = baseUrl.isNotBlank() && modelName.isNotBlank()

    companion object {
        const val DEFAULT_BASE = "https://api.deepseek.com/v1"
        const val DEFAULT_MODEL = "deepseek-chat"
    }
}

/** 配置持久化：通道选择 + 云端接入参数。 */
class SettingsStore(private val context: Context) {

    private val sp = context.getSharedPreferences(AppConfig.PREFS_MAIN, Context.MODE_PRIVATE)

    var channel: ChannelType
        get() = runCatching {
            ChannelType.valueOf(sp.getString(KEY_CHANNEL, ChannelType.LOCAL.name)!!)
        }.getOrDefault(ChannelType.LOCAL)
        set(value) = sp.edit().putString(KEY_CHANNEL, value.name).apply()

    fun remoteConfig(): RemoteConfig = RemoteConfig(
        baseUrl = sp.getString(KEY_BASE, RemoteConfig.DEFAULT_BASE) ?: RemoteConfig.DEFAULT_BASE,
        apiKey = unsealApiKey(),
        modelName = sp.getString(KEY_MODEL, RemoteConfig.DEFAULT_MODEL) ?: RemoteConfig.DEFAULT_MODEL,
    )

    fun saveRemoteConfig(cfg: RemoteConfig) {
        sp.edit()
            .putString(KEY_BASE, cfg.baseUrl.trim())
            .putString(KEY_KEY, sealApiKey(cfg.apiKey.trim()))
            .putString(KEY_MODEL, cfg.modelName.trim())
            .apply()
    }

    /** apiKey 密封落库；空值存空串。兼容旧版明文：读到明文自动转密封。 */
    private fun sealApiKey(plain: String): String =
        if (plain.isBlank()) "" else runCatching { PinSealer.seal(context, plain) }.getOrDefault(plain)

    private fun unsealApiKey(): String {
        val raw = sp.getString(KEY_KEY, "") ?: ""
        if (raw.isBlank()) return ""
        if (PinSealer.isSealed(raw)) {
            return runCatching { PinSealer.unseal(context, raw) }.getOrNull() ?: ""
        }
        // 旧版明文迁移：读出后立即改写为密封形式
        sp.edit().putString(KEY_KEY, sealApiKey(raw)).apply()
        return raw
    }

    fun chatParams(): ChatParams = ChatParams(
        temperature = sp.getString(KEY_TEMP, "0.7")?.toFloatOrNull() ?: 0.7f,
        maxTokens = sp.getString(KEY_MAXTOK, "2048")?.toIntOrNull() ?: 2048,
        ctxRounds = sp.getString(KEY_CTX, "12")?.toIntOrNull() ?: 12,
        streamEnabled = sp.getBoolean(KEY_STREAM, true),
        presetId = sp.getString(KEY_PRESET, "default") ?: "default",
        customPrompt = sp.getString(KEY_CUSTOM_PROMPT, "") ?: "",
    )

    fun saveChatParams(p: ChatParams) {
        sp.edit()
            .putString(KEY_TEMP, p.temperature.toString())
            .putString(KEY_MAXTOK, p.maxTokens.toString())
            .putString(KEY_CTX, p.ctxRounds.toString())
            .putBoolean(KEY_STREAM, p.streamEnabled)
            .putString(KEY_PRESET, p.presetId)
            .putString(KEY_CUSTOM_PROMPT, p.customPrompt)
            .apply()
    }

    /** 主题模式名（SYSTEM/LIGHT/DARK），由调用方解析为 ThemeMode。 */
    var themeMode: String
        get() = sp.getString(KEY_THEME, "SYSTEM") ?: "SYSTEM"
        set(value) = sp.edit().putString(KEY_THEME, value).apply()

    /** 字体档位：SMALL/DEFAULT/LARGE/EXTRA。 */
    var fontScale: String
        get() = sp.getString(KEY_FONT, "DEFAULT") ?: "DEFAULT"
        set(value) = sp.edit().putString(KEY_FONT, value).apply()

    /** 字体族：SANS/SERIF/MONO。 */
    var fontFamily: String
        get() = sp.getString(KEY_FONT_FAMILY, "SANS") ?: "SANS"
        set(value) = sp.edit().putString(KEY_FONT_FAMILY, value).apply()

    /** 应用锁是否开启。 */
    var lockEnabled: Boolean
        get() = sp.getBoolean(KEY_LOCK_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_LOCK_ENABLED, value).apply()

    /** 应用锁密码哈希（salt:hash），不存明文。 */
    var lockPinHash: String
        get() = sp.getString(KEY_LOCK_PIN_HASH, "") ?: ""
        private set(value) = sp.edit().putString(KEY_LOCK_PIN_HASH, value).apply()

    /** 校验密码：仅走加盐哈希比对，不再回退旧明文。 */
    fun verifyLockPin(plain: String): Boolean {
        val hash = lockPinHash
        if (hash.isBlank()) return false
        return PinHasher.verify(plain, hash)
    }

    /**
     * 应用锁口令的可还原封装（供单条笔记 AES 加密派生密钥使用）。
     * 仅在本地存储，密文用设备绑定随机盐经 PBKDF2 派生的二次密钥封装；不回显明文。
     */
    var lockPinSealed: String
        get() = sp.getString(KEY_LOCK_PIN_SEALED, "") ?: ""
        private set(value) = sp.edit().putString(KEY_LOCK_PIN_SEALED, value).apply()

    /** 绑定口令是否可用于派生笔记加密密钥（已设置口令且有可还原封装）。 */
    fun hasUsableLockSecret(): Boolean = lockPinSealed.isNotBlank()

    /** 取回可用于加密派生的口令；未设置封装时返回 null。 */
    fun lockPinPlain(): String? {
        val sealed = lockPinSealed
        if (sealed.isBlank()) return null
        return runCatching { PinSealer.unseal(context, sealed) }.getOrNull()
    }

    /** 清除历史遗留的旧版明文口令（升级后一次性调用，避免明文落盘可被回退校验）。 */
    fun purgeLegacyPin() {
        if (sp.contains(KEY_LOCK_PIN_LEGACY)) {
            sp.edit().remove(KEY_LOCK_PIN_LEGACY).apply()
        }
    }

    /** 保存口令：写加盐哈希（解锁校验）与可还原封装（笔记加密派生）；同步清除历史遗留明文。 */
    fun setLockPin(plain: String) {
        val edit = sp.edit()
        if (plain.isBlank()) {
            edit.remove(KEY_LOCK_PIN_HASH).remove(KEY_LOCK_PIN_LEGACY).remove(KEY_LOCK_PIN_SEALED)
        } else {
            edit.putString(KEY_LOCK_PIN_HASH, PinHasher.hash(plain))
                .putString(KEY_LOCK_PIN_SEALED, PinSealer.seal(context, plain))
                .remove(KEY_LOCK_PIN_LEGACY)
        }
        edit.apply()
    }

    /** 是否已有可用锁密码（加盐哈希）。 */
    fun hasLockPin(): Boolean = lockPinHash.isNotBlank()

    /** 笔记排序模式 key，见 [com.yunke.ainote.data.SortMode]。 */
    var sortMode: String
        get() = sp.getString(KEY_SORT, com.yunke.ainote.data.SortMode.DEFAULT.key)
            ?: com.yunke.ainote.data.SortMode.DEFAULT.key
        set(value) = sp.edit().putString(KEY_SORT, value).apply()

    /** 自动同步（本地占位开关，预留云端同步）。 */
    var autoSync: Boolean
        get() = sp.getBoolean(KEY_AUTO_SYNC, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_SYNC, value).apply()

    /** 自定义更新清单端点（留空则用内置默认 + 镜像列表）。 */
    var customManifestUrl: String
        get() = sp.getString(KEY_CUSTOM_MANIFEST, "") ?: ""
        set(value) = sp.edit().putString(KEY_CUSTOM_MANIFEST, value.trim()).apply()

    /** 自定义模型下载端点（留空则用内置默认 + 镜像列表）。 */
    var customModelUrl: String
        get() = sp.getString(KEY_CUSTOM_MODEL, "") ?: ""
        set(value) = sp.edit().putString(KEY_CUSTOM_MODEL, value.trim()).apply()

    /** 更新清单端点兜底顺序：自定义优先，其次默认主站与备用镜像；去重。 */
    fun manifestUrls(): List<String> =
        buildList {
            customManifestUrl.takeIf { it.isNotBlank() }?.let { add(it) }
            add(Endpoints.DEFAULT_MANIFEST_URL)
            addAll(Endpoints.MANIFEST_MIRRORS)
        }.distinct()

    /** 模型下载端点兜底顺序：自定义优先，其次默认主站与备用镜像；去重。 */
    fun modelUrls(): List<String> =
        buildList {
            customModelUrl.takeIf { it.isNotBlank() }?.let { add(it) }
            add(Endpoints.DEFAULT_MODEL_URL)
            addAll(Endpoints.MODEL_MIRRORS)
        }.distinct()

    /** 使用数据网络同步（本地占位开关）。 */
    var syncOnCellular: Boolean
        get() = sp.getBoolean(KEY_SYNC_CELL, false)
        set(value) = sp.edit().putBoolean(KEY_SYNC_CELL, value).apply()

    /** 收尾公告是否已读过（关闭后同设备不再弹出）。 */
    var finishNoticeSeen: Boolean
        get() = sp.getBoolean(KEY_FINISH_NOTICE_SEEN, false)
        set(value) = sp.edit().putBoolean(KEY_FINISH_NOTICE_SEEN, value).apply()

    /** 更新公告是否已在首次安装启动时展示（确认知悉后同设备不再弹出）。 */
    var releaseNoticeShown: Boolean
        get() = sp.getBoolean(KEY_RELEASE_NOTICE_SEEN, false)
        set(value) = sp.edit().putBoolean(KEY_RELEASE_NOTICE_SEEN, value).apply()

    /** 治理衰减速率系数（0.1~3.0）：越大条目衰减越快；默认 1.0。 */
    var decayRate: Float
        get() = sp.getString(KEY_DECAY_RATE, "1.0")?.toFloatOrNull()?.coerceIn(0.1f, 3.0f) ?: 1.0f
        set(value) = sp.edit().putString(KEY_DECAY_RATE, value.coerceIn(0.1f, 3.0f).toString()).apply()

    /** 低于该衰减分自动归档（0~1）；默认 0.25。 */
    var archiveThreshold: Float
        get() = sp.getString(KEY_ARCHIVE_THRESHOLD, "0.25")?.toFloatOrNull()?.coerceIn(0.05f, 0.9f) ?: 0.25f
        set(value) = sp.edit().putString(KEY_ARCHIVE_THRESHOLD, value.coerceIn(0.05f, 0.9f).toString()).apply()

    /** 是否把不可信（untrusted）条目排除出问答上下文。 */
    var excludeUntrustedFromContext: Boolean
        get() = sp.getBoolean(KEY_EXCLUDE_UNTRUSTED, true)
        set(value) = sp.edit().putBoolean(KEY_EXCLUDE_UNTRUSTED, value).apply()

    private companion object {
        const val KEY_CHANNEL = "channel"
        const val KEY_BASE = "remote_base"
        const val KEY_KEY = "remote_key"
        const val KEY_MODEL = "remote_model"
        const val KEY_TEMP = "param_temp"
        const val KEY_MAXTOK = "param_maxtok"
        const val KEY_CTX = "param_ctx"
        const val KEY_STREAM = "param_stream"
        const val KEY_PRESET = "param_preset"
        const val KEY_CUSTOM_PROMPT = "param_custom_prompt"
        const val KEY_THEME = "theme_mode"
        const val KEY_FONT = "font_scale"
        const val KEY_FONT_FAMILY = "font_family"
        const val KEY_LOCK_ENABLED = "lock_enabled"
        const val KEY_LOCK_PIN_HASH = "lock_pin_hash"
        const val KEY_LOCK_PIN_LEGACY = "lock_pin"
        const val KEY_LOCK_PIN_SEALED = "lock_pin_sealed"
        const val KEY_SORT = "sort_mode"
        const val KEY_AUTO_SYNC = "auto_sync"
        const val KEY_SYNC_CELL = "sync_cellular"
        const val KEY_CUSTOM_MANIFEST = "custom_manifest_url"
        const val KEY_CUSTOM_MODEL = "custom_model_url"
        const val KEY_FINISH_NOTICE_SEEN = "finish_notice_seen"
        const val KEY_RELEASE_NOTICE_SEEN = "release_notice_shown"
        const val KEY_DECAY_RATE = "governance_decay_rate"
        const val KEY_ARCHIVE_THRESHOLD = "governance_archive_threshold"
        const val KEY_EXCLUDE_UNTRUSTED = "governance_exclude_untrusted"
    }
}
