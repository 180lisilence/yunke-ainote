# 云笺 · AI 开发对话总结记录

> 用途：凝结本轮 AI 辅助开发过程中的产品口径、已完成事项、代码改动、遗留缺口与实测状态，供后续接手方快速对齐，不重复排查历史。
> 基线：versionCode 25 / versionName 1.7.4；git 主线 `5eba6b2`，tag `v1.7.4`；GitHub `180lisilence/yunke-ainote`，Gitee `lcllllllliiiiiii/yunke-ainote`，归档仓 `180lisilence/yunshen-apks`。

## 一、工程身份与定位

- 应用名：云笺；包名 `com.yunke.ainote`；自建市场编号 **2**。
- 定位：离线优先的 AI 笔记本 Android 工程。本地记录为核心，端侧 / 云端双通道对话，对话可抽取为笔记，问答依据本地笔记回答。
- 平台：Android，arm64-v8a / x86_64，minSdk 24，compileSdk / targetSdk 34。

## 二、本轮确认的产品口径（硬约束）

1. **纯离线软件**：不做云端同步、不做多端合并；`autoSync` / `syncOnCellular` 两项仅为本地占位开关，云端传输链路不接入。
2. **附件只存本地私有目录**：`files/attachments/`，不上云、不走云端对象存储；附件元数据本机入库。
3. **不做本地推理流式化与性能优化**：本地通道维持整段返回，等待期弱化「正在思考…」占位。
4. **五种未完成形态必须分批**：一次只做一个，不要一轮全接，避免半成品。
5. **发版闭环无需逐次确认**：代码改动后直接升 versionCode / versionName、编译 release、验签、走主源 + GitHub/Gitee + 归档仓投递；编译 0 错误才发版，失败停下回报。
6. **汇报范围**：仅阿里云 ECS `59.110.105.227`，博客机等其他服务器不管。

## 三、摸底结论：早前缺口复核结果

早前总结里列的附件相关缺口，逐条静态复核后：

| 早前缺口 | 复核结论 |
|---|---|
| 附件无大小上限 | **已完成**：`AttachmentRepository.importUri` 已实现 50MB 大小上限校验与超限提示。 |
| 附件 / 备份添加导出导入失败文案直出、未脱敏 | **已完成**：失败异常均走 `Sanitize.message` 脱敏。 |
| 附件未绑定到具体笔记 | **未做**：`AttachmentEntity.noteId`、DAO `observeForNote`、Repository `attachmentsForNote`、ViewModel `addAttachment(uri, noteId)` 均已预留；当前 UI 是独立本地附件池，选件不挂笔记。是否必须绑定笔记属产品决策，待拍板后再动 UI。 |

形态缺口复核：五种专属交互（BOARD 看板 / HABIT 习惯 / MAP 地点 / WORKFLOW 流程 / CALC 计算）此前都套通用块堆叠；本轮先闭环最独立、最轻的 CALC。

## 四、本轮已完成：CALC 计算便签（vc25 / 1.7.4）

### 4.1 数据层

- `BlockPayload.kt`：`BlockType` 新增 `CALC`；`deriveRawText` 把 CALC 块算式行并入正文摘要；`deriveItemsJson` 合并 LIST / CALC 子项并过滤纯空白；`deriveType` 优先级 CALC > LIST > NOTE。
- 新建 `CalcEvaluator.kt`：纯 Kotlin 递归下降求值器。
  - 支持 `+ - * /`、括号、小数、前导负号。
  - 全角运算符（＋－×÷（））容错转换为半角。
  - 除零 / 括号不匹配 / 非法字符 / 非有限数返回 null。
  - 结果整数去小数位；小数最多 6 位去尾零。

### 4.2 编辑界面

- `NoteEditScreen.kt` 新增 `CalcBlockCard`：每行算式输入框 + 右侧结果（成功绿色 `primary`，非法灰色占位「—」）；增删算式行；复用块排序 / 删除表头；块区加「计算」添加入口。
- 列表摘要 `NoteListScreen.noteSubtitle` 已有 CALC 兜底分支（`算式 结果`），展示侧无需改动。

