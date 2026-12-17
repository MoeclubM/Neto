package moe.telecom.neto.sdk

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun NetoManualProfilePane(
    client: NetoControllerClient,
    snapshot: NetoSnapshot,
    addNode: Boolean,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val profiles = snapshot.profiles.filter { it.kind == "local" && it.url.isBlank() }
    val defaultId = if (addNode) profiles.firstOrNull { it.active }?.id ?: profiles.firstOrNull()?.id else null
    var destinationId by rememberSaveable { mutableStateOf(defaultId) }
    val destination = profiles.firstOrNull { it.id == destinationId }
    var profileName by rememberSaveable { mutableStateOf("") }
    var nodeName by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    // Do not put credentials in the Activity's saved-instance state.
    var password by remember { mutableStateOf("") }
    var protocol by rememberSaveable { mutableStateOf(0) }
    val protocols = listOf("SOCKS5", "HTTP", "HTTPS", "Trojan", "Shadowsocks")
    val ciphers = listOf("aes-128-gcm", "aes-256-gcm", "chacha20-ietf-poly1305")
    var cipher by rememberSaveable { mutableStateOf(0) }
    val portValue = port.toIntOrNull()
    val hostValue = host.trim()
    val validHost = hostValue.isNotEmpty() && hostValue.none { it.isWhitespace() || it in "/?#@" }
        && (!hostValue.contains(':') || (hostValue.count { it == ':' } >= 2 && hostValue.removeSurrounding("[", "]").all { it in "0123456789abcdefABCDEF:." }))
    val validNode = nodeName.isNotBlank() && validHost && portValue != null && portValue in 1..65535
        && if (protocol >= 3) password.isNotEmpty() else (user.isBlank() == password.isEmpty())
    val canSave = !busy && (destination != null || profileName.isNotBlank()) && (!addNode || validNode)

    BackHandler(onBack = onBack)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        overscrollEffect = null,
    ) {
        item("header") {
            NetoSubpageHeader(title = if (addNode) "手动添加节点" else "手动创建配置", onBack = onBack)
        }
        item("profile") {
            NetoSectionTitle("本地配置")
            NetoCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (addNode && profiles.isNotEmpty()) {
                        NetoDropdownPreference(
                            title = "保存到",
                            items = listOf("新建本地配置") + profiles.map { it.name },
                            selectedIndex = if (destination == null) 0 else profiles.indexOf(destination) + 1,
                            onSelectedIndexChange = { destinationId = profiles.getOrNull(it - 1)?.id },
                        )
                    }
                    if (destination == null) {
                        NetoManualField("配置名称", profileName) { profileName = it.take(80) }
                    }
                    Text(
                        if (addNode) "仅修改本地配置，不会覆盖远程订阅。" else "新配置默认直连，之后可在「节点」中添加代理。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (addNode) item("node") {
            NetoSectionTitle("节点参数")
            NetoCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetoDropdownPreference(
                        title = "协议",
                        items = protocols,
                        selectedIndex = protocol,
                        onSelectedIndexChange = { protocol = it; password = "" },
                    )
                    NetoManualField("节点名称", nodeName) { nodeName = it.take(80) }
                    NetoManualField("服务器域名或 IP", host) { host = it.take(255) }
                    NetoManualField("端口（1–65535）", port) { port = it.filter(Char::isDigit).take(5) }
                    if (protocol < 3) NetoManualField("用户名（可选）", user) { user = it }
                    if (protocol == 4) {
                        NetoDropdownPreference(
                            title = "加密方式", items = ciphers, selectedIndex = cipher,
                            onSelectedIndexChange = { cipher = it },
                        )
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (protocol >= 3) "密码" else "密码（可选）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (!error.isNullOrBlank()) item("error") {
            Text(error, modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
        }
        item("save") {
            Button(
                onClick = {
                    if (!canSave) return@Button
                    val node = if (!addNode) null else JSONObject()
                        .put("name", nodeName.trim())
                        .put("type", listOf("socks5", "http", "http", "trojan", "ss")[protocol])
                        .put("server", hostValue.removeSurrounding("[", "]"))
                        .put("port", requireNotNull(portValue))
                        .apply {
                            if (protocol == 2) put("tls", true)
                            if (protocol < 3 && user.isNotBlank()) put("username", user)
                            if (password.isNotEmpty()) put("password", password)
                            if (protocol == 4) put("cipher", ciphers[cipher])
                        }
                    val savedName = destination?.name ?: profileName.trim()
                    val done: () -> Unit = {
                        val message = if (addNode) "节点已保存到「$savedName」" else "已创建「$savedName」"
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                    if (destination != null && node != null) {
                        client.appendLocalProfileNode(destination.id, node, done)
                    } else {
                        val nodes = JSONArray().apply { if (node != null) put(node) }
                        val group = JSONObject().put("name", "节点选择").put("type", "select")
                            .put("include-all", true)
                            .put("proxies", JSONArray().put("DIRECT"))
                        val yaml = JSONObject().put("proxies", nodes)
                            .put("proxy-groups", JSONArray().put(group))
                            .put("rules", JSONArray().put("MATCH,节点选择"))
                        client.importLocalProfile(profileName.trim(), yaml.toString(), done)
                    }
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            ) { Text(if (busy) "保存中…" else if (addNode) "保存节点" else "创建配置") }
        }
    }
}

@Composable
private fun NetoManualField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, modifier = Modifier.fillMaxWidth())
}
