package moe.telecom.neto.sdk

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun NetoProfilesPane(
    snapshot: NetoSnapshot,
    client: NetoControllerClient,
    busy: Boolean,
    actionError: String?,
    modifier: Modifier = Modifier,
) {
    var subpage by rememberSaveable { mutableStateOf("root") }
    var quickUrl by rememberSaveable { mutableStateOf("") }
    var advName by rememberSaveable { mutableStateOf("") }
    var advUrl by rememberSaveable { mutableStateOf("") }
    var flag by rememberSaveable { mutableStateOf("aerion") }
    var localName by rememberSaveable { mutableStateOf("") }
    var yamlText by rememberSaveable { mutableStateOf("") }
    var editingProfile by remember { mutableStateOf<NetoProfileBrief?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportId by rememberSaveable { mutableStateOf<String?>(null) }
    var exportFeedback by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/yaml")) { uri ->
        val profileId = exportId
        exportId = null
        if (uri != null && profileId != null) {
            scope.launch {
                try {
                    val yaml = client.getProfileYaml(profileId)
                    withContext(Dispatchers.IO) {
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "无法打开目标文件" }
                            .bufferedWriter(Charsets.UTF_8).use { it.write(yaml) }
                    }
                    exportFeedback = "已导出 YAML"
                } catch (err: Exception) {
                    if (err is CancellationException) throw err
                    exportFeedback = "导出失败：请检查文件位置或配置是否仍存在。"
                }
            }
        }
    }
    val flagOptions = listOf("aerion" to "Aerion", "meta" to "Clash Meta")

    BackHandler(enabled = subpage != "root") {
        subpage = "root"
    }

    if (subpage == "manual") {
        NetoPageEntrance(subpage, modifier) {
            NetoManualProfilePane(
                client = client, snapshot = snapshot, addNode = false, busy = busy, error = actionError,
                onBack = { client.clearError(); subpage = "root" },
            )
        }
        return
    }

    if (subpage == "advanced") {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
            overscrollEffect = null,
        ) {
            item(key = "hdr") {
                NetoSubpageHeader(title = "高级与本地导入", onBack = { subpage = "root" })
            }
            item(key = "adv-remote") {
                NetoSectionTitle("远程订阅参数")
                NetoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    OutlinedTextField(
                        value = advName,
                        onValueChange = { advName = it },
                        label = { Text("备注名称（可选）", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = advUrl,
                        onValueChange = { advUrl = it },
                        label = { Text("订阅链接 URL", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        flagOptions.forEach { (key, label) ->
                            Button(
                                onClick = { flag = key },
                                modifier = Modifier.weight(1f),
                                colors = if (flag == key) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                            ) {
                                Text(label)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = {
                                if (advUrl.isNotBlank()) {
                                    client.addRemoteProfile(advName.trim(), advUrl.trim(), flag = flag) {
                                        advName = ""
                                        advUrl = ""
                                        quickUrl = ""
                                        subpage = "root"
                                    }
                                }
                            },
                            enabled = !busy && advUrl.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(),
                        ) {
                            Text(if (busy) "导入中" else "拉取添加")
                        }
                    }
                }
            }
            item(key = "adv-local") {
                NetoSectionTitle("本地 YAML 配置")
                NetoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    OutlinedTextField(
                        value = localName,
                        onValueChange = { localName = it },
                        label = { Text("配置名称（可选）", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = yamlText,
                        onValueChange = { yamlText = it },
                        label = { Text("粘贴 Clash / Aerion YAML", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 7,
                        maxLines = 14,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = {
                                client.importLocalProfile(localName.trim(), yamlText) {
                                    localName = ""
                                    yamlText = ""
                                    subpage = "root"
                                }
                            },
                            enabled = !busy && yamlText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(),
                        ) {
                            Text("保存本地配置")
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        overscrollEffect = null,
    ) {
        item(key = "create-manual") {
            Button(
                onClick = { client.clearError(); subpage = "manual" },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
            ) { Text("手动创建配置") }
        }
        exportFeedback?.let { message ->
            item(key = "export-feedback") {
                NetoPreferenceCard { Text(message, modifier = Modifier.padding(14.dp)) }
            }
        }
        item(key = "import-quick") {
            NetoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                OutlinedTextField(
                    value = quickUrl,
                    onValueChange = { quickUrl = it },
                    label = { Text("https://... 订阅链接 URL", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            if (quickUrl.isNotBlank() && advUrl.isBlank()) {
                                advUrl = quickUrl.trim()
                            }
                            subpage = "advanced"
                        },
                    ) { Text("高级 / 本地导入") }
                    Button(
                        onClick = {
                            if (quickUrl.isNotBlank()) {
                                client.addRemoteProfile("", quickUrl.trim(), flag = "aerion") {
                                    quickUrl = ""
                                }
                            }
                        },
                        enabled = !busy && quickUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        Text(if (busy) "导入中" else "导入")
                    }
                }
            }
        }

        if (!actionError.isNullOrBlank()) {
            item(key = "err") {
                NetoPreferenceCard {
                    Text(
                        actionError,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        if (snapshot.profiles.isNotEmpty()) {
            item(key = "saved-header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NetoSectionTitle("已保存订阅")
                    if (snapshot.profiles.count { it.url.isNotBlank() } > 1) {
                        TextButton(
                            onClick = client::refreshAllProfiles,
                        ) { Text("全部更新") }
                    }
                }
            }
            items(snapshot.profiles, key = { it.id }) { prof ->
                val quota = if (prof.totalBytes > 0L) {
                    " · ${formatNetoBytes(prof.usedBytes)} / ${formatNetoBytes(prof.totalBytes)}"
                } else ""
                val fmtTag = if (prof.url.isNotBlank()) {
                    if (prof.flag.equals("meta", ignoreCase = true)) "Meta · " else "Aerion · "
                } else ""
                NetoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp),
                ) {
                    NetoRadioPreference(
                        title = prof.name,
                        summary = "$fmtTag${prof.nodeCount} 节点 · ${prof.ruleCount} 规则$quota",
                        selected = prof.active,
                        onClick = { client.selectProfile(prof.id) },
                        endActions = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingProfile = prof },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Text("✎")
                                }
                                if (prof.url.isNotBlank()) {
                                    IconButton(
                                        onClick = { client.refreshProfile(prof.id) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Text("↻")
                                    }
                                }
                                IconButton(
                                    onClick = { client.deleteProfile(prof.id) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Text("✕")
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    val editing = editingProfile
    if (editing != null) {
        var editName by remember(editing.id) { mutableStateOf(editing.name) }
        var editUrl by remember(editing.id) { mutableStateOf(editing.url) }
        var editFlagIdx by remember(editing.id) {
            mutableIntStateOf(flagOptions.indexOfFirst { it.first.equals(editing.flag, ignoreCase = true) }.coerceAtLeast(0))
        }
        val intervals = listOf(15 to "每 15 分钟", 30 to "每 30 分钟", 60 to "每 1 小时", 360 to "每 6 小时", 1440 to "每 24 小时", 0 to "手动更新")
        var editAutoIdx by remember(editing.id) {
            mutableIntStateOf(intervals.indexOfFirst { it.first == editing.autoUpdateMins }.let { if (it >= 0) it else 2 })
        }
        NetoDialog(
            show = true,
            title = if (editing.kind == "local") "编辑本地配置" else "编辑订阅",
            onDismissRequest = { editingProfile = null },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("订阅名称", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (editing.url.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editUrl,
                        onValueChange = { editUrl = it },
                        label = { Text("订阅地址", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    NetoDropdownPreference(
                        title = "订阅格式",
                        summary = flagOptions[editFlagIdx].second,
                        items = flagOptions.map { it.second },
                        selectedIndex = editFlagIdx,
                        onSelectedIndexChange = { editFlagIdx = it },
                    )
                    NetoDropdownPreference(
                        title = "更新周期",
                        summary = intervals[editAutoIdx].second,
                        items = intervals.map { it.second },
                        selectedIndex = editAutoIdx,
                        onSelectedIndexChange = { editAutoIdx = it },
                    )
                }
                if (editing.kind == "local" && editing.url.isBlank()) {
                    TextButton(
                        onClick = {
                            exportFeedback = null
                            exportId = editing.id
                            val safeName = editName.trim().map { ch ->
                                if (ch.isLetterOrDigit() || ch in "-_ ") ch else '_'
                            }.joinToString("").take(80).ifBlank { "Neto-local" }
                            exportLauncher.launch("$safeName.yaml")
                            editingProfile = null
                        },
                    ) { Text("导出 YAML") }
                    Text("导出的文件可能包含节点凭据，请勿公开分享。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { editingProfile = null },
                        modifier = Modifier.weight(1f),
                    ) { Text("取消") }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = {
                            client.updateProfile(
                                id = editing.id,
                                name = editName.trim(),
                                url = if (editing.url.isNotBlank()) editUrl.trim() else null,
                                flag = if (editing.url.isNotBlank()) flagOptions[editFlagIdx].first else null,
                                autoUpdateMins = if (editing.url.isNotBlank()) intervals[editAutoIdx].first else null,
                            ) {
                                editingProfile = null
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("保存") }
                }
            }
        }
    }
}
