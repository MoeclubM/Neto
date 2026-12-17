package moe.telecom.neto.sdk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private data class GroupMemberEntry(
    val name: String,
    val subGroup: NetoProxyGroup? = null,
    val node: NetoNodeItem? = null,
    val builtinLabel: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetoNodesPane(
    snapshot: NetoSnapshot,
    client: NetoControllerClient,
    modifier: Modifier = Modifier,
    blockedContent: (@Composable () -> Unit)? = null,
    allowLocalNodes: Boolean = false,
    requestManualNode: Boolean = false,
    onManualRequestConsumed: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var protoFilter by rememberSaveable { mutableStateOf("") }
    var selectedGroupName by rememberSaveable { mutableStateOf("") }

    if (blockedContent != null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            blockedContent()
        }
        return
    }

    var manual by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(allowLocalNodes, requestManualNode) {
        if (allowLocalNodes && requestManualNode) {
            client.clearError()
            manual = true
            onManualRequestConsumed?.invoke()
        }
    }
    if (allowLocalNodes && manual) {
        val busy by client.busy.collectAsStateWithLifecycle()
        val error by client.actionError.collectAsStateWithLifecycle()
        NetoPageEntrance(manual, modifier) {
            NetoManualProfilePane(client, snapshot, true, busy, error, onBack = {
                client.clearError()
                manual = false
            })
        }
        return
    }

    val isRuleWithGroups = snapshot.settings.routingMode.equals("rule", ignoreCase = true) &&
        snapshot.proxyGroups.isNotEmpty()
    val isDirectMode = snapshot.settings.routingMode.equals("direct", ignoreCase = true)
    val q = query.trim().lowercase()

    val nodesByName = remember(snapshot.nodes) {
        snapshot.nodes.associateBy { it.name }
    }
    val groupsByName = remember(snapshot.proxyGroups) {
        snapshot.proxyGroups.associateBy { it.name }
    }
    val hasRealNodes = remember(snapshot.nodes) {
        snapshot.nodes.any { it.supported && !isNetoInfoPseudoNode(it.name) }
    }

    val activeGroup = if (isRuleWithGroups) {
        snapshot.proxyGroups.firstOrNull { it.name == selectedGroupName }
            ?: snapshot.primarySelectGroup
            ?: snapshot.proxyGroups.first()
    } else {
        null
    }

    val protocols = remember(snapshot.nodes, hasRealNodes) {
        snapshot.nodes
            .filter { !hasRealNodes || !isNetoInfoPseudoNode(it.name) }
            .map { it.protocolLabel }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val groupMembers = remember(activeGroup, nodesByName, groupsByName, hasRealNodes, q, snapshot.nodeSortMode) {
        if (activeGroup == null) {
            emptyList()
        } else {
            val rawEntries = activeGroup.proxies.map { memberName ->
                val subGrp = groupsByName[memberName]
                val node = if (subGrp == null) nodesByName[memberName] else null
                val builtin = when {
                    memberName.equals("DIRECT", ignoreCase = true) -> "直接连接"
                    memberName.equals("REJECT", ignoreCase = true) ||
                        memberName.equals("REJECT-DROP", ignoreCase = true) -> "拦截连接"
                    else -> null
                }
                GroupMemberEntry(
                    name = memberName,
                    subGroup = subGrp,
                    node = node,
                    builtinLabel = builtin,
                )
            }.filter { entry ->
                !(hasRealNodes && entry.subGroup == null && entry.builtinLabel == null && isNetoInfoPseudoNode(entry.name))
            }.filter { entry ->
                q.isEmpty() ||
                    entry.name.lowercase().contains(q) ||
                    entry.node?.protocolLabel?.lowercase()?.contains(q) == true ||
                    entry.node?.tags?.any { it.lowercase().contains(q) } == true ||
                    entry.subGroup?.groupTypeLabel?.lowercase()?.contains(q) == true
            }
            val pinned = rawEntries.filter { it.node == null }
            val nodeItems = rawEntries.filter { it.node != null }
            val sortedNodes = when (snapshot.nodeSortMode) {
                "latency" -> nodeItems.sortedWith(
                    compareBy<GroupMemberEntry> { isNetoInfoPseudoNode(it.name) }
                        .thenBy { it.node?.latencyMs ?: Long.MAX_VALUE }
                        .thenBy { it.node?.index ?: Int.MAX_VALUE }
                )
                "name" -> nodeItems.sortedWith(
                    compareBy<GroupMemberEntry> { isNetoInfoPseudoNode(it.name) }
                        .thenBy { it.name.lowercase() }
                )
                else -> nodeItems
            }
            pinned + sortedNodes
        }
    }

    val flatVisibleNodes = remember(snapshot.nodes, hasRealNodes, protoFilter, q) {
        snapshot.nodes.filter { node ->
            (!hasRealNodes || !isNetoInfoPseudoNode(node.name)) &&
            (protoFilter.isEmpty() || node.protocolLabel.equals(protoFilter, ignoreCase = true)) &&
                (q.isEmpty() ||
                    node.name.lowercase().contains(q) ||
                    node.protocolLabel.lowercase().contains(q) ||
                    node.tags.any { it.lowercase().contains(q) })
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        overscrollEffect = null,
    ) {
        if (allowLocalNodes) item(key = "add-local-node") {
            FilledTonalButton(
                onClick = { client.clearError(); manual = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("手动添加节点") }
        }
        item(key = "node-filters") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("搜索节点或协议", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            if (activeGroup != null) {
                                client.testGroupNodes(activeGroup.name)
                            } else {
                                client.testAllNodes()
                            }
                        },
                        enabled = !snapshot.nodesTesting && snapshot.nodes.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(if (snapshot.nodesTesting) "测速中" else "测速")
                    }
                }

                if (isDirectMode) {
                    NetoCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "当前为直连模式，节点暂不接管流量",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { client.setRoutingMode("rule") },
                            ) { Text("切到规则") }
                        }
                    }
                }

                if (isRuleWithGroups && activeGroup != null) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(snapshot.proxyGroups, key = { "grp-tab-" + it.name }) { grp ->
                            val selected = grp.name == activeGroup.name
                            val targetLabel = grp.now ?: grp.selected ?: "-"
                            val borderColor = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                            }
                            val bgColor = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                                    .clickable { selectedGroupName = grp.name }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = grp.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                Text(
                                    text = targetLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val currentTarget = activeGroup.now ?: activeGroup.selected ?: activeGroup.proxies.firstOrNull().orEmpty()
                    NetoNodeFilterSummary(
                        summary = activeGroup.groupTypeLabel + " · " + currentTarget,
                        sortMode = snapshot.nodeSortMode,
                        onSort = client::setNodeSort,
                    )
                } else {
                    NetoNodeFilterSummary(
                        summary = "共 ${flatVisibleNodes.size} 个节点",
                        sortMode = snapshot.nodeSortMode,
                        onSort = client::setNodeSort,
                    )
                    if (protocols.size > 1) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            item(key = "proto-all") {
                                NetoFilterChip(
                                    label = "全部",
                                    selected = protoFilter.isEmpty(),
                                    onClick = { protoFilter = "" },
                                )
                            }
                            items(protocols, key = { "proto-" + it }) { proto ->
                                NetoFilterChip(
                                    label = proto,
                                    selected = protoFilter.equals(proto, ignoreCase = true),
                                    onClick = { protoFilter = if (protoFilter.equals(proto, ignoreCase = true)) "" else proto },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (isRuleWithGroups && activeGroup != null) {
            val activeTarget = activeGroup.now ?: activeGroup.selected
            if (groupMembers.isEmpty()) {
                item(key = "grp-empty") {
                    NetoCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text(
                            text = "当前分组没有匹配的条目",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(groupMembers, key = { "gm-" + activeGroup.name + "-" + it.name }) { entry ->
                    val isSelected = entry.name == activeTarget
                    val resolvedLeafNode = if (entry.subGroup != null) {
                        snapshot.resolveGroupLeafTarget(entry.subGroup.name)?.let { nodesByName[it] }
                    } else {
                        entry.node
                    }
                    val subtitle = when {
                        entry.subGroup != null -> {
                            val subNow = entry.subGroup.now ?: entry.subGroup.selected ?: "-"
                            entry.subGroup.groupTypeLabel + " · " + subNow
                        }
                        entry.builtinLabel != null -> entry.builtinLabel
                        entry.node != null -> {
                            val tags = entry.node.tags.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                            listOfNotNull(entry.node.protocolLabel, tags).joinToString(" · ")
                        }
                        else -> ""
                    }
                    NetoCompactNodeItem(
                        title = entry.name,
                        subtitle = subtitle,
                        selected = isSelected,
                        latencyMs = resolvedLeafNode?.latencyMs,
                        hasTimeout = entry.node?.lastError != null && entry.node.latencyMs == null,
                        onClick = {
                            if (activeGroup.isManualSelect) {
                                if (entry.node == null || entry.node.supported) {
                                    client.selectGroupProxy(activeGroup.name, entry.name)
                                }
                            } else if (entry.subGroup != null) {
                                selectedGroupName = entry.subGroup.name
                            } else if (entry.node != null && entry.node.supported) {
                                client.testNode(entry.node.index)
                            }
                        },
                        onTrailingAction = when {
                            entry.subGroup != null -> ({ selectedGroupName = entry.subGroup.name })
                            entry.node != null -> ({ client.testNode(entry.node.index) })
                            else -> null
                        },
                        trailingSymbol = if (entry.subGroup != null) "›" else "↻",
                    )
                }
            }
        } else {
            if (flatVisibleNodes.isEmpty()) {
                item(key = "flat-empty") {
                    NetoCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text(
                            text = if (snapshot.nodes.isEmpty()) "当前暂无可用节点" else "没有匹配的节点",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(flatVisibleNodes, key = { "node-" + it.index }) { node ->
                    val tags = node.tags.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                    val subtitle = listOfNotNull(node.protocolLabel, tags).joinToString(" · ")
                    NetoCompactNodeItem(
                        title = node.name,
                        subtitle = subtitle,
                        selected = node.index == snapshot.selectedNodeIndex,
                        latencyMs = node.latencyMs,
                        hasTimeout = node.lastError != null && node.latencyMs == null,
                        onClick = { if (node.supported) client.selectNode(node.index) },
                        onTrailingAction = { client.testNode(node.index) },
                        trailingSymbol = "↻",
                    )
                }
            }
        }
        item(key = "bottom-pad") {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetoNodeFilterSummary(summary: String, sortMode: String, onSort: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = summary,
            modifier = Modifier.padding(end = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        listOf("default" to "默认", "latency" to "延迟", "name" to "名称").forEach { (mode, label) ->
            NetoFilterChip(label = label, selected = sortMode == mode, onClick = { onSort(mode) })
        }
    }
}

@Composable
internal fun NetoFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun NetoCompactNodeItem(
    title: String,
    subtitle: String,
    selected: Boolean,
    latencyMs: Long?,
    hasTimeout: Boolean,
    onClick: () -> Unit,
    onTrailingAction: (() -> Unit)?,
    trailingSymbol: String,
) {
    val primary = MaterialTheme.colorScheme.primary
    val borderMod = if (selected) {
        Modifier.border(1.dp, primary.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
    } else {
        Modifier
    }
    NetoCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(borderMod)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .then(
                        if (selected) {
                            Modifier.background(primary)
                        } else {
                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), CircleShape)
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val latencyText = when {
                latencyMs != null -> latencyMs.toString() + " ms"
                hasTimeout -> "超时"
                else -> null
            }
            if (latencyText != null) {
                val latColor = when {
                    latencyMs == null -> Color(0xFFD8524C)
                    latencyMs < 200L -> Color(0xFF2AA876)
                    latencyMs < 500L -> Color(0xFFE09F3E)
                    else -> Color(0xFFD8524C)
                }
                Text(
                    text = latencyText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = latColor,
                    maxLines = 1,
                )
            }
            if (onTrailingAction != null) {
                IconButton(
                    onClick = onTrailingAction,
                    modifier = Modifier.size(30.dp),
                ) {
                    Text(
                        text = trailingSymbol,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Spacer(Modifier.width(4.dp))
            }
        }
    }
}
