package com.yunke.ainote.data

/**
 * 应用集中常量配置：包名、私有目录名、本地库与配置文件名、
 * 内置会话标识、来源 / 修订原因等跨模块复用的字面量统一收口在此，
 * 避免在各业务类里重复硬编码同一字符串。
 */
object AppConfig {

    /** 应用包名（与 AndroidManifest / applicationId 一致）。 */
    const val PACKAGE_NAME = "com.yunke.ainote"

    /** 自建统一更新市场编号。 */
    const val APP_NO = 2

    /** Room 数据库文件名。 */
    const val DB_NAME = "ainote.db"

    /** 本机 SharedPreferences 主配置文件名。 */
    const val PREFS_MAIN = "ainote_settings"

    /** 本机 SharedPreferences 用量统计文件名。 */
    const val PREFS_USAGE = "ainote_usage"

    /** 私有目录：本地模型（GGUF）子目录名。 */
    const val DIR_MODELS = "models"

    /** 私有目录：附件二进制子目录名。 */
    const val DIR_ATTACHMENTS = "attachments"

    /** 本地通道默认会话 id（MVP 单会话）。 */
    const val DEFAULT_SESSION_ID = "default"

    /** 消息 / 笔记来源：手动文本录入。 */
    const val SOURCE_TEXT = "text"

    /** 消息 / 笔记来源：AI 对话抽取入库。 */
    const val SOURCE_AI = "ai"

    /** 消息 / 笔记来源：悬浮速记窗。 */
    const val SOURCE_FLOAT = "float"

    /** 修订快照原因：常规编辑。 */
    const val REASON_EDIT = "edit"

    /** 备份数据包 schema 版本。 */
    const val BACKUP_SCHEMA = 2
}
