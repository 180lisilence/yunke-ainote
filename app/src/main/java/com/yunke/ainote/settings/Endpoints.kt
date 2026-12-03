package com.yunke.ainote.settings

/**
 * 下载链路内置端点与镜像兜底配置（预案阶段 D：去单点）。
 *
 * 调用方按 [manifestUrls] / [modelUrls] 返回的顺序依次尝试，任一可达即用；
 * 备用镜像目前暂无第二站点，列表预留，后续在 [MANIFEST_MIRRORS] / [MODEL_MIRRORS]
 * 追加静态站、对象存储或 Release 附件地址即可，无需改调用逻辑。
 */
object Endpoints {
    /** 更新清单默认主站。 */
    const val DEFAULT_MANIFEST_URL =
        "http://59.110.105.227:8081/updater/manifest.json"

    /** 端侧模型默认主站。 */
    const val DEFAULT_MODEL_URL =
        "https://lizyi.asia:8443/updater/models/Qwen3-0.6B-Q4_0.gguf"

    /** 清单备用镜像（预留，暂无第二站点）。 */
    val MANIFEST_MIRRORS: List<String> = emptyList()

    /** 模型备用镜像（预留，暂无第二站点）。 */
    val MODEL_MIRRORS: List<String> = emptyList()
}
