@file:OptIn(ExperimentalMaterial3Api::class)

package com.workbuddy.chathub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

private val Bg = Color(0xFF121417)
private val Surface = Color(0xFF1D2126)
private val Accent = Color(0xFF5EC8A0)
private val Warning = Color(0xFFE8A65A)
private val TextPrimary = Color(0xFFF2F4F6)
private val TextMuted = Color(0xFF9AA3AD)

@Composable
fun ChatHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = Surface,
            onPrimary = Color(0xFF0D1210),
            onBackground = TextPrimary,
            onSurface = TextPrimary,
            onSurfaceVariant = TextMuted
        ),
        content = content
    )
}

@Composable
fun ChatHubScreen(
    onOpenNotificationAccess: () -> Unit,
    onOpenSource: (String) -> Unit,
    onToggleGuard: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val messages by ChatRepository.messages.collectAsState()
    val sources by ChatRepository.sources.collectAsState()
    val settings by ChatRepository.settings.collectAsState()
    val connected by ChatRepository.listenerConnected.collectAsState()

    var accessGranted by remember {
        mutableStateOf(ChatRepository.isNotificationAccessGranted(context))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessGranted = ChatRepository.isNotificationAccessGranted(context)
    }

    var selectedSource by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showKeepAlive by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = messages.filter { m ->
        (selectedSource == "ALL" || m.sourceKey == selectedSource) &&
            (query.isBlank() || m.conversation.contains(query, true) || m.body.contains(query, true))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("消息汇总", fontWeight = FontWeight.Medium) },
                actions = {
                    IconButton(onClick = { showKeepAlive = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "保活说明")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!accessGranted) {
                StatusCard(
                    title = "尚未开启通知读取权限",
                    detail = "需要授权后才能汇总微信、QQ 的新消息通知，本应用不会上传任何内容。",
                    buttonText = "去系统设置开启",
                    onClick = onOpenNotificationAccess
                )
            } else if (!connected) {
                StatusCard(
                    title = "监听服务未连接",
                    detail = "OPPO / vivo 可能冻结了后台服务，请查看保活说明并加入白名单。",
                    buttonText = "查看保活步骤",
                    onClick = { showKeepAlive = true }
                )
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 16.dp, vertical = 8.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedSource == "ALL",
                        onClick = { selectedSource = "ALL" },
                        label = { Text("全部 (${messages.size})") }
                    )
                }
                items(sources, key = { it.key }) { source ->
                    FilterChip(
                        selected = selectedSource == source.key,
                        onClick = { selectedSource = source.key },
                        label = { Text(source.displayName()) }
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true,
                placeholder = { Text("搜索会话或消息内容") }
            )

            Spacer(Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "暂无消息记录",
                        fontSize = 16.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        "开启通知读取权限后，收到微信或 QQ 消息会自动出现在这里。点击条目可跳转到对应应用回复。",
                        fontSize = 13.sp,
                        color = TextMuted,
                        lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp, vertical = 8.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { msg ->
                        val source = sources.firstOrNull { it.key == msg.sourceKey }
                        MessageCard(
                            sourceName = source?.displayName() ?: msg.packageName.substringAfterLast('.'),
                            conversation = msg.conversation,
                            body = msg.body,
                            time = ChatRepository.formatTime(msg.timestamp),
                            onClick = { onOpenSource(msg.sourceKey) }
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("设置") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("来源与账号别名", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    if (sources.isEmpty()) {
                        Text("收到第一条通知后会自动识别来源，并可在此改名。", fontSize = 13.sp, color = TextMuted)
                    }
                    sources.forEach { source ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(source.displayName(), fontSize = 13.sp)
                                Text(
                                    "${source.packageName} · 用户${source.userId}",
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = source.enabled,
                                onCheckedChange = { ChatRepository.setSourceEnabled(source.key, it) }
                            )
                        }
                        OutlinedTextField(
                            value = source.alias,
                            onValueChange = { ChatRepository.setAlias(source.key, it) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("别名，如：工作微信") }
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    HorizontalDivider()
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text("隐藏验证码与支付类通知", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(
                            checked = settings.hideSensitive,
                            onCheckedChange = { ChatRepository.updateSettings(hideSensitive = it) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            "后台守护通知（OPPO / vivo 建议开启）",
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp
                        )
                        Switch(
                            checked = settings.guardEnabled,
                            onCheckedChange = onToggleGuard
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "所有消息仅保存在本机应用私有目录，不联网、不上传、无广告。",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text("清空全部消息记录", color = Warning)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("完成") } }
        )
    }

    if (showKeepAlive) {
        AlertDialog(
            onDismissRequest = { showKeepAlive = false },
            title = { Text("OPPO / vivo 后台保活设置") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    KeepAliveStep("1", "通知使用权", "设置 → 通知与状态栏 → 通知使用权 → 开启「消息汇总」")
                    KeepAliveStep("2", "允许通知", "设置 → 通知管理 → 消息汇总 → 允许通知，通知样式选「悬浮 / 横幅」")
                    KeepAliveStep("3", "自启动", "设置 → 应用管理 → 消息汇总 → 自启动 → 允许")
                    KeepAliveStep("4", "电池与后台", "设置 → 电池 → 更多电池设置 / 后台耗电管理 → 关闭省电模式、允许后台运行、加入高耗电白名单")
                    KeepAliveStep("5", "锁定后台", "上滑进入最近任务 → 下拉「消息汇总」卡片 → 点锁定图标")
                    KeepAliveStep("6", "关闭通知精简", "ColorOS：通知管理 → 关闭「智能通知清除」；OriginOS：通知管理 → 关闭「通知精简」")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "完成以上设置后重启一次手机，再让好友发一条测试消息验证。若仍偶尔漏消息，可保持「后台守护通知」开启。",
                        fontSize = 12.sp,
                        color = TextMuted,
                        lineHeight = 18.sp
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showKeepAlive = false }) { Text("知道了") } }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空消息记录") },
            text = { Text("将删除本机保存的全部汇总消息，来源别名与设置保留。") },
            confirmButton = {
                TextButton(onClick = {
                    ChatRepository.clearMessages()
                    showClearConfirm = false
                }) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun StatusCard(
    title: String,
    detail: String,
    buttonText: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Warning)
            Spacer(Modifier.height(6.dp))
            Text(detail, fontSize = 12.sp, color = TextMuted, lineHeight = 18.sp)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onClick) { Text(buttonText) }
        }
    }
}

@Composable
private fun MessageCard(
    sourceName: String,
    conversation: String,
    body: String,
    time: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Surface),
        onClick = onClick
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(sourceName, fontSize = 12.sp, color = Accent, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Text(time, fontSize = 11.sp, color = TextMuted)
            }
            Spacer(Modifier.height(4.dp))
            Text(conversation, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            if (body.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    body,
                    fontSize = 13.sp,
                    color = TextMuted,
                    lineHeight = 19.sp,
                    maxLines = 3
                )
            }
        }
    }
}

@Composable
private fun KeepAliveStep(number: String, title: String, path: String) {
    Column(Modifier.padding(bottom = 10.dp)) {
        Text("$number. $title", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Accent)
        Text(path, fontSize = 12.sp, color = TextPrimary, lineHeight = 18.sp)
    }
}
