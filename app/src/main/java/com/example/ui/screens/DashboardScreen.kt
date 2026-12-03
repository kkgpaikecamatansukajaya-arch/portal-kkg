package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.SyncStatusBanner
import com.example.ui.viewmodel.EduSyncUiState

@Composable
fun DashboardScreen(
  uiState: EduSyncUiState,
  onSyncNow: () -> Unit,
  onTestConnection: () -> Unit,
  onOpenConflicts: () -> Unit,
  onSignOut: () -> Unit,
  onNavigateToLearning: () -> Unit,
  onNavigateToManage: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val gradedCount = uiState.submissions.count { it.score != null }
  val avgScore =
    uiState.submissions.mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.average()

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        SyncStatusBanner(
          isConfigured = uiState.isSupabaseConfigured,
          isOnline = uiState.isOnline,
          isSyncing = uiState.isSyncing,
          realtimeState = uiState.realtimeState,
          pendingCount = uiState.pendingCount,
          conflictCount = uiState.conflicts.size,
          syncError = uiState.syncError,
          onSyncNow = onSyncNow,
          onOpenConflicts = onOpenConflicts,
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onTestConnection,
            enabled = !uiState.isTestingConnection,
            modifier = Modifier.fillMaxWidth().testTag("dashboard_test_connection_button"),
          ) {
            Text(
              if (uiState.isTestingConnection) "Menguji Koneksi Supabase…" else "Tes Koneksi Database Supabase"
            )
          }
          if (!uiState.connectionTestMessage.isNullOrBlank()) {
            Surface(
              color =
                if (uiState.connectionTestIsError) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = uiState.connectionTestMessage,
                color =
                  if (uiState.connectionTestIsError) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(24.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
            Image(
              painter = painterResource(id = R.drawable.img_hero_academy_cloud),
              contentDescription = "Header Sekolah",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .background(
                    Brush.horizontalGradient(
                      listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                      )
                    )
                  )
            )
            Row(
              modifier = Modifier.fillMaxSize().padding(18.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RoleBadge(role = uiState.currentRole)
                Text(
                  text = uiState.currentProfile?.fullName ?: "Pengguna EduSync",
                  style = MaterialTheme.typography.headlineSmall,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                  text = uiState.currentProfile?.email ?: "",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
              }
              IconButton(
                onClick = onSignOut,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("logout_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Logout,
                  contentDescription = "Keluar Akun",
                  tint = MaterialTheme.colorScheme.onPrimary,
                )
              }
            }
          }
        }
      }

      item {
        Text(
          text = "Ringkasan Akademik",
          style = MaterialTheme.typography.titleLarge,
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(
              title = "Sekolah",
              value = uiState.schools.size.toString(),
              icon = Icons.Rounded.AccountBalance,
              onClick = onNavigateToManage,
              modifier = Modifier.weight(1f).testTag("stat_schools_card"),
            )
            StatCard(
              title = "Kelas",
              value = uiState.classes.size.toString(),
              icon = Icons.Rounded.Class,
              onClick = onNavigateToManage,
              modifier = Modifier.weight(1f).testTag("stat_classes_card"),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(
              title = "Materi",
              value = uiState.materials.size.toString(),
              icon = Icons.AutoMirrored.Rounded.MenuBook,
              onClick = onNavigateToLearning,
              modifier = Modifier.weight(1f).testTag("stat_materials_card"),
            )
            StatCard(
              title = "Tugas",
              value = uiState.assignments.size.toString(),
              icon = Icons.AutoMirrored.Rounded.Assignment,
              onClick = onNavigateToLearning,
              modifier = Modifier.weight(1f).testTag("stat_assignments_card"),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(
              title = "Nilai ($gradedCount)",
              value = avgScore?.let { String.format("%.1f", it) } ?: "-",
              icon = Icons.Rounded.Grade,
              onClick = onNavigateToLearning,
              modifier = Modifier.weight(1f).testTag("stat_grades_card"),
            )
            StatCard(
              title = "Dokumen",
              value = uiState.documents.size.toString(),
              icon = Icons.Rounded.Description,
              onClick = onNavigateToLearning,
              modifier = Modifier.weight(1f).testTag("stat_documents_card"),
            )
          }
        }
      }

      item {
        RoleCapabilityCard(role = uiState.currentRole)
      }

      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(text = "Aktivitas Terbaru", style = MaterialTheme.typography.titleLarge)
        }
      }

      if (uiState.auditLogs.isEmpty()) {
        item {
          EmptyStateCard(
            icon = Icons.Rounded.History,
            title = "Belum Ada Aktivitas Tercatat",
            subtitle =
              "Setiap perubahan sekolah, kelas, materi, tugas, nilai, dan dokumen tercatat otomatis di Supabase Audit Log.",
          )
        }
      } else {
        items(uiState.auditLogs.take(10), key = { it.id }) { log ->
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${log.action} • ${log.tableName}",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = "${log.actorEmail ?: "Sistem"} (${log.actorRole ?: "-"})",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = log.createdAt?.take(16)?.replace("T", " ") ?: "",
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatCard(
  title: String,
  value: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = RoundedCornerShape(18.dp),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = value,
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      Box(
        modifier =
          Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
    }
  }
}

@Composable
private fun RoleCapabilityCard(role: UserRole) {
  val description =
    when (role) {
      UserRole.SUPER_ADMIN ->
        "Akses penuh seluruh sekolah, kelas, pengguna, pengaturan role, materi, tugas, nilai, dokumen, dan audit log."
      UserRole.ADMIN ->
        "Mengelola sekolah binaan, kelas, akun guru/siswa, dokumen, serta memantau seluruh aktivitas pembelajaran."
      UserRole.GURU ->
        "Membuat & memperbarui materi, tugas, dokumen kelas, serta memberikan nilai dan umpan balik ke siswa."
      UserRole.SISWA ->
        "Mengakses materi & dokumen kelas secara realtime atau offline, mengumpulkan tugas, dan melihat nilai."
    }

  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Rounded.Security,
        contentDescription = "Hak Akses",
        tint = MaterialTheme.colorScheme.onTertiaryContainer,
      )
      Column {
        Text(
          text = "Hak Akses Aktif: ${role.label}",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
      }
    }
  }
}
