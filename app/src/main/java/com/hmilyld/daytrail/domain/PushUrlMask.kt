package com.hmilyld.daytrail.domain

/**
 * URL 脱敏。
 *
 * 推送地址本身就是密钥：Bark 的 device key、ntfy 的 topic、Webhook 的 token
 * 全都写在 URL 里。它**不能**进诊断日志、不能进错误提示、不能进导出的任何文件，
 * 否则「导出一次日志排查问题」就等于把发送权限交出去。
 *
 * 因此对外只暴露 host，路径与查询串一律丢掉。
 */
object PushUrlMask {
    /** `https://api.day.app/abc/标题` → `api.day.app`。解析不出来时返回空串。 */
    fun hostOf(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val afterScheme = trimmed.substringAfter("://", trimmed)
        val authority = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' }
        val host = authority.substringAfterLast('@')
        return stripPort(host)
    }

    /**
     * 只去掉「最后一段是纯数字」的端口。
     *
     * 不能无脑 `substringBeforeLast(':')`：IPv6 地址里全是冒号，
     * 那样会把 `[::1]` 截成 `[::`。
     */
    private fun stripPort(host: String): String {
        val colon = host.lastIndexOf(':')
        if (colon <= 0) return host
        val port = host.substring(colon + 1)
        val isPort = port.isNotEmpty() && port.all { it.isDigit() }
        return if (isPort) host.substring(0, colon) else host
    }
}
