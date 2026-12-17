package moe.telecom.neto.sdk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetoHomePane(
    snapshot: NetoSnapshot,
    client: NetoControllerClient,
    onToggleConnect: () -> Unit,
    onOpenNodes: () -> Unit,
    onOpenProfiles: (() -> Unit)? = null,
    onOpenConnections: (() -> Unit)? = null,
    onAddLocalNode: (() -> Unit)? = null,
    actionError: String? = null,
    applyStatusBarPadding: Boolean = true,
    showProfilesSummaryWidget: Boolean = true,
    modifier: Modifier = Modifier,
    extraHeaderSlot: (@Composable () -> Unit)? = null,
    blockedContent: (@Composable () -> Unit)? = null,
) {
    var customizing by rememberSaveable { mutableStateOf(false) }
    val checkingConnectivity by client.checkingConnectivity.collectAsStateWithLifecycle()
    val nowMs by produceState(initialValue = System.currentTimeMillis(), key1 = snapshot.connection.connected) {
        while (snapshot.connection.connected) {
            value = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val rootModifier = if (applyStatusBarPadding) {
        modifier.fillMaxSize().statusBarsPadding()
    } else {
        modifier.fillMaxSize()
    }

    LazyColumn(
        modifier = rootModifier,
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        overscrollEffect = null,
    ) {
        if (extraHeaderSlot != null) {
            item(key = "extra-header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    extraHeaderSlot()
                }
            }
        }

        if (blockedContent != null) {
            item(key = "blocked") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    blockedContent()
                }
            }
            return@LazyColumn
        }

        item(key = "conn-card") {
            val conn = snapshot.connection
            val dotColor by animateColorAsState(when {
                conn.connected -> Color(0xFF2AA876)
                conn.connecting -> Color(0xFFE09F3E)
                else -> MaterialTheme.colorScheme.outline
            }, label = "connection indicator")
            val statusText = when {
                conn.connected -> "已连接"
                conn.connecting -> "连接中"
                else -> "未连接"
            }
            val elapsedMs = if (conn.connected && conn.connectedAtMs > 0L) {
                (nowMs - conn.connectedAtMs).coerceAtLeast(0L)
            } else {
                0L
            }
            val modeLabel = when (snapshot.settings.routingMode.lowercase()) {
                "global" -> "全局代理"
                "direct" -> "直连模式"
                else -> "规则分流"
            }
            val detailText = if (conn.connected) {
                val activeLabel = conn.activeNodeName.ifBlank { snapshot.effectiveRuleLeafName.orEmpty() }
                if (activeLabel.isNotBlank() && !snapshot.settings.routingMode.equals("direct", ignoreCase = true)) {
                    "$modeLabel · $activeLabel"
                } else {
                    modeLabel
                }
            } else {
                modeLabel
            }

            val canConnect = conn.connected || snapshot.nodes.isNotEmpty() ||
                snapshot.settings.routingMode.equals("direct", ignoreCase = true)
            val importProfile = (onAddLocalNode ?: onOpenProfiles).takeUnless { canConnect || conn.connecting }
            val buttonLabel = when {
                conn.connecting -> "连接中"
                conn.connected -> "断开"
                importProfile != null -> if (onAddLocalNode != null) "添加节点" else "添加订阅"
                else -> "连接"
            }

            NetoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val inline = maxWidth >= 360.dp && LocalDensity.current.fontScale < 1.3f
                    val status: @Composable (Modifier) -> Unit = { statusModifier ->
                        Column(
                            modifier = statusModifier,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = detailText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (conn.connected) {
                                Text(
                                    text = "连接时长 ${formatNetoDuration(elapsedMs)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (!canConnect && !conn.connecting) {
                                Text(
                                    text = "暂无可用节点，可先导入订阅或使用直连。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    val connect: @Composable (Modifier) -> Unit = { buttonModifier ->
                        Button(
                            onClick = importProfile ?: onToggleConnect,
                            modifier = buttonModifier.widthIn(min = 96.dp).heightIn(min = 48.dp),
                            enabled = !conn.connecting && (canConnect || importProfile != null),
                            colors = if (conn.connected) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                        ) {
                            Text(buttonLabel)
                        }
                    }

                    if (inline) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            status(Modifier.weight(1f))
                            connect(Modifier)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            status(Modifier.fillMaxWidth())
                            connect(Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        val errorText = actionError?.takeIf { it.isNotBlank() }
            ?: snapshot.connection.lastError?.takeIf { it.isNotBlank() }
        if (errorText != null) {
            item(key = "error-banner") {
                NetoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD8524C),
                            modifier = Modifier.weight(1f),
                        )
                        if (actionError != null) {
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp),
                                onClick = client::clearError,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) { Text("关闭") }
                        }
                    }
                }
            }
        }

        item(key = "routing-mode") {
            val modes = listOf("rule" to "规则", "global" to "全局", "direct" to "直连")
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = snapshot.settings.routingMode.equals(mode, ignoreCase = true),
                        onClick = { client.setRoutingMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                        icon = {},
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }

        if (snapshot.nodes.isNotEmpty() || onAddLocalNode == null) item(key = "node-selector") {
            val isDirect = snapshot.settings.routingMode.equals("direct", ignoreCase = true)
            val isRule = snapshot.settings.routingMode.equals("rule", ignoreCase = true)
            val primaryGroup = if (isRule) snapshot.primarySelectGroup else null
            val leafName = if (isRule) snapshot.effectiveRuleLeafName else snapshot.selectedNode?.name
            val leafNode = leafName?.let { name -> snapshot.nodes.firstOrNull { it.name == name } } ?: snapshot.selectedNode
            val selectorTitle = when {
                isDirect -> "直连模式"
                primaryGroup != null -> {
                    val directPick = primaryGroup.now ?: primaryGroup.selected ?: ""
                    if (directPick.isNotBlank() && !leafName.isNullOrBlank() && directPick != leafName) {
                        "$directPick · $leafName"
                    } else {
                        directPick.ifBlank { leafNode?.name ?: "选择节点" }
                    }
                }
                else -> leafNode?.name ?: "选择节点"
            }
            val summary = when {
                isDirect -> "流量不经过代理节点，点击可管理节点"
                snapshot.nodes.isEmpty() -> "暂无可用节点"
                leafName.equals("DIRECT", ignoreCase = true) -> "${primaryGroup?.name ?: "策略组"} · 直接连接"
                leafName.equals("REJECT", ignoreCase = true) -> "${primaryGroup?.name ?: "策略组"} · 拦截连接"
                leafNode != null -> buildString {
                    if (primaryGroup != null) append("${primaryGroup.name} · ")
                    append(leafNode.protocolLabel.ifBlank { leafNode.protocol.uppercase() })
                    leafNode.latencyMs?.let { append(" · $it ms") }
                }
                else -> "点击选择节点或策略组"
            }
            NetoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp),
            ) {
                NetoArrowPreference(
                    title = selectorTitle,
                    summary = summary,
                    onClick = onOpenNodes,
                )
            }
        }

        val allWidgets = snapshot.settings.dashboardWidgets.filter {
            showProfilesSummaryWidget || it.id != "profiles_summary"
        }

        item(key = "widgets-toolbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "状态概览",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                ) {
                    if (customizing) {
                        TextButton(
                            onClick = client::resetDashboardWidgets,
                        ) { Text("恢复默认") }
                    }
                    TextButton(
                        onClick = { customizing = !customizing },
                    ) { Text(if (customizing) "完成" else "自定义") }
                }
            }
        }

        item(key = "customize-panel") {
            AnimatedVisibility(visible = customizing) {
                NetoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp),
                ) {
                    allWidgets.forEachIndexed { idx, w ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                NetoSwitchPreference(
                                    title = w.titleZh,
                                    checked = w.enabled,
                                    onCheckedChange = { on ->
                                        client.updateDashboardWidget(w.id, enabled = on)
                                    },
                                )
                            }
                            if (idx > 0) {
                                TextButton(
                                    onClick = { client.updateDashboardWidget(w.id, moveDelta = -1) },
                                ) { Text("↑") }
                            }
                            if (idx < allWidgets.lastIndex) {
                                TextButton(
                                    onClick = { client.updateDashboardWidget(w.id, moveDelta = 1) },
                                ) { Text("↓") }
                            }
                        }
                    }
                }
            }
        }

        val enabledWidgets = allWidgets.filter { it.enabled }
        enabledWidgets.forEach { w ->
            item(key = "widget-${w.id}") {
                val cardMod = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp)

                when (w.id) {
                    "network_speed" -> NetoSpeedChartCard(
                        upload = snapshot.telemetry.uploadHistory,
                        download = snapshot.telemetry.downloadHistory,
                        upBps = snapshot.telemetry.uploadSpeedBps,
                        downBps = snapshot.telemetry.downloadSpeedBps,
                        title = "实时速率",
                        modifier = cardMod,
                    )

                    "latency_probe" -> NetoLatencyChartCard(
                        samples = snapshot.telemetry.latencyHistory,
                        currentMs = snapshot.telemetry.latencyMs,
                        title = "连通延迟",
                        trailing = {
                            TextButton(onClick = client::probeTunnelNow) { Text("探测") }
                        },
                        modifier = cardMod,
                    )

                    "active_connections" -> NetoCard(
                        modifier = cardMod,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "活跃会话",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (snapshot.connection.connected) {
                                    TextButton(onClick = client::closeAllConnections) { Text("断开全部") }
                                }
                                if (onOpenConnections != null) {
                                    TextButton(onClick = onOpenConnections) { Text("查看") }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${snapshot.telemetry.activeSessions} 个并发会话",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "累计 ↑ ${formatNetoBytes(snapshot.telemetry.uploadBytes)} · ↓ ${formatNetoBytes(snapshot.telemetry.downloadBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    "exit_check" -> NetoCard(
                        modifier = cardMod,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "出口检测",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = client::checkConnectivity,
                            ) { Text(if (checkingConnectivity) "检测中..." else "检测") }
                        }
                        Spacer(Modifier.height(4.dp))
                        val checkRes = snapshot.lastNetworkCheck
                        if (checkRes == null) {
                            Text(text = "未检测", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "检测出口 IP 与站点连通延迟",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            val ipLine = listOfNotNull(checkRes.exitIp, checkRes.exitCountry, checkRes.exitIsp)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            Text(
                                text = ipLine.ifBlank { "未识别出口 IP" },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (checkRes.targets.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    checkRes.targets.forEach { t ->
                                        val tint = when {
                                            !t.ok || t.latencyMs == null -> Color(0xFFD8524C)
                                            t.latencyMs < 200L -> Color(0xFF2AA876)
                                            t.latencyMs < 500L -> Color(0xFFE09F3E)
                                            else -> Color(0xFFD8524C)
                                        }
                                        NetoInlineBadge(
                                            text = t.latencyMs?.let { "${t.name} ${it}ms" } ?: "${t.name} 超时",
                                            color = tint,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "traffic_usage" -> NetoCard(
                        modifier = cardMod,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        val totalSession = snapshot.telemetry.uploadBytes + snapshot.telemetry.downloadBytes
                        Text(
                            text = "流量统计",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "会话流量 ${formatNetoBytes(totalSession)}",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "上传 ${formatNetoBytes(snapshot.telemetry.uploadBytes)} · 下载 ${formatNetoBytes(snapshot.telemetry.downloadBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val prof = snapshot.activeProfile
                        if (showProfilesSummaryWidget && prof != null && prof.totalBytes > 0L) {
                            val frac = (prof.usedBytes.toFloat() / prof.totalBytes.toFloat()).coerceIn(0f, 1f)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "配额 ${formatNetoBytes(prof.usedBytes)} / ${formatNetoBytes(prof.totalBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                    }

                    "profiles_summary" -> {
                        val prof = snapshot.activeProfile
                        NetoCard(
                            modifier = cardMod,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "订阅概览",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (prof != null && prof.url.isNotBlank()) {
                                        TextButton(onClick = { client.refreshProfile(prof.id) }) { Text("刷新") }
                                    }
                                    if (onOpenProfiles != null) {
                                        TextButton(onClick = onOpenProfiles) { Text("管理") }
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = prof?.name ?: "未配置订阅",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (prof != null) "${prof.nodeCount} 节点 · ${prof.ruleCount} 规则" else "暂无订阅",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    "runtime_info" -> NetoCard(
                        modifier = cardMod,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        val ips = listOfNotNull(snapshot.telemetry.intranetIpv4, snapshot.telemetry.intranetIpv6)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        Text(
                            text = "运行信息",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "内网地址 ${ips.ifBlank { "-" }}",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "混合端口 ${snapshot.settings.mixedPort} · 内存 ${formatNetoBytes(snapshot.telemetry.memoryBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NetoInlineBadge(
    text: String,
    color: Color? = null,
) {
    val bg = (color ?: MaterialTheme.colorScheme.outline).copy(alpha = 0.16f)
    val fg = color ?: MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
