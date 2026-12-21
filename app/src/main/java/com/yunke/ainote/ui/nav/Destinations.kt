package com.yunke.ainote.ui.nav

/** 底部主导航 Tab：笔记 / 待办 / 导图(中间) / 文档 / 我的。 */
enum class MainTab(val label: String) {
    Notes("笔记"),
    Todo("待办"),
    Mind("导图"),
    Docs("文档"),
    Profile("我的"),
}

/** 收纳进「我的」的二级入口页。 */
enum class Secondary(val label: String) {
    Chat("AI 对话"),
    Review("复习卡片"),
    Folders("文件夹"),
    Calendar("日历"),
    Timeline("时间线"),
    Duplicates("重复体检"),
    Relations("演化图谱"),
    Trash("最近删除"),
    Settings("设置"),
    Logs("运行日志"),
}
