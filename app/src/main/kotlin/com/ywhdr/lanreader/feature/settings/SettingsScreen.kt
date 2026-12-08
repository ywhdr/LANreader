package com.ywhdr.lanreader.feature.settings

import android.os.Build
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ywhdr.lanreader.BuildConfig
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.model.CustomHeader
import com.ywhdr.lanreader.core.model.ReaderBackground
import com.ywhdr.lanreader.core.model.ReadingMode
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.model.ServerProfile
import com.ywhdr.lanreader.core.model.ThemeMode
import com.ywhdr.lanreader.core.update.UpdateState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val servers by viewModel.repository.preferencesRepository.servers.collectAsState(initial = emptyList())
  val activeServer by viewModel.repository.activeServer.collectAsState()
  val serverInfo by viewModel.repository.serverInfo.collectAsState()
  val prefs by viewModel.repository.preferencesRepository.appPreferences.collectAsState(initial = AppPreferences())
  val cachedTags by viewModel.repository.localCacheRepository.tagSuggestions.collectAsState()
  val isRefreshingTags by viewModel.isRefreshingTags.collectAsState()
  val updateState by viewModel.updateState.collectAsState()
  val testResult by viewModel.testResult.collectAsState()
  val isTesting by viewModel.isTesting.collectAsState()
  val message by viewModel.message.collectAsState()

  val snackbarHostState = remember { SnackbarHostState() }
  var editingServer by remember { mutableStateOf<ServerProfile?>(null) }
  var showEditorDialog by remember { mutableStateOf(false) }
  var showTokenDialog by remember { mutableStateOf(false) }

  LaunchedEffect(message) {
    message?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.consumeMessage()
    }
  }

  Scaffold(
    modifier = modifier,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(title = { Text("设置") })
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Section 1: Servers
      item(key = "servers_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("LANraragi 服务器", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
          FilledTonalButton(
            onClick = {
              editingServer = null
              viewModel.clearTestResult()
              showEditorDialog = true
            },
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("添加")
          }
        }
      }

      if (servers.isEmpty()) {
        item(key = "no_server_card") {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(14.dp),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text("尚未添加服务器", style = MaterialTheme.typography.titleSmall)
              Text(
                "点击右上角「添加」填写 LANraragi 地址（支持局域网 HTTP、HTTPS 反代子路径与自定义 Header）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(servers, key = { it.id }) { server ->
          val isActive = server.id == activeServer?.id
          Card(
            onClick = { if (!isActive) viewModel.selectServer(server.id) },
            colors = CardDefaults.cardColors(
              containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
              } else {
                MaterialTheme.colorScheme.surfaceContainerLow
              },
            ),
            shape = RoundedCornerShape(14.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = server.name,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = server.baseUrl,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (isActive && serverInfo != null) {
                  Text(
                    text = "v${serverInfo!!.version} · ${if (serverInfo!!.serverTracksProgress) "进度同步已开启" else "进度同步未开启"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              IconButton(
                onClick = {
                  editingServer = server
                  viewModel.clearTestResult()
                  showEditorDialog = true
                },
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = "编辑")
              }
              IconButton(onClick = { viewModel.deleteServer(server.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = "删除")
              }
            }
          }
        }
      }

      // Section 2: Appearance
      item(key = "appearance") {
        SettingsCard(title = "外观与主题") {
          Text("主题模式", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
              ThemeMode.System to "跟随系统",
              ThemeMode.Light to "浅色",
              ThemeMode.Dark to "深色",
              ThemeMode.Oled to "OLED",
            )
            modes.forEachIndexed { idx, (mode, label) ->
              SegmentedButton(
                selected = prefs.themeMode == mode,
                onClick = { viewModel.setThemeMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
              ) { Text(label, maxLines = 1) }
            }
          }

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SettingsSwitchRow(
              title = "Material You 动态取色",
              subtitle = "从系统壁纸自动提取主题色",
              checked = prefs.dynamicColor,
              onCheckedChange = viewModel::setDynamicColor,
            )
          }
        }
      }

      // Section 3: Reader defaults
      item(key = "reader_defaults") {
        SettingsCard(title = "阅读器默认设置") {
          Text("默认翻页模式", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
              ReadingMode.RightToLeft to "日漫 RTL",
              ReadingMode.LeftToRight to "普通 LTR",
              ReadingMode.Webtoon to "条漫竖滑",
            )
            modes.forEachIndexed { idx, (mode, label) ->
              SegmentedButton(
                selected = prefs.defaultReadingMode == mode,
                onClick = { viewModel.setDefaultReadingMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
              ) { Text(label, maxLines = 1) }
            }
          }

          Text("阅读背景色", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val bgs = listOf(
              ReaderBackground.Black to "纯黑",
              ReaderBackground.DarkGray to "深灰",
              ReaderBackground.White to "白色",
            )
            bgs.forEachIndexed { idx, (bg, label) ->
              SegmentedButton(
                selected = prefs.readerBackground == bg,
                onClick = { viewModel.setReaderBackground(bg) },
                shape = SegmentedButtonDefaults.itemShape(idx, bgs.size),
              ) { Text(label, maxLines = 1) }
            }
          }

          SettingsSwitchRow(
            title = "自动识别条漫 (Webtoon)",
            subtitle = "含 webtoon 标签时自动切换为竖向条漫阅读",
            checked = prefs.autoWebtoon,
            onCheckedChange = viewModel::setAutoWebtoon,
          )
          SettingsSwitchRow(
            title = "横屏原生双页阅读",
            subtitle = "横屏时自动并排渲染双页（无内存拼接开销）",
            checked = prefs.dualPageLandscape,
            onCheckedChange = viewModel::setDualPageLandscape,
          )
          SettingsSwitchRow(
            title = "双页模式封面单页偏移",
            subtitle = "第 1 页（封面）单独显示，第 2-3 页开始配对",
            checked = prefs.dualPageOffsetCover,
            onCheckedChange = viewModel::setDualPageOffsetCover,
          )
          SettingsSwitchRow(
            title = "阅读时保持屏幕常亮",
            checked = prefs.keepScreenOn,
            onCheckedChange = viewModel::setKeepScreenOn,
          )
          SettingsSwitchRow(
            title = "音量键翻页",
            checked = prefs.volumeKeyNavigation,
            onCheckedChange = viewModel::setVolumeKeyNavigation,
          )
          SettingsSwitchRow(
            title = "显示服务端页面批注 (Stamps)",
            subtitle = "展示 LANraragi 0.9.8+ 的页面坐标便签",
            checked = prefs.showStamps,
            onCheckedChange = viewModel::setShowStamps,
          )
        }
      }

      // Section 4: Cache
      item(key = "cache_section") {
        SettingsCard(title = "轻量本地缓存") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("标签补全词库", style = MaterialTheme.typography.bodyLarge)
              Text(
                text = "已缓存 ${cachedTags.size} 条标签（用于搜索自动补全）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            FilledTonalButton(
              onClick = viewModel::refreshTagCache,
              enabled = activeServer != null && !isRefreshingTags,
            ) {
              if (isRefreshingTags) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Text("刷新")
              }
            }
          }

          HorizontalDivider()

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = { viewModel.clearImageCache(context) },
              modifier = Modifier.weight(1f),
            ) {
              Text("清理图片缓存")
            }
            OutlinedButton(
              onClick = viewModel::clearTagCaches,
              modifier = Modifier.weight(1f),
            ) {
              Text("清理标签缓存")
            }
          }
        }
      }

      // Section 5: In-App Update
      item(key = "app_update") {
        SettingsCard(title = "应用更新") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text("当前版本 v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
              val statusText = when (val st = updateState) {
                UpdateState.Idle -> "来源：GitHub Releases (ywhdr/LANreader)"
                UpdateState.Checking -> "正在检查新版本…"
                is UpdateState.UpToDate -> "已是最新版本（v${st.currentVersion}）"
                is UpdateState.Available -> "发现新版本：${st.release.tagName}"
                is UpdateState.Downloading -> "正在下载 ${st.release.tagName} (${(st.progress * 100).toInt()}%)"
                is UpdateState.ReadyToInstall -> "${st.release.tagName} 已下载，等待安装"
                is UpdateState.PermissionRequired -> "等待授予安装未知应用权限"
                is UpdateState.Error -> st.message
              }
              Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (updateState is UpdateState.Error) {
                  MaterialTheme.colorScheme.error
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              )
            }
            FilledTonalButton(
              onClick = viewModel::checkForUpdates,
              enabled = updateState !is UpdateState.Checking && updateState !is UpdateState.Downloading,
            ) {
              if (updateState is UpdateState.Checking) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Text("检查更新")
              }
            }
          }

          HorizontalDivider()

          SettingsSwitchRow(
            title = "启动时自动检查更新",
            checked = prefs.autoCheckUpdates,
            onCheckedChange = viewModel::setAutoCheckUpdates,
          )
          SettingsSwitchRow(
            title = "接收预览/测试版 (Pre-release)",
            subtitle = "包含 debug / alpha / beta 版本更新",
            checked = prefs.includePrereleaseUpdates,
            onCheckedChange = viewModel::setIncludePrereleaseUpdates,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text("GitHub Token（可选）", style = MaterialTheme.typography.bodyLarge)
              Text(
                text = if (prefs.githubUpdateToken.isNotBlank()) "已配置（使用 API 通道）" else "未配置（公开仓库默认免 Token 直连）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            OutlinedButton(onClick = { showTokenDialog = true }) {
              Text(if (prefs.githubUpdateToken.isNotBlank()) "修改" else "配置")
            }
          }
        }
      }

      item(key = "about") {
        Text(
          text = "LANreader v${BuildConfig.VERSION_NAME} · 纯净在线 LANraragi 客户端",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )
      }
    }
  }

  if (showTokenDialog) {
    GithubTokenDialog(
      initialToken = prefs.githubUpdateToken,
      onSave = { token ->
        viewModel.setGithubUpdateToken(token)
        showTokenDialog = false
      },
      onDismiss = { showTokenDialog = false },
    )
  }

  if (showEditorDialog) {
    ServerEditorDialog(
      initial = editingServer,
      isTesting = isTesting,
      testResult = testResult,
      onTest = viewModel::testServerConnection,
      onSave = { profile ->
        viewModel.saveServer(profile, setActive = true)
        showEditorDialog = false
      },
      onDismiss = { showEditorDialog = false },
    )
  }
}

