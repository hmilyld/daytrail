package com.hmilyld.daytrail.domain

/**
 * 变量值写进**请求体**时的转义方式。
 *
 * 消息正文是多行的，原样塞进 JSON 字符串字面量会让整段 JSON 非法——
 * 服务端只能回 400。所以请求体要按 Content-Type 决定怎么转义：
 * - JSON：转义引号、反斜杠与换行（`\n`），这是最常见的坑
 * - 表单：按 URL 编码
 * - 纯文本：原样
 */
enum class PushValueEncoding {
    RAW,
    JSON_STRING,
    URL,
}
