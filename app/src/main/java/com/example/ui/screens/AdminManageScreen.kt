package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ProfileEntity
import com.example.data.local.SchoolEntity
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.SyncStatusBanner
import com.example.ui.viewmodel.EduSyncUiState

@Composable
fun AdminManageScreen(
  uiState: EduSyncUiState,
  onSyncNow: () -> Unit,
  onOpenConflicts: () -> Unit,
  onSaveSchool: (String?, String, String?, String?, String?, Int) -> Unit,
  onSaveClass: (String?, String, String, String, String, String?, Int) -> Unit,
  onUpdateUserRole: (ProfileEntity, UserRole, String?) -> Unit,
  onDeleteRecord: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) } // 0=Sekolah, 1=Kelas, 2=Pengguna, 3=Antrean
  var showSchoolDialog by remember { mutableStateOf(false) }
  var editingSchool by remember { mutableStateOf<SchoolEntity?>(null) }
  var showClassDialog by remember { mutableStateOf(false) }
  var editingProfileRole by remember { mutableStateOf<ProfileEntity?>(null) }

  val isAdmin = uiState.currentRole.isAdminTier()

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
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
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          val tabs = listOf("Sekolah", "Kelas", "Pengguna", "Antrean")
          tabs.forEachIndexed { idx, label ->
            SegmentedButton(
              selected = selectedTab == idx,
              onClick = { selectedTab = idx },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
              modifier = Modifier.testTag("manage_tab_$idx"),
            ) {
              Text(label, maxLines = 1)
            }
          }
        }
      }

      when (selectedTab) {
        0 -> {
          if (uiState.schools.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.Rounded.AccountBalance,
                title = "Belum Ada Data Sekolah",
                subtitle = "Super Admin atau Admin dapat menambahkan sekolah untuk memulai kelas dan materi.",
              )
            }
          } else {
            items(uiState.schools, key = { it.id }) { school ->
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(school.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (!school.npsn.isNullOrBlank()) {
                      Text("NPSN: ${school.npsn}", style = MaterialTheme.typography.labelMedium)
                    }
                    if (!school.address.isNullOrBlank()) {
                      Text(
                        school.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  if (isAdmin) {
                    Row {
                      IconButton(
                        onClick = {
                          editingSchool = school
                          showSchoolDialog = true
                        },
                      ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Sekolah")
                      }
                      if (uiState.currentRole.isSuperAdmin()) {
                        IconButton(onClick = { onDeleteRecord("schools", school.id) }) {
                          Icon(Icons.Rounded.Delete, contentDescription = "Hapus Sekolah")
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          if (uiState.classes.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.Rounded.Class,
                title = "Belum Ada Kelas",
                subtitle = "Buat kelas di bawah sekolah agar guru dan siswa dapat terhubung.",
              )
            }
          } else {
            items(uiState.classes, key = { it.id }) { cls ->
              val schoolName = uiState.schools.firstOrNull { it.id == cls.schoolId }?.name ?: "Sekolah"
              val teacherName = uiState.profiles.firstOrNull { it.id == cls.teacherId }?.fullName ?: "Belum ditetapkan"
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(cls.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                      "$schoolName • Tingkat ${cls.gradeLevel} • ${cls.academicYear}",
                      style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                      "Wali / Guru: $teacherName",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isAdmin) {
                    IconButton(onClick = { onDeleteRecord("classes", cls.id) }) {
                      Icon(Icons.Rounded.Delete, contentDescription = "Hapus Kelas")
                    }
                  }
                }
              }
            }
          }
        }

        2 -> {
          if (uiState.profiles.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.Rounded.ManageAccounts,
                title = "Daftar Pengguna Kosong",
                subtitle = "Pengguna yang mendaftar akan tampil di sini sesuai hak akses RLS Anda.",
              )
            }
          } else {
            items(uiState.profiles, key = { it.id }) { profile ->
              val role = UserRole.fromDb(profile.role)
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    RoleBadge(role = role)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(profile.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                      profile.email,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isAdmin && (uiState.currentRole.isSuperAdmin() || role != UserRole.SUPER_ADMIN)) {
                    OutlinedButton(onClick = { editingProfileRole = profile }) {
                      Text("Ubah Role")
                    }
                  }
                }
              }
            }
          }
        }

        3 -> {
          if (uiState.pendingQueue.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.Rounded.Sync,
                title = "Antrean Sinkronisasi Bersih",
                subtitle = "Semua perubahan lokal sudah tersimpan ke PostgreSQL Supabase.",
              )
            }
          } else {
            items(uiState.pendingQueue, key = { it.queueId }) { op ->
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      "${op.operation} • ${op.entityType}",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                    )
                    Surface(
                      color = MaterialTheme.colorScheme.secondaryContainer,
                      shape = RoundedCornerShape(8.dp),
                    ) {
                      Text(
                        "${op.status} (Retry ${op.retryCount})",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      )
                    }
                  }
                  if (!op.lastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      op.lastError,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (isAdmin && selectedTab in listOf(0, 1)) {
      FloatingActionButton(
        onClick = {
          if (selectedTab == 0) {
            editingSchool = null
            showSchoolDialog = true
          } else {
            showClassDialog = true
          }
        },
        modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).testTag("manage_add_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = "Tambah Data")
      }
    }
  }

  if (showSchoolDialog) {
    SchoolFormDialog(
      initial = editingSchool,
      onDismiss = { showSchoolDialog = false },
      onSave = { name, npsn, address, phone ->
        onSaveSchool(editingSchool?.id, name, npsn, address, phone, editingSchool?.version ?: 1)
        showSchoolDialog = false
      },
    )
  }

  if (showClassDialog) {
    ClassFormDialog(
      schools = uiState.schools,
      teachers = uiState.profiles.filter { UserRole.fromDb(it.role) == UserRole.GURU },
      onDismiss = { showClassDialog = false },
      onSave = { schoolId, name, gradeLevel, academicYear, teacherId ->
        onSaveClass(null, schoolId, name, gradeLevel, academicYear, teacherId, 1)
        showClassDialog = false
      },
    )
  }

  editingProfileRole?.let { target ->
    RoleAssignmentDialog(
      profile = target,
      schools = uiState.schools,
      allowSuperAdmin = uiState.currentRole.isSuperAdmin(),
      onDismiss = { editingProfileRole = null },
      onSave = { role, schoolId ->
        onUpdateUserRole(target, role, schoolId)
        editingProfileRole = null
      },
    )
  }
}

