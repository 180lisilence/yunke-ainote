package com.yunke.ainote.ui.nav

/** 底部主导航 Tab，对标竞品四栏：笔记 / 待办 / 文档 / 我的。 */
enum class MainTab(val label: String) {
    Notes("笔记"),
    Todo("待办"),
    Docs("文档"),
    Profile("我的"),
}

/** 收纳进「我的」的二级入口页。 */
enum class Secondary(val label: String) {
    Chat("AI 对话"),
    Folders("文件夹"),
    Calendar("日历"),
    Trash("最近删除"),
    Settings("设置"),
    Logs("运行日志"),
}
