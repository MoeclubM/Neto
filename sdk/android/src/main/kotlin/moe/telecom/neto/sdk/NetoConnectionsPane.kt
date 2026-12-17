package moe.telecom.neto.sdk

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetoConnectionsPane(
    snapshot: NetoSnapshot,
    client: NetoControllerClient,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subTab by rememberSaveable { mutableStateOf("active") }
    var query by rememberSaveable { mutableStateOf("") }
    var netFilter by rememberSaveable { mutableStateOf("all") }
    var sortIndex by rememberSaveable { mutableIntStateOf(0) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var connSnap by remember { mutableStateOf(NetoConnectionsSnapshot()) }
    var detailItem by remember { mutableStateOf<Pair<NetoActiveConnection, Boolean>?>(null) }

    val sortLabels = listOf("最新", "下载速率", "上传速率", "总流量", "域名")
    val netOptions = listOf("all" to "全部", "tcp" to "TCP", "udp" to "UDP")

    LaunchedEffect(paused) {
        connSnap = client.fetchConnections()
        while (isActive && !paused) {
            delay(1000L)
            connSnap = client.fetchConnections()
        }
    }

    val isClosed = subTab == "closed"
    val source = if (isClosed) connSnap.closed else connSnap.active
    val q = query.trim().lowercase()
    val filtered = remember(source, netFilter, q, sortIndex, isClosed) {
        val matching = source.filter { c ->
            (netFilter == "all" || c.network.equals(netFilter, ignoreCase = true)) &&
                (q.isEmpty() ||
                    c.host.lowercase().contains(q) ||
                    c.rule.lowercase().contains(q) ||
                    c.outbound.lowercase().contains(q))
        }
        when (sortIndex) {
            1 -> matching.sortedWith(compareByDescending<NetoActiveConnection> { it.downloadSpeedBps }.thenByDescending { it.downloadBytes })
            2 -> matching.sortedWith(compareByDescending<NetoActiveConnection> { it.uploadSpeedBps }.thenByDescending { it.uploadBytes })
            3 -> matching.sortedByDescending { it.uploadBytes + it.downloadBytes }
            4 -> matching.sortedBy { it.host.lowercase() }
            else -> if (isClosed) {
                matching.sortedWith(compareByDescending<NetoActiveConnection> { it.closedAtMs }.thenByDescending { it.id })
            } else {
                matching.sortedWith(compareByDescending<NetoActiveConnection> { it.startedAtMs }.thenByDescending { it.id })
            }
        }.take(200)
    }

    val nowMs = System.currentTimeMillis()
    val summaryText = if (isClosed) {
        "已关闭 ${connSnap.closed.size} 条 · 累计 ↑ ${formatNetoBytes(connSnap.totalUploadBytes)} ↓ ${formatNetoBytes(connSnap.totalDownloadBytes)}"
    } else {
        "活跃 ${connSnap.active.size} · ↑ ${formatNetoSpeed(connSnap.totalUploadSpeedBps)} ↓ ${formatNetoSpeed(connSnap.totalDownloadSpeedBps)} · 累计 ↑ ${formatNetoBytes(connSnap.totalUploadBytes)} ↓ ${formatNetoBytes(connSnap.totalDownloadBytes)}"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        overscrollEffect = null,
    ) {
        item(key = "connection-filters") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val inline = maxWidth >= 460.dp && LocalDensity.current.fontScale < 1.3f
                    val tabs: @Composable (Modifier) -> Unit = { tabsModifier ->
                        Row(
                            modifier = tabsModifier,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { subTab = "active" },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                colors = if (!isClosed) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                            ) {
                                Text("活跃", maxLines = 1)
                            }
                            Button(
                                onClick = { subTab = "closed" },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                colors = if (isClosed) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                            ) {
                                Text("已关闭", maxLines = 1)
                            }
                        }
                    }
                    val actions: @Composable () -> Unit = {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NetoFilterChip(
                                label = if (paused) "继续刷新" else "暂停刷新",
                                selected = paused,
                                onClick = { paused = !paused },
                            )
                            TextButton(
                            modifier = Modifier.heightIn(min = 48.dp),
                                onClick = {
                                    if (isClosed) {
                                        client.clearClosedConnections()
                                    } else {
                                        client.closeAllConnections()
                                    }
                                    scope.launch {
                                        delay(150L)
                                        connSnap = client.fetchConnections()
                                    }
                                },
                                enabled = if (isClosed) connSnap.closed.isNotEmpty() else connSnap.active.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) { Text(if (isClosed) "清空历史" else "断开全部") }
                        }
                    }
                    if (inline) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tabs(Modifier.weight(1f))
                            actions()
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            tabs(Modifier.fillMaxWidth())
                            actions()
                        }
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("筛选主机、规则或出站", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    netOptions.forEach { (key, label) ->
                        NetoFilterChip(
                            label = label,
                            selected = netFilter == key,
                            onClick = { netFilter = key },
                        )
                    }
                    NetoFilterChip(
                        label = "排序 · ${sortLabels[sortIndex]}",
                        selected = sortIndex != 0,
                        onClick = { sortIndex = (sortIndex + 1) % sortLabels.size },
                    )
                }

                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (filtered.isEmpty()) {
            item(key = "empty") {
                NetoCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Text(
                        text = if (source.isEmpty()) {
                            if (isClosed) "暂无已关闭会话" else "暂无活跃会话"
                        } else {
                            "无匹配会话"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(filtered, key = { "$subTab-${it.id}-${it.closedAtMs}" }) { item ->
                val durationMs = if (isClosed) {
                    (item.closedAtMs - item.startedAtMs).coerceAtLeast(0L)
                } else {
                    (nowMs - item.startedAtMs).coerceAtLeast(0L)
                }
                NetoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { detailItem = item to isClosed },
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = item.host,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                NetoInlineBadge(item.network.uppercase())
                                if (item.outbound.isNotBlank()) {
                                    NetoInlineBadge(item.outbound, Color(0xFF3884EB))
                                }
                                if (item.rule.isNotBlank()) {
                                    NetoInlineBadge(item.rule)
                                }
                            }
                            Text(
                                text = if (isClosed) {
                                    "↑ ${formatNetoBytes(item.uploadBytes)} ↓ ${formatNetoBytes(item.downloadBytes)} · ${formatNetoDuration(durationMs)} · ${formatNetoTimeMs(item.closedAtMs)}"
                                } else {
                                    "↑ ${formatNetoSpeed(item.uploadSpeedBps)} ↓ ${formatNetoSpeed(item.downloadSpeedBps)} · 累计 ↑ ${formatNetoBytes(item.uploadBytes)} ↓ ${formatNetoBytes(item.downloadBytes)} · ${formatNetoDuration(durationMs)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!isClosed) {
                            TextButton(
                                onClick = {
                                    client.closeConnection(item.id)
                                    scope.launch {
                                        delay(120L)
                                        connSnap = client.fetchConnections()
                                    }
                                },
                            ) { Text("断开") }
                        }
                    }
                }
            }
        }
    }

    val currentDetail = detailItem
    NetoDialog(
        show = currentDetail != null,
        title = "会话详情",
        onDismissRequest = { detailItem = null },
    ) {
        if (currentDetail != null) {
            val (item, closedFlag) = currentDetail
            val durationMs = if (closedFlag) {
                (item.closedAtMs - item.startedAtMs).coerceAtLeast(0L)
            } else {
                (System.currentTimeMillis() - item.startedAtMs).coerceAtLeast(0L)
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NetoConnectionDetailRow("目标主机", item.host)
                NetoConnectionDetailRow("传输协议", item.network.uppercase())
                NetoConnectionDetailRow("出站策略", item.outbound.ifBlank { "-" })
                NetoConnectionDetailRow("命中规则", item.rule.ifBlank { "-" })
                NetoConnectionDetailRow("会话状态", if (closedFlag) "已关闭" else "活跃")
                if (!closedFlag) {
                    NetoConnectionDetailRow(
                        "实时速率",
                        "↑ ${formatNetoSpeed(item.uploadSpeedBps)} · ↓ ${formatNetoSpeed(item.downloadSpeedBps)}",
                    )
                }
                NetoConnectionDetailRow(
                    "累计流量",
                    "↑ ${formatNetoBytes(item.uploadBytes)} · ↓ ${formatNetoBytes(item.downloadBytes)}",
                )
                NetoConnectionDetailRow("建立时间", formatNetoTimeMs(item.startedAtMs))
                NetoConnectionDetailRow("持续时长", formatNetoDuration(durationMs))
                if (closedFlag) {
                    NetoConnectionDetailRow("关闭时间", formatNetoTimeMs(item.closedAtMs))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = { detailItem = null },
                    modifier = Modifier.weight(1f),
                ) { Text("关闭") }
                if (!closedFlag) {
                    TextButton(
                        onClick = {
                            client.closeConnection(item.id)
                            detailItem = null
                            scope.launch {
                                delay(120L)
                                connSnap = client.fetchConnections()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("断开连接") }
                }
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("host", item.host))
                        detailItem = null
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("复制主机") }
            }
        }
    }
}

@Composable
private fun NetoConnectionDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
    }
}
