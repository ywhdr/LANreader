package com.ywhdr.lanreader.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ywhdr.lanreader.BuildConfig
import com.ywhdr.lanreader.core.update.AppReleaseInfo
import com.ywhdr.lanreader.core.update.AppUpdateManager
import com.ywhdr.lanreader.core.update.UpdateState
import java.io.File

@Composable
fun AppUpdateDialog(
  state: UpdateState,
  onDownload: (AppReleaseInfo) -> Unit,
  onCancelDownload: () -> Unit,
  onInstall: (AppReleaseInfo, File) -> Unit,
  onOpenInstallPermission: () -> Unit,
  onDismiss: () -> Unit,
) {
  when (state) {
    is UpdateState.Available -> {
      val rel = state.release
      AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("发现新版本 ${rel.tagName}") },
        text = {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 280.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "当前版本：v${BuildConfig.VERSION_NAME}  →  目标版本：${rel.tagName}",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            if (rel.assetSizeBytes > 0) {
              Text(
                text = "安装包：${rel.assetName}（${AppUpdateManager.formatBytes(rel.assetSizeBytes)}）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (rel.releaseNotes.isNotBlank()) {
              Spacer(Modifier.height(2.dp))
              Text("更新说明：", style = MaterialTheme.typography.labelMedium)
              Text(rel.releaseNotes, style = MaterialTheme.typography.bodySmall)
            }
          }
        },
        confirmButton = {
          Button(onClick = { onDownload(rel) }) {
            Text("下载并安装")
          }
        },
        dismissButton = {
          TextButton(onClick = onDismiss) { Text("稍后") }
        },
      )
    }

    is UpdateState.Downloading -> {
      val percent = (state.progress * 100).toInt()
      AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("正在下载 ${state.release.tagName}") },
        text = {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (state.totalBytes > 0L) {
              LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "${AppUpdateManager.formatBytes(state.bytesDownloaded)} / ${AppUpdateManager.formatBytes(state.totalBytes)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "$percent%",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            } else {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              Text(
                text = "已下载 ${AppUpdateManager.formatBytes(state.bytesDownloaded)}…",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        },
        confirmButton = {},
        dismissButton = {
          TextButton(onClick = onCancelDownload) { Text("取消下载") }
        },
      )
    }

    is UpdateState.PermissionRequired -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("需要授予安装权限") },
        text = {
          Text(
            "安装包已下载完成。请先在系统设置中开启「允许来自此来源的应用安装」，返回后点击「立即安装」即可升级到 ${state.release.tagName}。",
            style = MaterialTheme.typography.bodyMedium,
          )
        },
        confirmButton = {
          Button(onClick = onOpenInstallPermission) {
            Text("前往授权")
          }
        },
        dismissButton = {
          TextButton(onClick = { onInstall(state.release, state.apkFile) }) {
            Text("我已授权，立即安装")
          }
        },
      )
    }

    is UpdateState.ReadyToInstall -> {
      AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text("安装包已就绪") },
        text = {
          Text(
            "${state.release.assetName} 已下载完成。如果系统安装界面未自动弹出，请点击下方按钮重新拉起安装。",
            style = MaterialTheme.typography.bodyMedium,
          )
        },
        confirmButton = {
          Button(onClick = { onInstall(state.release, state.apkFile) }) {
            Text("立即安装")
          }
        },
        dismissButton = {
          TextButton(onClick = onDismiss) { Text("关闭") }
        },
      )
    }

    else -> Unit
  }
}
