# 云笺 · yunke-ainote

离线优先的 AI 笔记本 Android 工程：本地记录为核心，端侧 / 云端双通道对话，对话可抽取为笔记，问答依据本地笔记回答。

- **在线展示页**：<https://180lisilence.github.io/yunke-ainote/>
- **包名**：`com.yunke.ainote`
- **版本**：versionCode 25 / versionName 1.7.4
- **平台**：Android，ABI arm64-v8a / x86_64，minSdk 24 / compileSdk 34 / targetSdk 34
- **自建市场编号**：2

## 功能亮点

### 记录与组织

- **块堆叠笔记**：一篇笔记向下纵向堆叠多个独立块，支持「正文段」「清单」「计算」等块；块可追加、删除、上下排序，清单块内子项可勾选、填备注、增删。旧版单形态字段（`rawText` / `itemsJson` / `type`）由块派生回写，待办统计、导图、摘要、复习卡、检索等既有链路继续兼容；历史多种形态数据自动归一读取。
- **计算便签（CALC）**：本地纯四则求值，支持 `+ - * /`、括号、小数、前导负号，容错全角运算符；结果即时回显，非法 / 除零 / 括号不匹配时给出占位提示，不联网。
- **列表与整理**：笔记 / 待办 / 文档三页；文件夹分类与归属；置顶与排序；标题 / 正文 / 标签搜索；修订历史；回收站（软删除）。
- **结构化字段**：标题、摘要、标签、人物、地点、情绪、待办等预留字段，供 AI 抽取填充。

### AI 对话

- **双通道**：端侧内置 GGUF 模型整段推理；云端走 OpenAI 兼容 `/chat/completions`，支持 SSE 流式与思维链（`reasoning_content`）；通道选择持久化到本机。
- **对话抽取入库**：模型按 JSON 契约抽取标题 / 正文 / 标签 / 人物 / 地点 / 情绪 / 待办，气泡末尾标注「📝 已存入笔记」。
- **读库问答**：先检索本地笔记标题与正文作为证据，只依据记录回答、不编造，气泡末尾标注「📎 依据」。
- **会话落库回看**：多轮历史携带到模型请求，消息持久化可回看。
- **模型参数**：温度、最大 token、上下文轮数、预设、自定义提示词；用量统计。

### 效率与安全

- **提醒**：笔记可设提醒时间，到点由闹钟调度器通知。
- **悬浮速记窗**：前台服务悬浮窗，快速记一条。
- **桌面 Widget**：桌面小组件入口与刷新。
- **思维导图**：底部导航中间入口，由所选笔记按标签 / 人物 / 地点 / 情绪 / 待办 / 要点 / 子项规则骨架生成水平思维导图，支持双指缩放、拖动平移，点击节点回链原笔记。
- **复习卡片**：从笔记待办、子项与要点规则生成独立卡片，本地 SM-2 简化间隔重复调度；到期队列正面→翻面→忘记 / 模糊 / 认识三档评分，自动重排复习时间；卡片回链原笔记，支持批量成卡，全程离线。
- **应用锁**：整机进入需验证密码；支持单条笔记加锁，列表显示锁标、点开验证。锁密码经 PBKDF2 加盐哈希存储，不明文落盘。
- **隐私说明**：内置隐私说明页。

### 数据与系统

- **备份导入导出**：全量数据（笔记 / 文件夹 / 修订 / 对话）序列化为 JSON 落盘；导入按文件夹→笔记→修订→对话回填，同 id 冲突时保留 `updatedAt` 较新的一条。
- **文档附件**：SAF 选件入应用私有目录 `files/attachments/`，附件元数据入库；文档页列表 / 打开 / 删除。附件只存本地私有目录，不上云。
- **应用内更新**：拉取更新清单比对 versionCode，下载 APK 后校验 SHA-256 与签名一致性，再拉起系统安装器；清单与模型下载端点支持多镜像依次兜底，可在设置内覆盖自定义端点（留空回退内置默认）。
- **首次启动公告**：首次安装启动后按概要模板弹窗，联网拉取清单中本应用最新版本说明作为更新公告内容；知悉后同设备不再弹出，联网不可达时走兜底文案。
- **运行日志**：内置运行日志页，异常文案脱敏后落本地日志。
- **外观**：主题模式（浅色 / 深色 / 跟随系统）与字体大小适配。
- **同步开关（预留）**：自动同步、无 WLAN 时使用数据网络两项开关已持久化到本机设置，云端传输链路尚未接入；本工程为纯离线软件，不做云端同步与多端合并。