### 4.3 编译与投递

- 版本 versionCode 25 / versionName 1.7.4。
- robocopy 同步英文编译副本（排除 `build/ .cxx/ .gradle/ .git`、`*.apk *.aab`；保留 `third_party/llama.cpp/src/models/`）。
- `assembleRelease` BUILD SUCCESSFUL（4m3s，0 错误，仅一条既有 ArrowBack deprecated 警告）。
- 验签：证书 SHA-256 与基线一致；APK 15,652,847 B，SHA-256 `37B14F67A3F1DF52CED2308F509C7631C07B6E107CAAD1226818538100BD777A`。
- 归档 `release-assets/2_com.yunke.ainote_25_1.7.4.apk`，旁挂同名 `.json` 元数据。
- 投递阿里云主源，远端 scan 收敛只保留最新一版（prune 掉 vc24 远端包，本地归档全量保留），清单重签；manifest no=2 已是 vc25/1.7.4，size 一致。
- git 提交 `5eba6b2`，annotated tag `v1.7.4`，推送 main 与 tag 到 origin、gitee。
- Release 挂包：GitHub REST API 创建 Release + `uploads.github.com` 字节直传，服务端回传 digest 与本地一致；Gitee 业务仓与归档仓、GitHub 归档仓均补挂成功，size 一致。

### 4.4 本轮踩坑记录

- **Gitee 附件上传**：正确写接口用 `Authorization: token <TOKEN>` 头；Release 附件端点 `/releases/{owner}/{repo}/releases/{rid}/attach_files`；文件字段名 `file`；表单另带 `access_token`、`release_id`。`/attachments` 端点与 `attachment` 字段对本仓 404；空 Release 的 attachments 列表接口 404 需兜底空列表。
- **Windows 二进制上传**：`curl -F` 上传二进制 apk 会触发 LF→CRLF 换行转换改哈希；二进制资产上传必须用 PowerShell `Invoke-RestMethod` 字节直传（或 Python urllib 手工 multipart）。
- **下载回算复核**：那一步用户拒绝执行；GitHub 资产以上传响应 digest 为准。

## 五、源码上传核对结论

- 工作区干净：无未提交、未跟踪文件。
- 本地 HEAD = origin/main = gitee/main = `5eba6b2`，无未推送提交。
- 跟踪 99 文件（app/ 83）；中文仓与英文副本 app/src 文件清单一致；被忽略清单除既定类别（构建产物、本地密钥、third_party、模型、日志、本地发版脚本）外无源码误排。
- 本地 / GitHub / Gitee 均 21 个 tag 对齐；补推时发现 Gitee 缺 18 个历史 tag（v0.3.0~v1.7.2），已补齐。

## 六、遗留缺口（事实陈述）

### 6.1 待开发

- **其余四种形态专属交互**：BOARD 看板分列拖拽、HABIT 月历打卡与连续天数、MAP 地点地址定位、WORKFLOW 节点连线；下一个做哪个待拍板。
- **附件是否绑定笔记**：数据层已预留 noteId 链路；当前为独立本地附件池。需产品决策：绑定到具体笔记，还是保留独立池。
- **云端同步链路**：按纯离线口径不接入；仅保留本地占位开关。

### 6.2 待实测（静态已核对，需设备空闲）

- **CALC 闭环**：录入算式→保存→重开回显→结果回显，只过了编译 0 错误，未在模拟器 / 真机验证。
- **键盘专项**：标题 / 正文 / 对话 / 条目 / 设置各输入框弹键盘上屏；多输入法切换；外部抢前台干扰排查。
- **兼容性 / 性能**：双 ABI 安装运行；本地模型内存与速度；长文本 / 批量笔记滚动搜索；弱网断网下离线记录与云端兜底。
- **更新端点**：自定义清单 / 模型端点持久化并优先走；主站不可达时按「自定义 → 默认主站 → 备用镜像」顺序兜底（镜像列表当前预留为空）。
- **附件链路**：SAF 选件 → 私有目录 → 元数据入库 → FileProvider 打开 → 删除，真机 / 模拟器复测。

