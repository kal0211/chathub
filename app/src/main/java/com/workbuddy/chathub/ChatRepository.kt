package com.workbuddy.chathub

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

object ChatRepository {

    private const val TAG = "ChatHub"
    private const val MAX_MESSAGES = 3000
    private const val DEDUP_WINDOW_MS = 4000L

    private val sensitiveWords = listOf(
        "验证码", "校验码", "动态码", "安全码", "支付密码", "银行卡",
        "转账", "付款", "收款", "余额", "密码", "身份证号"
    )

    private val lock = Any()
    private var ctx: Context? = null

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _sources = MutableStateFlow<List<SourceInfo>>(emptyList())
    val sources: StateFlow<List<SourceInfo>> = _sources.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (ctx != null) return
            ctx = context.applicationContext
            loadLocked()
        }
    }

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
    }

    fun onNotificationPosted(sbn: StatusBarNotification) {
        val context = ctx ?: return
        val pkg = sbn.packageName
        val userId = sbn.userId
        val extras = sbn.notification.extras ?: return

        val title = extras.getString(Notification.EXTRA_TITLE)?.trim().orEmpty()
        val subText = extras.getString(Notification.EXTRA_SUB_TEXT)?.trim().orEmpty()
        val bigText = extras.getString(Notification.EXTRA_BIG_TEXT)?.trim().orEmpty()
        val text = (extras.getString(Notification.EXTRA_TEXT)?.trim().orEmpty())
            .let { if (bigText.isNotEmpty()) bigText else it }

        val appLabel = try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }

        val conversation = when {
            title.isNotEmpty() && title != appLabel && title != "微信" && title != "QQ" -> title
            subText.isNotEmpty() -> subText
            else -> title.ifEmpty { appLabel }
        }

        val body = if (text == conversation) "" else text
        if (conversation.isEmpty() && body.isEmpty()) return

        val sourceKey = "$pkg|$userId"
        val source = synchronized(lock) {
            val existing = _sources.value.firstOrNull { it.key == sourceKey }
            if (existing == null) {
                val created = SourceInfo(key = sourceKey, packageName = pkg, userId = userId)
                val updated = _sources.value + created
                _sources.value = updated
                saveSourcesLocked(updated)
                created
            } else existing
        }

        if (!source.enabled) return

        val combined = "$conversation $body"
        if (_settings.value.hideSensitive && sensitiveWords.any { combined.contains(it, ignoreCase = true) }) {
            return
        }

        val now = System.currentTimeMillis()
        val duplicate = _messages.value.firstOrNull {
            it.sourceKey == sourceKey && it.conversation == conversation &&
                it.body == body && now - it.timestamp < DEDUP_WINDOW_MS
        }
        if (duplicate != null) return

        val message = ChatMessage(
            id = UUID.randomUUID().toString(),
            sourceKey = sourceKey,
            conversation = conversation,
            body = body,
            timestamp = now,
            packageName = pkg,
            userId = userId
        )

        synchronized(lock) {
            val cutoff = now - _settings.value.retentionDays * 24L * 60L * 60L * 1000L
            val merged = (_messages.value + message)
                .filter { it.timestamp >= cutoff }
                .takeLast(MAX_MESSAGES)
                .sortedByDescending { it.timestamp }
            _messages.value = merged
            saveMessagesLocked(merged)
        }
        Log.d(TAG, "captured: $pkg [$conversation] ${body.take(40)}")
    }

    fun setAlias(key: String, alias: String) {
        synchronized(lock) {
            val updated = _sources.value.map {
                if (it.key == key) it.copy(alias = alias.trim()) else it
            }
            _sources.value = updated
            saveSourcesLocked(updated)
        }
    }

    fun setSourceEnabled(key: String, enabled: Boolean) {
        synchronized(lock) {
            val updated = _sources.value.map {
                if (it.key == key) it.copy(enabled = enabled) else it
            }
            _sources.value = updated
            saveSourcesLocked(updated)
        }
    }

    fun updateSettings(
        hideSensitive: Boolean = _settings.value.hideSensitive,
        guardEnabled: Boolean = _settings.value.guardEnabled,
        retentionDays: Int = _settings.value.retentionDays
    ) {
        synchronized(lock) {
            val updated = AppSettings(hideSensitive, guardEnabled, retentionDays)
            _settings.value = updated
            saveSettingsLocked(updated)
        }
    }

    fun clearMessages() {
        synchronized(lock) {
            _messages.value = emptyList()
            saveMessagesLocked(emptyList())
        }
    }

    fun isNotificationAccessGranted(context: Context): Boolean {
        val enabled = android.provider.Settings.Secure.getString(
            context.contentResolver, "enabled_notification_listeners"
        ).orEmpty()
        return enabled.contains(context.packageName)
    }

    fun openSource(context: Context, sourceKey: String) {
        val info = _sources.value.firstOrNull { it.key == sourceKey } ?: return
        try {
            val userContext = context.createContextAsUser(UserHandle.of(info.userId), 0)
            val intent = userContext.packageManager.getLaunchIntentForPackage(info.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                userContext.startActivity(intent)
                return
            }
        } catch (_: Exception) {
            Log.w(TAG, "cannot launch as user ${info.userId}, fallback to current user")
        }
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(info.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        } catch (_: Exception) {
            Log.w(TAG, "cannot launch ${info.packageName}")
        }
    }

    private fun file(name: String): File = File(ctx!!.filesDir, name)

    private fun loadLocked() {
        try {
            val settingsFile = file("settings.json")
            if (settingsFile.exists()) {
                val json = JSONObject(settingsFile.readText())
                _settings.value = AppSettings(
                    hideSensitive = json.optBoolean("hideSensitive", true),
                    guardEnabled = json.optBoolean("guardEnabled", true),
                    retentionDays = json.optInt("retentionDays", 30)
                )
            }
            val sourcesFile = file("sources.json")
            if (sourcesFile.exists()) {
                val arr = JSONArray(sourcesFile.readText())
                val list = mutableListOf<SourceInfo>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pkg = o.optString("packageName")
                    val uid = o.optInt("userId", 0)
                    list.add(
                        SourceInfo(
                            key = o.optString("key", "$pkg|$uid"),
                            packageName = pkg,
                            userId = uid,
                            alias = o.optString("alias", ""),
                            enabled = o.optBoolean("enabled", true)
                        )
                    )
                }
                _sources.value = list
            }
            val messagesFile = file("messages.json")
            if (messagesFile.exists()) {
                val arr = JSONArray(messagesFile.readText())
                val list = mutableListOf<ChatMessage>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        ChatMessage(
                            id = o.optString("id"),
                            sourceKey = o.optString("sourceKey"),
                            conversation = o.optString("conversation"),
                            body = o.optString("body"),
                            timestamp = o.optLong("timestamp"),
                            packageName = o.optString("packageName"),
                            userId = o.optInt("userId", 0)
                        )
                    )
                }
                _messages.value = list.sortedByDescending { it.timestamp }.take(MAX_MESSAGES)
            }
        } catch (e: Exception) {
            Log.e(TAG, "load failed", e)
        }
    }

    private fun saveMessagesLocked(list: List<ChatMessage>) {
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("sourceKey", m.sourceKey)
                    .put("conversation", m.conversation)
                    .put("body", m.body)
                    .put("timestamp", m.timestamp)
                    .put("packageName", m.packageName)
                    .put("userId", m.userId)
            )
        }
        file("messages.json").writeText(arr.toString())
    }

    private fun saveSourcesLocked(list: List<SourceInfo>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject()
                    .put("key", s.key)
                    .put("packageName", s.packageName)
                    .put("userId", s.userId)
                    .put("alias", s.alias)
                    .put("enabled", s.enabled)
            )
        }
        file("sources.json").writeText(arr.toString())
    }

    private fun saveSettingsLocked(value: AppSettings) {
        file("settings.json").writeText(
            JSONObject()
                .put("hideSensitive", value.hideSensitive)
                .put("guardEnabled", value.guardEnabled)
                .put("retentionDays", value.retentionDays)
                .toString()
        )
    }

    fun formatTime(timestamp: Long): String =
        java.text.SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(timestamp))
}