## 技术栈

- Kotlin 1.9.22 + Jetpack Compose（BOM 2024.03.00，compiler 1.5.8）+ Material3
- Room 2.6.1（notes / revisions / chat_messages / folders / attachments / review_cards 六张表，schema version 8）
- AGP 8.5.2，Gradle 8.14.3
- NDK 26.1.10909125，CMake 3.22.1，C++17；native 桥 `ainote-llm`（llama.cpp C API）
- 云端：纯 `HttpURLConnection` + `org.json`，OpenAI 兼容 `/chat/completions`，支持 SSE 流式与 `reasoning_content` 思维链

## 模块结构

```
app/src/main/
├── java/com/yunke/ainote/
│   ├── ai/          NoteExtractor（对话抽取为笔记，JSON 契约）
│   ├── data/       Room 实体 / DAO / Repository / 数据类型（含附件 Attachment*、块类型、计算求值器）
│   ├── llm/        LlmEngine（JNI 桥）、ModelManager（模型状态 / 内置拷贝 / 加载）
│   ├── remote/     RemoteChatClient（云端非流式 + SSE 流式）
│   ├── settings/   ChatParams / Presets / SettingsStore / Endpoints / UsageStore / PinHasher / 通道枚举
│   ├── ui/         Compose 屏幕、ViewModel、消息模型、主题、导航
│   ├── floatpad/   悬浮速记窗前台服务
│   ├── reminder/   提醒调度器与闹钟接收器
│   ├── widget/     桌面 Widget 提供方与存储
│   ├── update/     更新清单比对、下载与校验
│   └── log/        本地运行日志
├── cpp/            llm_jni.cpp（JNI 加载 / 采样 / 释放）、CMakeLists.txt
├── res/            图标与资源
└── assets/models/  内置 GGUF 模型（不入库，见下）
```

## 未入库的外部依赖（clone 后需补齐）

本仓库按 `.gitignore` 排除了体积过大或第三方的内容，补齐后才可编译 native：

1. **llama.cpp 源码**：放到 `third_party/llama.cpp/`（与 `:app` 平级），版本 v1.0.0。
   CMake 通过 `add_subdirectory` 引入，关闭 tests/tools/examples/server/common、OpenSSL、GGML_NATIVE、OpenMP、ccache，静态编入。
2. **内置模型权重**：放到 `app/src/main/assets/models/Qwen3-0.6B-Q4_0.gguf`（Qwen3-0.6B-Q4_0，Apache-2.0，约 364MB）。
   首启由 `ModelManager.ensureBuiltin()` 从 assets 拷贝到私有目录 `models/` 后加载。

## 构建环境

- JDK 21；Android SDK 34；NDK 26.1.10909125；CMake 3.22.1；build-tools 36.0.0
- 编译：`./gradlew assembleDebug`（Windows：`gradlew.bat assembleDebug`）；release 出包：`./gradlew assembleRelease`
- 注意：工程路径不要含中文 / 空格 / 括号，否则 CMake/Ninja 配置 native 会失败。

## 对话流程

1. **记录**：对话里交代事项，模型按 JSON 契约抽取标题 / 正文 / 标签 / 人物 / 地点 / 情绪 / 待办，存入笔记列表，气泡末尾标注「📝 已存入笔记」。
2. **提问**：先检索本地笔记标题与正文作为证据，只依据记录回答、不编造；气泡末尾标注「📎 依据」。
3. **双通道**：本地走内置 GGUF 整段返回；云端走 OpenAI 兼容接口，支持流式与思维链；通道选择持久化到本机。

## 文档索引

- `docs/开发记录.md`：从 M1 工程地基到 vc25/1.7.4 的分阶段进度、问题修复与发版闭环台账。
- `docs/方向展望.md`：离线闭环约束下的主攻方向、备选清单、前沿差异化范式与分期路线。
- `docs/ai开发对话总结.md`：本轮 AI 辅助开发过程中的口径决策、已完成事项、遗留缺口与实测状态汇总。

## 状态说明

debug / release 构建；本地 0.6B 模型的中文问答质量、推理速度与内存占用需真机 / 模拟器实测；云端请求需有效 API Key 与网络。