### 6.3 已知未深扫模块

- 提醒时区 / 重启恢复、附件孤儿文件清理、悬浮窗与 Widget 生命周期、本地模型内存线程治理、流式 usage 漏记，尚未逐项静态 + 真机核验。

## 七、测试与环境备注

- 真机 NTN-AN200，序列号 `A2LV6R1A11001684`，Android 12，arm64-v8a；本轮被别人占用，按口径不覆盖安装。
- 模拟器 AVD `yunjian_avd`（android-30，x86_64）；本轮多次启动进程即退、adb 不上线（原因未定位）；GPU 不稳时 `-gpu swiftshader_indirect` 软渲染。
- 模拟器上 `com.haprunner` 会抢前台：测前 `pm disable-user --user 0 com.haprunner`，测完必须 `pm enable` 恢复。
- release 包不可 debuggable，`run-as` 被拒。

## 八、源码地图（关键文件）

```
app/src/main/java/com/yunke/ainote/
├── MainActivity.kt            # 导航骨架、弹窗挂载点、解锁门
├── ai/NoteExtractor.kt        # 对话抽取为笔记的 JSON 契约
├── data/
│   ├── AttachmentEntity.kt     # 附件元数据（noteId 预留 null）
│   ├── BlockPayload.kt         # 块堆叠派生、BlockType（含 CALC）
│   └── CalcEvaluator.kt         # 四则表达式求值器
├── llm/                        # LlmEngine(JNI 桥)、ModelManager(模型状态/内置拷贝/加载)
├── remote/RemoteChatClient.kt  # 云端非流式 + SSE 流式、思维链
├── settings/
│   ├── SettingsStore.kt        # 全部本地持久化（通道/参数/主题/锁/端点/公告标记）
│   ├── Endpoints.kt             # 内置默认端点与镜像兜底列表
│   └── ChatParams.kt / Presets.kt
├── ui/
│   ├── NoteEditScreen.kt        # 编辑器各形态卡片（含 CalcBlockCard）
│   ├── NoteListScreen.kt        # 列表卡片与摘要
│   ├── ReleaseNoticeDialog.kt   # 首次启动更新公告弹窗
│   └── SettingsScreen.kt
├── update/
│   ├── UpdateChecker.kt         # 清单验签、条目解析、下载/签名校验、公告拉取
│   ├── UpdateViewModel.kt       # 更新与公告状态流
│   └── ManifestVerifier.kt      # 清单公钥验签
├── floatpad/  reminder/  widget/  log/
├── cpp/                        # llm_jni.cpp、CMakeLists.txt
└── assets/models/              # 内置 GGUF（不入库）
```

## 九、未入库依赖（clone 后补齐才能编 native）

1. `third_party/llama.cpp/`（v1.0.0；CMake add_subdirectory，关 tests/tools/examples/server/common、OpenSSL、GGML_NATIVE、OpenMP、ccache，静态编入）。
2. `app/src/main/assets/models/Qwen3-0.6B-Q4_0.gguf`（约 364MB；首启由 ModelManager 拷到私有目录加载）。

## 十、已验证死路（勿重复排查）

- `lizyi.asia:8443` 镜像只读、清单长期滞后，不承载写入。
- 阿里云 22 端口偶发网络层 DROP 超时；`8081/updater/admin/api/upload` fail-closed 需 `.upload_key` 口令，本机无留存。
- 浪浪云 `206.187.214.190` SSH 三把密钥 Permission denied，updater 站点已不在。
- `59.110.105.227:8080` 是无关「云叙」站点，非 updater。

## 十一、需要先确认 / 可能反问的点

- 附件是否必须绑定笔记，还是保留独立附件池。
- 四种未完成形态下一批先做哪一个。
- 优先补设备实测项，还是先推进形态交互 / 附件关联等代码缺口。