@Composable
private fun SettingsCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String? = null,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) },
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun ServerEditorDialog(
  initial: ServerProfile?,
  isTesting: Boolean,
  testResult: Result<ServerInfo>?,
  onTest: (ServerProfile) -> Unit,
  onSave: (ServerProfile) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name ?: "我的 NAS") }
  var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "http://") }
  var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
  val headers = remember {
    mutableStateListOf<CustomHeader>().apply {
      addAll(initial?.customHeaders.orEmpty())
    }
  }

  fun buildProfile() = ServerProfile(
    id = initial?.id.orEmpty(),
    name = name.trim().ifBlank { "LANraragi" },
    baseUrl = baseUrl.trim(),
    apiKey = apiKey.trim(),
    customHeaders = headers.filter { it.name.isNotBlank() },
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
    title = { Text(if (initial == null) "添加服务器" else "编辑服务器") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("名称（如 内网 / 公网）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = baseUrl,
          onValueChange = { baseUrl = it },
          label = { Text("服务器地址（支持子路径）") },
          placeholder = { Text("http://lanraragi.local:3000") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = apiKey,
          onValueChange = { apiKey = it },
          label = { Text("API Key（可选，同步收藏/No-Fun 必填）") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth(),
        )

        // Custom headers
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("自定义 HTTP Header（反代/CF Access）", style = MaterialTheme.typography.labelMedium)
          TextButton(onClick = { headers.add(CustomHeader("", "")) }) {
            Text("+ 添加")
          }
        }
        headers.forEachIndexed { idx, header ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = header.name,
              onValueChange = { headers[idx] = header.copy(name = it) },
              placeholder = { Text("Header 名") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = header.value,
              onValueChange = { headers[idx] = header.copy(value = it) },
              placeholder = { Text("值") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { headers.removeAt(idx) }) {
              Icon(Icons.Rounded.Delete, contentDescription = "移除")
            }
          }
        }

        // Test connection button & feedback
        OutlinedButton(
          onClick = { onTest(buildProfile()) },
          enabled = baseUrl.isNotBlank() && !isTesting,
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (isTesting) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("正在连接…")
          } else {
            Text("测试连接")
          }
        }

        testResult?.let { res ->
          res.fold(
            onSuccess = { info ->
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                  text = "连接成功：${info.name} (v${info.version})",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            },
            onFailure = { err ->
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Text(
                  text = err.message ?: "连接失败",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }
            },
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(buildProfile()) },
        enabled = baseUrl.isNotBlank(),
      ) {
        Text("保存")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}

@Composable
private fun GithubTokenDialog(
  initialToken: String,
  onSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var token by remember { mutableStateOf(initialToken) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("配置 GitHub Token") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "当 ywhdr/LANreader 为 Private 私有仓库时，需要填入具只读 Contents 权限的 Fine-grained PAT（或经典 repo Token）才能拉取 Release 与下载 APK；仓库公开后可留空。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = token,
          onValueChange = { token = it },
          label = { Text("Personal Access Token") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSave(token) }) {
        Text("保存")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}
