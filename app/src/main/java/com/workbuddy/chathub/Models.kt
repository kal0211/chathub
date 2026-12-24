package com.workbuddy.chathub

data class ChatMessage(
    val id: String,
    val sourceKey: String,
    val conversation: String,
    val body: String,
    val timestamp: Long,
    val packageName: String,
    val userId: Int
)

data class SourceInfo(
    val key: String,
    val packageName: String,
    val userId: Int,
    var alias: String = "",
    var enabled: Boolean = true
) {
    fun displayName(): String = alias.ifBlank { defaultAlias() }

    fun defaultAlias(): String {
        val base = when {
            packageName.contains("mm") -> "微信"
            packageName.contains("mobileqq") || packageName.contains("qqlite") -> "QQ"
            packageName.contains("tim") -> "TIM"
            packageName.contains("wework") -> "企业微信"
            else -> packageName.substringAfterLast('.')
        }
        return if (userId != 0) "$base · 用户$userId" else base
    }
}

data class AppSettings(
    var hideSensitive: Boolean = true,
    var guardEnabled: Boolean = true,
    var retentionDays: Int = 30
)