@Composable
private fun SchoolFormDialog(
  initial: SchoolEntity?,
  onDismiss: () -> Unit,
  onSave: (String, String?, String?, String?) -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var npsn by remember { mutableStateOf(initial?.npsn.orEmpty()) }
  var address by remember { mutableStateOf(initial?.address.orEmpty()) }
  var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Tambah Sekolah" else "Edit Sekolah") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Sekolah") })
        OutlinedTextField(value = npsn, onValueChange = { npsn = it }, label = { Text("NPSN") })
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat") })
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Telepon") })
      }
    },
    confirmButton = {
      Button(onClick = { onSave(name, npsn, address, phone) }, enabled = name.isNotBlank()) {
        Text("Simpan")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassFormDialog(
  schools: List<SchoolEntity>,
  teachers: List<ProfileEntity>,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String?) -> Unit,
) {
  var selectedSchool by remember { mutableStateOf(schools.firstOrNull()) }
  var selectedTeacher by remember { mutableStateOf(teachers.firstOrNull()) }
  var schoolExpanded by remember { mutableStateOf(false) }
  var teacherExpanded by remember { mutableStateOf(false) }
  var name by remember { mutableStateOf("") }
  var gradeLevel by remember { mutableStateOf("VII") }
  var academicYear by remember { mutableStateOf("2026/2027") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tambah Kelas Baru") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (schools.isNotEmpty()) {
          ExposedDropdownMenuBox(
            expanded = schoolExpanded,
            onExpandedChange = { schoolExpanded = !schoolExpanded },
          ) {
            OutlinedTextField(
              value = selectedSchool?.name ?: "Pilih Sekolah",
              onValueChange = {},
              readOnly = true,
              label = { Text("Sekolah") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = schoolExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(
              expanded = schoolExpanded,
              onDismissRequest = { schoolExpanded = false },
            ) {
              schools.forEach { s ->
                DropdownMenuItem(
                  text = { Text(s.name) },
                  onClick = {
                    selectedSchool = s
                    schoolExpanded = false
                  },
                )
              }
            }
          }
        } else {
          Text(
            text = "Belum ada Sekolah. Tambahkan Sekolah terlebih dahulu.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
        if (teachers.isNotEmpty()) {
          ExposedDropdownMenuBox(
            expanded = teacherExpanded,
            onExpandedChange = { teacherExpanded = !teacherExpanded },
          ) {
            OutlinedTextField(
              value = selectedTeacher?.fullName ?: "Pilih Wali / Guru",
              onValueChange = {},
              readOnly = true,
              label = { Text("Wali / Guru (Opsional)") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = teacherExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(
              expanded = teacherExpanded,
              onDismissRequest = { teacherExpanded = false },
            ) {
              teachers.forEach { t ->
                DropdownMenuItem(
                  text = { Text(t.fullName) },
                  onClick = {
                    selectedTeacher = t
                    teacherExpanded = false
                  },
                )
              }
            }
          }
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Kelas") })
        OutlinedTextField(value = gradeLevel, onValueChange = { gradeLevel = it }, label = { Text("Tingkat") })
        OutlinedTextField(value = academicYear, onValueChange = { academicYear = it }, label = { Text("Tahun Ajaran") })
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val s = selectedSchool ?: return@Button
          onSave(s.id, name, gradeLevel, academicYear, selectedTeacher?.id)
        },
        enabled = name.isNotBlank() && selectedSchool != null,
      ) {
        Text("Simpan")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoleAssignmentDialog(
  profile: ProfileEntity,
  schools: List<SchoolEntity>,
  allowSuperAdmin: Boolean,
  onDismiss: () -> Unit,
  onSave: (UserRole, String?) -> Unit,
) {
  val availableRoles =
    if (allowSuperAdmin) UserRole.entries
    else listOf(UserRole.ADMIN, UserRole.GURU, UserRole.SISWA)

  var selectedRole by remember { mutableStateOf(UserRole.fromDb(profile.role)) }
  var selectedSchool by remember {
    mutableStateOf(schools.firstOrNull { it.id == profile.schoolId } ?: schools.firstOrNull())
  }
  var roleExpanded by remember { mutableStateOf(false) }
  var schoolExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Atur Role: ${profile.fullName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExposedDropdownMenuBox(
          expanded = roleExpanded,
          onExpandedChange = { roleExpanded = !roleExpanded },
        ) {
          OutlinedTextField(
            value = selectedRole.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Tingkat Role") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = roleExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
            availableRoles.forEach { role ->
              DropdownMenuItem(
                text = { Text(role.label) },
                onClick = {
                  selectedRole = role
                  roleExpanded = false
                },
              )
            }
          }
        }
        if (schools.isNotEmpty()) {
          ExposedDropdownMenuBox(
            expanded = schoolExpanded,
            onExpandedChange = { schoolExpanded = !schoolExpanded },
          ) {
            OutlinedTextField(
              value = selectedSchool?.name ?: "Belum ditetapkan",
              onValueChange = {},
              readOnly = true,
              label = { Text("Sekolah") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = schoolExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = schoolExpanded, onDismissRequest = { schoolExpanded = false }) {
              schools.forEach { s ->
                DropdownMenuItem(
                  text = { Text(s.name) },
                  onClick = {
                    selectedSchool = s
                    schoolExpanded = false
                  },
                )
              }
            }
          }
        }
        Text(
          text = "Perubahan role divalidasi oleh PostgreSQL trigger & RLS di Supabase.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSave(selectedRole, selectedSchool?.id) }) { Text("Simpan Role") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}
