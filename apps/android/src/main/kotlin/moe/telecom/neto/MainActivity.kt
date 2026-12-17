package moe.telecom.neto

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import moe.telecom.neto.sdk.NetoPageEntrance
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import moe.telecom.neto.sdk.InstalledAppEntry
import moe.telecom.neto.sdk.NetoArrowPreference
import moe.telecom.neto.sdk.NetoConnectionsPane
import moe.telecom.neto.sdk.NetoControllerClient
import moe.telecom.neto.sdk.NetoDialog
import moe.telecom.neto.sdk.NetoHomePane
import moe.telecom.neto.sdk.NetoLogEntry
import moe.telecom.neto.sdk.NetoNodesPane
import moe.telecom.neto.sdk.NetoProfilesPane
import moe.telecom.neto.sdk.NetoRulesPane
import moe.telecom.neto.sdk.NetoSettingsPane
import moe.telecom.neto.sdk.NetoSnapshot
import moe.telecom.neto.sdk.NetoTheme

enum class NetoTab(val title: String, val icon: ImageVector) {
    HOME("主页", Icons.Rounded.Bolt),
    NODES("节点", Icons.Rounded.Dns),
    CONNECTIONS("会话", Icons.Rounded.SwapVert),
    RULES("规则", Icons.AutoMirrored.Rounded.AltRoute),
    PROFILES("订阅", Icons.Rounded.CloudDownload),
    SETTINGS("设置", Icons.Rounded.Settings),
}

