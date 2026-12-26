package com.yunke.ainote.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yunke.ainote.ai.ExtractedNote
import com.yunke.ainote.ai.NoteExtractor
import com.yunke.ainote.data.AppConfig
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.ChatMessageEntity
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.NoteRepository
import com.yunke.ainote.llm.BuiltinStatus
import com.yunke.ainote.llm.ModelManager
import com.yunke.ainote.llm.ModelState
import com.yunke.ainote.log.AppLog
import com.yunke.ainote.remote.RemoteChatClient
import com.yunke.ainote.settings.ChatParams
import com.yunke.ainote.settings.ChannelType
import com.yunke.ainote.settings.Presets
import com.yunke.ainote.settings.RemoteConfig
import com.yunke.ainote.settings.SettingsStore
import com.yunke.ainote.settings.UsageRecord
import com.yunke.ainote.settings.UsageSnapshot
import com.yunke.ainote.settings.UsageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ChatViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = SettingsStore(app)
    private val manager = ModelManager(app)
    private val remoteClient = RemoteChatClient()
    private val repository = NoteRepository(AppDatabase.getInstance(app).noteDao())
    private val chatDao = AppDatabase.getInstance(app).chatMessageDao()
    private val usageStore = UsageStore(app)

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    // 本地模型状态
    val modelState: StateFlow<ModelState> = manager.state
    val currentModel: StateFlow<String?> = manager.currentModel
    val builtinStatus: StateFlow<BuiltinStatus> = manager.builtinStatus
    val builtinProgress: StateFlow<Float> = manager.builtinProgress
    val lastError: StateFlow<String?> = manager.lastError
    private val _models = MutableStateFlow<List<String>>(emptyList())
    val models: StateFlow<List<String>> = _models.asStateFlow()

    // 通道与云端配置
    private val _channel = MutableStateFlow(settings.channel)
    val channel: StateFlow<ChannelType> = _channel.asStateFlow()

    private val _remoteConfig = MutableStateFlow(settings.remoteConfig())
    val remoteConfig: StateFlow<RemoteConfig> = _remoteConfig.asStateFlow()

    // 生成参数 / 人格预设 / 用量
    private val _params = MutableStateFlow(settings.chatParams())
    val params: StateFlow<ChatParams> = _params.asStateFlow()

    private val _usage = MutableStateFlow(usageStore.snapshot())
    val usage: StateFlow<UsageSnapshot> = _usage.asStateFlow()

    /** 是否有一轮回复进行中，用于禁止重复发送。 */
    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    /** 发送互斥锁：保证占用锁与入队原子化，杜绝双击并发进入同一原生引擎。 */
    private val sendMutex = Mutex()

    /** 各条助手回复的存笔记反馈：key=消息 id，value=提示文案（成功/失败/重复）。 */
    private val _saveNoteFeedback = MutableStateFlow<Map<String, String>>(emptyMap())
    val saveNoteFeedback: StateFlow<Map<String, String>> = _saveNoteFeedback.asStateFlow()

    init {
        refreshModels()
        loadHistory()
        viewModelScope.launch(Dispatchers.IO) {
            manager.ensureBuiltin()
            refreshModels()
            if (_channel.value == ChannelType.LOCAL) {
                manager.autoLoadBuiltin()
            }
        }
    }

    fun refreshModels() {
        _models.value = manager.listModels().map { it.name }
    }

    fun setChannel(channel: ChannelType) {
        _channel.value = channel
        settings.channel = channel
        if (channel == ChannelType.LOCAL) {
            viewModelScope.launch(Dispatchers.IO) { manager.autoLoadBuiltin() }
        }
    }

    fun saveRemoteConfig(cfg: RemoteConfig) {
        settings.saveRemoteConfig(cfg)
        _remoteConfig.value = cfg
    }

    fun saveChatParams(p: ChatParams) {
        settings.saveChatParams(p)
        _params.value = p
    }

    fun refreshUsage() {
        _usage.value = usageStore.snapshot()
    }

    fun clearUsage() {
        usageStore.clear()
        refreshUsage()
    }

    fun loadModel(name: String) {
        val file = File(manager.modelDir, name)
        viewModelScope.launch(Dispatchers.IO) {
            manager.load(file.absolutePath)
            refreshModels()
        }
    }

    fun releaseModel() {
        manager.release()
    }

    /** 模型下载/加载失败后重试：重新下载内置模型并在本地通道下自动加载。 */
    fun retryBuiltin() {
        viewModelScope.launch(Dispatchers.IO) {
            manager.ensureBuiltin()
            refreshModels()
            if (_channel.value == ChannelType.LOCAL) manager.autoLoadBuiltin()
        }
    }

    /** 把一条助手回复直接存为笔记；成功/失败/重复都在反馈 Map 里给可见提示。 */
    fun saveReplyToNote(messageId: String, content: String) {
        val body = content.trim()
        if (body.isBlank()) {
            _saveNoteFeedback.value = _saveNoteFeedback.value + (messageId to "暂无内容可保存")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val id = repository.saveChatReply(body)
            val msg = when {
                id != null -> "已存入笔记"
                else -> "保存失败，请重试"
            }
            _saveNoteFeedback.value = _saveNoteFeedback.value + (messageId to msg)
        }
    }

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isSending.value) return
        viewModelScope.launch(Dispatchers.IO) {
            // 互斥锁占用：拿不到立即返回，避免双击并发进入同一原生引擎导致上下文竞争崩溃
            if (!sendMutex.tryLock()) return@launch
            _isSending.value = true
            try {
                val history = recentHistory(skipLastUser = false)
                val userMsg = ChatMessage(role = "user", content = trimmed)
                val replyMsg = ChatMessage(role = "assistant", content = "")
                val replyId = replyMsg.id
                _messages.update { it + userMsg + replyMsg }
                runSend(userMsg, history, replyId)
            } finally {
                _isSending.value = false
                sendMutex.unlock()
            }
        }
    }

    private suspend fun runSend(
        userMsg: ChatMessage,
        history: List<ChatMessage>,
        replyId: String,
    ) {
        persist(userMsg)

            // 1) 抽取待记事项入库（失败不阻塞）；纯问候/闲聊跳过抽取，省一次慢推理
            val saved = if (isChitchat(userMsg.content)) null
                else runCatching { extractAndSave(userMsg.content) }.getOrNull()

            // 2) 检索本地笔记作为问答证据；排除本轮刚存的本条，不把自己当依据
            val evidence = runCatching {
                repository.searchNotesWithContext(userMsg.content).filterNot { it.id == saved?.id }
            }.getOrDefault(emptyList())
            val refs = evidence.joinToString(",") { it.id }
            val qaPrompt = buildQaPrompt(userMsg.content, evidence, history)

            val p = _params.value
            val systemPrompt = Presets.compose(p)
            // 云端原生 messages 历史（role/content）；剥离落库提示等内部后缀
            val remoteHistory = history.mapNotNull { m ->
                val c = cleanForContext(m.content).take(300)
                if (c.isBlank()) null else m.role to c
            }

            var reply: String
            var reasoning: String? = null
            var usage: UsageRecord? = null

            try {
                when (_channel.value) {
                    ChannelType.LOCAL -> {
                        if (manager.state.value != ModelState.LOADED) {
                            val reason = manager.lastError.value
                            throw IllegalStateException(
                                if (reason != null) "本地模型未加载：$reason" else "本地模型未加载"
                            )
                        }
                        val raw = manager.chat(qaPrompt)
                        val (think, body) = splitThink(raw)
                        reasoning = think
                        reply = body.ifBlank { think ?: raw }
                    }

                    ChannelType.REMOTE -> {
                        val cfg = settings.remoteConfig()
                        if (!cfg.isReady) throw IllegalStateException("云端未配置")
                        if (p.streamEnabled) {
                            var lastReasoning: String? = null
                            val streamResult = runCatching {
                                remoteClient.chatStream(
                                    cfg, systemPrompt, qaPrompt,
                                    p.temperature, p.maxTokens, remoteHistory,
                                ) { c, r ->
                                    lastReasoning = r.ifBlank { null }
                                    updateMessage(replyId) { it.copy(content = c, reasoning = lastReasoning) }
                                }
                            }
                            usage = streamResult.getOrNull()
                            // 流式中断/超时/HTTP 错误必须透出，不能静默留下空白或半截回复
                            streamResult.exceptionOrNull()?.let { throw it }
                            reply = _messages.value.firstOrNull { it.id == replyId }?.content ?: ""
                            reasoning = lastReasoning
                        } else {
                            reply = remoteClient.chat(
                                cfg, systemPrompt, qaPrompt, remoteHistory,
                                p.temperature, p.maxTokens,
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                AppLog.e("Chat", "推理失败", t)
                val partial = _messages.value.firstOrNull { it.id == replyId }?.content?.trim().orEmpty()
                val reason = friendlyError(t)
                reply = if (partial.isNotBlank()) "$partial\n⚠️ 回复中断：$reason"
                else "[推理失败] $reason"
            }

            val finalReply = buildFinalReply(reply, saved?.note?.title)
            updateMessage(replyId) { it.copy(content = finalReply, reasoning = reasoning, refs = refs.ifBlank { null }) }

            val persisted = _messages.value.firstOrNull { it.id == replyId }
                ?: ChatMessage(role = "assistant", content = reply, reasoning = reasoning, refs = refs.ifBlank { null })
            persist(persisted)

            usage?.let {
                usageStore.record(it.model, it.promptTokens, it.completionTokens)
                refreshUsage()
            }
    }

    private fun updateMessage(id: String, transform: (ChatMessage) -> ChatMessage) {
        _messages.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    /** 抽取/改写专用的单轮整段补全（对外暴露，供编辑器工具条复用）。 */
    fun completeOnce(prompt: String): String = when (_channel.value) {
        ChannelType.LOCAL -> {
            if (manager.state.value != ModelState.LOADED) throw IllegalStateException("本地模型未加载")
            manager.chat(prompt)
        }

        ChannelType.REMOTE -> {
            val cfg = settings.remoteConfig()
            if (!cfg.isReady) throw IllegalStateException("云端未配置")
            val p = _params.value
            // 抽取走专用 JSON 契约提示，不叠加人格 system，避免干扰结构化输出
            remoteClient.chat(cfg, "", prompt, emptyList(), p.temperature, p.maxTokens)
        }
    }

    private suspend fun extractAndSave(userText: String): Saved? {
        val note = NoteExtractor.extract(userText) { completeOnce(it) } ?: return null
        val id = repository.saveExtracted(
            title = note.title,
            content = note.content,
            tags = note.tags,
            people = note.people,
            places = note.places,
            mood = note.mood,
            todo = note.todo,
            eventDate = note.eventDate,
        )
        return Saved(note, id)
    }

    private data class Saved(val note: ExtractedNote, val id: String)

    private fun buildQaPrompt(
        question: String,
        notes: List<NoteEntity>,
        history: List<ChatMessage>,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("先判断用户这句话的意图：")
        sb.appendLine("- 问候、闲聊、问你能做什么：正常自然回应，不要翻笔记，也不要说“本地没有记录”。")
        sb.appendLine("- 询问过去记下的事：再参考下面【相关笔记】，只依据笔记内容回答，不编造；笔记里确实没有时，简短说“这条我这边没有记下来”，不要生硬套话。")
        sb.appendLine("- 用户在交代一件要记的事：自然确认已记下即可，不用复述整条指令。")
        sb.appendLine("当前时间：${nowText()}（用于理解“今天/昨天/明天”等说法）。")

        if (history.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("【前文对话】")
            history.forEach { m ->
                val body = cleanForContext(m.content).take(160)
                sb.appendLine(if (m.role == "user") "用户：$body" else "助手：$body")
            }
        }

        if (notes.isEmpty()) {
            sb.appendLine()
            sb.appendLine("【相关笔记】（本地暂无其他笔记记录）")
        } else {
            sb.appendLine()
            sb.appendLine("【相关笔记】")
            notes.take(5).forEach {
                sb.appendLine("- ${formatDate(it.updatedAt)} ${noteTitleOf(it)}：${it.rawText.take(120)}")
            }
        }

        sb.appendLine()
        sb.appendLine("【用户问题】$question")
        return sb.toString()
    }

    /** 纯问候/打招呼/能力询问：不含待记事项，跳过抽取入库，避免一次慢推理。 */
    private fun isChitchat(text: String): Boolean {
        val t = text.trim()
        if (t.length > 24) return false
        val greetings = listOf(
            "你好", "您好", "hi", "hello", "嗨", "在吗", "在不在", "早上好", "下午好",
            "晚上好", "谢谢", "感谢", "拜拜", "再见", "辛苦了", "加油", "你是谁",
            "你能做什么", "你会什么", "帮助", "怎么用",
        )
        val lower = t.lowercase()
        return greetings.any { g ->
            lower == g || Regex("^${Regex.escape(g)}[，, ：:]").containsMatchIn(lower)
        }
    }

    private fun buildFinalReply(reply: String, savedTitle: String?): String {
        var out = reply
        if (savedTitle != null) out += "\n📝 已存入笔记：$savedTitle"
        return out
    }

    /** 剥离回喂上下文时不需要的内部落库/依据提示行，避免污染下一轮对话。 */
    private fun cleanForContext(content: String): String {
        val keep = content.lineSequence().filterNot { line ->
            val l = line.trim()
            l.startsWith("📝 已存入笔记") || l.startsWith("📎 依据")
        }.toList()
        return keep.joinToString("\n").trim()
    }

    /** 远端/网络异常分类为可展示的短文案，避免把底层堆栈信息抛给用户。 */
    private fun friendlyError(t: Throwable): String {
        val raw = t.message?.trim().orEmpty()
        val reason = when {
            t is java.net.UnknownHostException -> "无法连接服务器（地址不可达）"
            t is java.net.SocketTimeoutException -> "连接超时，请检查网络后重试"
            t is javax.net.ssl.SSLException -> "证书或 TLS 握手失败"
            raw.isNotBlank() -> raw
            else -> "未知错误"
        }
        return reason.take(120)
    }

    /** 把 Qwen3 风格的 `<think>...</think>` 思维链从正文拆出；返回 (思维链, 正文)。 */
    private fun splitThink(raw: String): Pair<String?, String> {
        val m = Regex("<think>([\\s\\S]*?)</think>").find(raw) ?: return null to raw.trim()
        val think = m.groupValues[1].trim().ifBlank { null }
        val body = raw.substringAfter("</think>").trim()
        return think to body
    }

    private fun recentHistory(skipLastUser: Boolean): List<ChatMessage> {
        val all = _messages.value
        val base = if (skipLastUser && all.lastOrNull()?.role == "user") all.dropLast(1) else all
        return base.takeLast(_params.value.ctxRounds * 2)
    }

    private fun noteTitleOf(note: NoteEntity): String {
        note.title?.let { if (it.isNotBlank()) return it }
        return note.rawText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
            ?.take(20) ?: "无标题"
    }

    private fun formatDate(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ts))

    private fun nowText(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm EEEE", Locale.getDefault()).format(Date())

    private fun loadHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            // 仅在列表为空时回填，避免异步结果覆盖会话进行中已发出的消息
            if (_messages.value.isNotEmpty()) return@launch
            val history = runCatching { chatDao.loadForSession(SESSION_ID) }.getOrDefault(emptyList())
            _messages.value = history.map {
                val (think, body) = if (!it.reasoning.isNullOrBlank()) {
                    it.reasoning to it.content
                } else {
                    splitThink(it.content)
                }
                ChatMessage(
                    role = it.role,
                    content = body.ifBlank { think ?: it.content },
                    reasoning = think,
                    timestamp = it.createdAt,
                    refs = it.refs,
                )
            }
        }
    }

    private suspend fun persist(msg: ChatMessage) {
        runCatching {
            chatDao.insert(
                ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = SESSION_ID,
                    role = msg.role,
                    content = msg.content,
                    reasoning = msg.reasoning,
                    refs = msg.refs,
                    createdAt = msg.timestamp,
                ),
            )
            chatDao.trimHistory(SESSION_ID, MAX_HISTORY_PER_SESSION)
        }
    }

    companion object {
        private const val SESSION_ID = AppConfig.DEFAULT_SESSION_ID
        private const val MAX_HISTORY_PER_SESSION = AppConfig.MAX_HISTORY_PER_SESSION
    }
}
