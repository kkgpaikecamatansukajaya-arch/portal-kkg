package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.SyncConflictEntity
import com.example.data.model.UserRole
import com.example.data.repository.RealtimeConnectionState
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun SyncStatusBanner(
  isConfigured: Boolean,
  isOnline: Boolean,
  isSyncing: Boolean,
  realtimeState: RealtimeConnectionState,
  pendingCount: Int,
  conflictCount: Int,
  syncError: String?,
  onSyncNow: () -> Unit,
  onOpenConflicts: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor by
    animateColorAsState(
      targetValue =
        when {
          !isConfigured -> MaterialTheme.colorScheme.secondaryContainer
          conflictCount > 0 -> MaterialTheme.colorScheme.errorContainer
          !isOnline -> MaterialTheme.colorScheme.surfaceVariant
          isSyncing -> MaterialTheme.colorScheme.tertiaryContainer
          realtimeState == RealtimeConnectionState.CONNECTED ->
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
          else -> MaterialTheme.colorScheme.surfaceVariant
        },
      label = "syncBannerColor",
    )

  val dotColor =
    when {
      !isConfigured -> StatusWarning
      conflictCount > 0 -> StatusError
      !isOnline -> StatusWarning
      isSyncing -> StatusInfo
      realtimeState == RealtimeConnectionState.CONNECTED -> StatusSuccess
      else -> StatusInfo
    }

  val labelText =
    when {
      !isConfigured -> "Kunci Supabase belum disetel (SUPABASE_PUBLISHABLE_KEY)"
      conflictCount > 0 -> "$conflictCount konflik sinkronisasi perlu dipilih"
      !isOnline -> "Offline • $pendingCount perubahan di antrean lokal"
      isSyncing -> "Menyinkronkan data & antrean…"
      pendingCount > 0 -> "Online • $pendingCount perubahan siap dikirim"
      realtimeState == RealtimeConnectionState.CONNECTED -> "Terhubung Realtime • Multi-Device Aktif"
      else -> "Online • Realtime bersiap"
    }

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.fillMaxWidth().testTag("sync_status_banner"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
          Spacer(modifier = Modifier.width(10.dp))
          Icon(
            imageVector =
              when {
                !isOnline -> Icons.Rounded.CloudOff
                isSyncing -> Icons.Rounded.CloudSync
                conflictCount > 0 -> Icons.Rounded.WarningAmber
                else -> Icons.Rounded.CloudDone
              },
            contentDescription = labelText,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = labelText,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
        if (conflictCount > 0) {
          OutlinedButton(
            onClick = onOpenConflicts,
            modifier = Modifier.testTag("resolve_conflict_button"),
          ) {
            Text("Selesaikan")
          }
        } else {
          IconButton(
            onClick = onSyncNow,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("sync_now_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Sinkronkan Sekarang",
            )
          }
        }
      }
      if (!syncError.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = syncError,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
fun RoleBadge(role: UserRole, modifier: Modifier = Modifier) {
  val (bg, fg) =
    when (role) {
      UserRole.SUPER_ADMIN ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
      UserRole.ADMIN ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
      UserRole.GURU ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
      UserRole.SISWA ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(color = bg, shape = RoundedCornerShape(999.dp), modifier = modifier) {
    Text(
      text = role.label,
      color = fg,
      style = MaterialTheme.typography.labelMedium,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@Composable
fun EmptyStateCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = RoundedCornerShape(20.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth().padding(28.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(44.dp),
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun SyncConflictDialog(
  conflicts: List<SyncConflictEntity>,
  onKeepServer: (SyncConflictEntity) -> Unit,
  onKeepLocal: (SyncConflictEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val current = conflicts.firstOrNull() ?: return
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        Icons.Rounded.WarningAmber,
        contentDescription = "Konflik Data",
        tint = StatusWarning,
      )
    },
    title = { Text("Konflik Data Multi-Perangkat") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = current.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Data ini diubah oleh perangkat lain saat Anda offline. Pilih versi yang ingin dipertahankan:",
          style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text("Perubahan Lokal Anda", style = MaterialTheme.typography.labelLarge)
            Text(current.localSummary, style = MaterialTheme.typography.bodyMedium)
          }
        }
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text("Data Terbaru di Server", style = MaterialTheme.typography.labelLarge)
            Text(current.serverSummary, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onKeepServer(current) },
        modifier = Modifier.testTag("conflict_keep_server_btn"),
      ) {
        Text("Pakai Versi Server")
      }
    },
    dismissButton = {
      OutlinedButton(
        onClick = { onKeepLocal(current) },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB45309)),
        modifier = Modifier.testTag("conflict_keep_local_btn"),
      ) {
        Text("Timpa dengan Lokal")
      }
    },
  )
}