class MainActivity : ComponentActivity() {
    private lateinit var client: NetoControllerClient

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                client.startVpn()
            } else {
                Toast.makeText(this, "未授予 VPN 权限", Toast.LENGTH_SHORT).show()
            }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        client = NetoControllerClient(applicationContext, appTitle = "Neto", userAgent = "Aerion")
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            val snapshot by client.snapshot.collectAsStateWithLifecycle()
            val logs by client.logs.collectAsStateWithLifecycle()
            val apps by client.installedApps.collectAsStateWithLifecycle()
            val busy by client.busy.collectAsStateWithLifecycle()
            val actionError by client.actionError.collectAsStateWithLifecycle()

            LaunchedEffect(snapshot.settings.themeMode) {
                applyEdgeToEdge(snapshot.settings.themeMode)
            }

            NetoTheme(snapshot.settings.themeMode) {
                NetoStandaloneApp(
                    client = client,
                    snapshot = snapshot,
                    logs = logs,
                    installedApps = apps,
                    busy = busy,
                    actionError = actionError,
                    onRequestConnect = { requestVpnStart() },
                )
            }
        }
    }

    private fun requestVpnStart() {
        val intent = client.prepareVpnPermission()
        if (intent != null) {
            vpnPermissionLauncher.launch(intent)
        } else {
            client.startVpn()
        }
    }

    private fun applyEdgeToEdge(themeMode: String) {
        val dark = when (themeMode) {
            "dark" -> true
            "light" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        if (dark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun NetoStandaloneApp(
    client: NetoControllerClient,
    snapshot: NetoSnapshot,
    logs: List<NetoLogEntry>,
    installedApps: List<InstalledAppEntry>,
    busy: Boolean,
    actionError: String?,
    onRequestConnect: () -> Unit,
) {
    var currentTab by rememberSaveable { mutableStateOf(NetoTab.HOME) }
    var detailTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var requestManualNode by rememberSaveable { mutableStateOf(false) }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    var showMore by rememberSaveable { mutableStateOf(false) }
    val tabStates = rememberSaveableStateHolder()
    val keyboardVisible = WindowInsets.isImeVisible
    val surface = MaterialTheme.colorScheme.surface

    fun navigate(tab: NetoTab) {
        showMore = false
        if (currentTab != tab) detailTitle = null
        currentTab = tab
    }

    BackHandler(enabled = currentTab != NetoTab.HOME && !showMore) {
        navigate(NetoTab.HOME)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fontScale = LocalDensity.current.fontScale
        val useRail = maxWidth >= 600.dp
        val mainTabs = if (maxWidth >= 360.dp && fontScale < 1.5f) {
            listOf(NetoTab.HOME, NetoTab.NODES, NetoTab.CONNECTIONS, NetoTab.PROFILES)
        } else {
            listOf(NetoTab.HOME, NetoTab.NODES, NetoTab.PROFILES)
        }
        val overflowTabs = NetoTab.entries.filter { it !in mainTabs }

        LaunchedEffect(useRail) {
            if (useRail) showMore = false
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                if (currentTab != NetoTab.HOME) TopAppBar(
                    title = { Text(detailTitle ?: currentTab.title) },
                    navigationIcon = {
                        if (detailTitle != null) IconButton(onClick = { backDispatcher?.onBackPressed() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = surface),
                )
            },
            bottomBar = {
                if (!useRail && !keyboardVisible && detailTitle == null) {
                    NetoBottomTabs(
                        destinations = mainTabs,
                        currentTab = currentTab,
                        onSelect = ::navigate,
                        onMore = { showMore = true },
                    )
                }
            },
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding),
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        windowInsets = WindowInsets(0, 0, 0, 0),
                    ) {
                        NetoTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { navigate(tab) },
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = { Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = if (currentTab == NetoTab.HOME) 680.dp else 920.dp)
                            .fillMaxSize(),
                    ) {
                        tabStates.SaveableStateProvider(currentTab.name) {
                            NetoPageEntrance(currentTab) {
                                NetoPage(
                                    tab = currentTab,
                                    client = client,
                                    snapshot = snapshot,
                                    logs = logs,
                                    installedApps = installedApps,
                                    busy = busy,
                                    actionError = actionError,
                                    onRequestConnect = onRequestConnect,
                                    onNavigate = ::navigate,
                                    onAddNode = { requestManualNode = true; navigate(NetoTab.NODES) },
                                    requestManualNode = requestManualNode,
                                    onManualRequestConsumed = { requestManualNode = false },
                                    onSettingsDetailChanged = { detailTitle = it },
                                )
                            }
                        }
                    }
                }
            }

            if (!useRail) {
                NetoDialog(
                    show = showMore,
                    title = "更多",
                    onDismissRequest = { showMore = false },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        overflowTabs.forEach { tab ->
                            NetoArrowPreference(
                                title = tab.title,
                                summary = when (tab) {
                                    NetoTab.CONNECTIONS -> "查看活跃和历史会话"
                                    NetoTab.RULES -> "查看分流规则和覆写"
                                    NetoTab.SETTINGS -> "管理网络、外观和更新"
                                    else -> null
                                },
                                onClick = { navigate(tab) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetoBottomTabs(
    destinations: List<NetoTab>,
    currentTab: NetoTab,
    onSelect: (NetoTab) -> Unit,
    onMore: () -> Unit,
) {
    NavigationBar(
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) {
        destinations.forEach { tab ->
            NavigationBarItem(
                selected = currentTab == tab,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
        NavigationBarItem(
            selected = currentTab !in destinations,
            onClick = onMore,
            icon = { Icon(Icons.Rounded.MoreHoriz, contentDescription = null) },
            label = { Text("更多") },
        )
    }
}

@Composable
private fun NetoPage(
    tab: NetoTab,
    client: NetoControllerClient,
    snapshot: NetoSnapshot,
    logs: List<NetoLogEntry>,
    installedApps: List<InstalledAppEntry>,
    busy: Boolean,
    actionError: String?,
    onRequestConnect: () -> Unit,
    onNavigate: (NetoTab) -> Unit,
    onAddNode: () -> Unit,
    requestManualNode: Boolean,
    onManualRequestConsumed: () -> Unit,
    onSettingsDetailChanged: (String?) -> Unit,
) {
    when (tab) {
        NetoTab.HOME -> NetoHomePane(
            snapshot = snapshot,
            client = client,
            onToggleConnect = {
                if (snapshot.connection.connected) client.stopVpn() else onRequestConnect()
            },
            onOpenNodes = { onNavigate(NetoTab.NODES) },
            onAddLocalNode = onAddNode,
            onOpenProfiles = { onNavigate(NetoTab.PROFILES) },
            onOpenConnections = { onNavigate(NetoTab.CONNECTIONS) },
            actionError = actionError,
            applyStatusBarPadding = false,
        )
        NetoTab.NODES -> NetoNodesPane(
            snapshot = snapshot,
            client = client,
            allowLocalNodes = true,
            requestManualNode = requestManualNode,
            onManualRequestConsumed = onManualRequestConsumed,
        )
        NetoTab.CONNECTIONS -> NetoConnectionsPane(
            snapshot = snapshot,
            client = client,
        )
        NetoTab.RULES -> NetoRulesPane(
            snapshot = snapshot,
            client = client,
        )
        NetoTab.PROFILES -> NetoProfilesPane(
            snapshot = snapshot,
            client = client,
            busy = busy,
            actionError = actionError,
        )
        NetoTab.SETTINGS -> NetoSettingsPane(
            snapshot = snapshot,
            logs = logs,
            installedApps = installedApps,
            client = client,
            appTitle = "Neto",
            updateRepo = "MoeclubM/Neto",
            appVersion = BuildConfig.VERSION_NAME,
            onInstallApk = ::installDownloadedApk,
            onDetailTitleChanged = onSettingsDetailChanged,
        )
    }
}

private fun installDownloadedApk(context: Context, apkFile: File) {
    val pm = context.packageManager
    val pkgInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
        ?: throw IllegalStateException("下载的安装包无法解析")
    if (pkgInfo.packageName != context.packageName) {
        throw IllegalStateException("更新安装包包名不匹配：${pkgInfo.packageName}")
    }
    if (!pm.canRequestPackageInstalls()) {
        val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(permIntent)
        Toast.makeText(context, "请允许安装未知来源更新后重试", Toast.LENGTH_LONG).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    context.startActivity(installIntent)
}
