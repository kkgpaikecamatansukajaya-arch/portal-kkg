package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AssignmentEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.MaterialEntity
import com.example.data.local.SchoolClassEntity
import com.example.data.local.SubmissionEntity
import com.example.data.model.SyncState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SyncStatusBanner
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.EduSyncUiState

@Composable
fun LearningScreen(
  uiState: EduSyncUiState,
  onSyncNow: () -> Unit,
  onOpenConflicts: () -> Unit,
  onSaveMaterial: (String?, String, String, String, String, String, String, Int) -> Unit,
  onSaveAssignment: (String?, String, String, String, String, String, String?, Int, Int) -> Unit,
  onSubmitAssignment: (String?, String, String, Int) -> Unit,
  onGradeSubmission: (SubmissionEntity, Double, String) -> Unit,
  onUploadDocument: (String, String?, String, String, String, String, String?, ByteArray?) -> Unit,
  onDeleteRecord: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) } // 0=Materi, 1=Tugas, 2=Nilai, 3=Dokumen
  var searchQuery by remember { mutableStateOf("") }

  var showMaterialDialog by remember { mutableStateOf(false) }
  var editingMaterial by remember { mutableStateOf<MaterialEntity?>(null) }

  var showAssignmentDialog by remember { mutableStateOf(false) }
  var editingAssignment by remember { mutableStateOf<AssignmentEntity?>(null) }

  var submittingAssignment by remember { mutableStateOf<AssignmentEntity?>(null) }
  var gradingSubmission by remember { mutableStateOf<SubmissionEntity?>(null) }
  var showDocumentDialog by remember { mutableStateOf(false) }

  val context = LocalContext.current
  val canManage = uiState.currentRole.canManageContent()
  val canGrade = uiState.currentRole.canGrade()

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
          val tabs = listOf("Materi", "Tugas", "Nilai", "Dokumen")
          tabs.forEachIndexed { idx, label ->
            SegmentedButton(
              selected = selectedTab == idx,
              onClick = { selectedTab = idx },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
              modifier = Modifier.testTag("learning_tab_$idx"),
            ) {
              Text(label, maxLines = 1)
            }
          }
        }
      }

      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Cari judul atau mata pelajaran…") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Cari") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("learning_search_input"),
        )
      }

      when (selectedTab) {
        0 -> {
          val filtered =
            uiState.materials.filter {
              searchQuery.isBlank() ||
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.subject.contains(searchQuery, ignoreCase = true)
            }
          if (filtered.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                title = "Belum Ada Materi",
                subtitle = "Materi pembelajaran yang dibuat guru/admin akan tersinkronisasi realtime di sini.",
              )
            }
          } else {
            items(filtered, key = { it.id }) { mat ->
              val className = uiState.classes.firstOrNull { it.id == mat.classId }?.name ?: "Kelas"
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      TagChip(mat.subject)
                      TagChip(className)
                      if (mat.syncState != SyncState.SYNCED.name) {
                        SyncPill(mat.syncState)
                      }
                    }
                    if (canManage) {
                      Row {
                        IconButton(
                          onClick = {
                            editingMaterial = mat
                            showMaterialDialog = true
                          },
                          modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                          Icon(Icons.Rounded.Edit, contentDescription = "Edit Materi")
                        }
                        IconButton(
                          onClick = { onDeleteRecord("materials", mat.id) },
                          modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                          Icon(Icons.Rounded.Delete, contentDescription = "Hapus Materi")
                        }
                      }
                    }
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(mat.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                  if (mat.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      mat.description,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (mat.contentBody.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(mat.contentBody, style = MaterialTheme.typography.bodyLarge)
                  }
                }
              }
            }
          }
        }

        1 -> {
          val filtered =
            uiState.assignments.filter {
              searchQuery.isBlank() ||
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.subject.contains(searchQuery, ignoreCase = true)
            }
          if (filtered.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.Assignment,
                title = "Belum Ada Tugas",
                subtitle = "Tugas dari guru akan muncul di sini dan dapat dikumpulkan bahkan saat offline.",
              )
            }
          } else {
            items(filtered, key = { it.id }) { task ->
              val className = uiState.classes.firstOrNull { it.id == task.classId }?.name ?: "Kelas"
              val mySub =
                uiState.submissions.firstOrNull {
                  it.assignmentId == task.id && it.studentId == uiState.currentProfile?.id
                }
              val taskSubCount = uiState.submissions.count { it.assignmentId == task.id }
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      TagChip(task.subject)
                      TagChip(className)
                      if (task.syncState != SyncState.SYNCED.name) {
                        SyncPill(task.syncState)
                      }
                    }
                    if (canManage) {
                      Row {
                        IconButton(
                          onClick = {
                            editingAssignment = task
                            showAssignmentDialog = true
                          },
                        ) {
                          Icon(Icons.Rounded.Edit, contentDescription = "Edit Tugas")
                        }
                        IconButton(onClick = { onDeleteRecord("assignments", task.id) }) {
                          Icon(Icons.Rounded.Delete, contentDescription = "Hapus Tugas")
                        }
                      }
                    }
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(task.instructions, style = MaterialTheme.typography.bodyMedium)
                  Spacer(modifier = Modifier.height(10.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text =
                        if (canGrade) "$taskSubCount pengumpulan • Maks ${task.maxScore}"
                        else if (mySub?.score != null) "Nilai Anda: ${mySub.score}/${task.maxScore}"
                        else if (mySub != null) "Sudah Dikumpulkan"
                        else "Belum Dikumpulkan",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Button(
                      onClick = { submittingAssignment = task },
                      modifier = Modifier.testTag("submit_assignment_${task.id}"),
                    ) {
                      Text(if (mySub == null) "Kumpulkan" else "Perbarui Jawaban")
                    }
                  }
                }
              }
            }
          }
        }

        2 -> {
          val filtered =
            uiState.submissions.filter { sub ->
              val task = uiState.assignments.firstOrNull { it.id == sub.assignmentId }
              val student = uiState.profiles.firstOrNull { it.id == sub.studentId }
              searchQuery.isBlank() ||
                (task?.title?.contains(searchQuery, ignoreCase = true) == true) ||
                (student?.fullName?.contains(searchQuery, ignoreCase = true) == true)
            }
          if (filtered.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.Rounded.Grade,
                title = "Belum Ada Nilai / Pengumpulan",
                subtitle = "Pengumpulan tugas siswa dan penilaian guru tersimpan dan terhubung langsung.",
              )
            }
          } else {
            items(filtered, key = { it.id }) { sub ->
              val task = uiState.assignments.firstOrNull { it.id == sub.assignmentId }
              val student = uiState.profiles.firstOrNull { it.id == sub.studentId }
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = task?.title ?: "Tugas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                      )
                      Text(
                        text = student?.fullName ?: student?.email ?: "Siswa",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Surface(
                      color =
                        if (sub.score != null) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                      shape = RoundedCornerShape(12.dp),
                    ) {
                      Text(
                        text = sub.score?.let { "Nilai: $it" } ?: "Menunggu Nilai",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                      )
                    }
                  }
                  if (sub.answerText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Jawaban: ${sub.answerText}", style = MaterialTheme.typography.bodyMedium)
                  }
                  if (!sub.feedback.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      "Catatan Guru: ${sub.feedback}",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  if (canGrade) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                      OutlinedButton(
                        onClick = { gradingSubmission = sub },
                        modifier = Modifier.testTag("grade_submission_${sub.id}"),
                      ) {
                        Text(if (sub.score == null) "Beri Nilai" else "Ubah Nilai")
                      }
                    }
                  }
                }
              }
            }
          }
        }

        3 -> {
          val filtered =
            uiState.documents.filter {
              searchQuery.isBlank() ||
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
            }
          if (filtered.isEmpty()) {
            item {
              EmptyStateCard(
                icon = Icons.Rounded.Description,
                title = "Belum Ada Dokumen",
                subtitle = "Unggah silabus, RPP, administrasi sekolah, atau lampiran ke Supabase Storage.",
              )
            }
          } else {
            items(filtered, key = { it.id }) { doc ->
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      TagChip(doc.category.uppercase())
                      TagChip(doc.visibility)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(doc.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                      text = "${doc.fileSizeBytes / 1024} KB • ${doc.filePath.substringAfterLast('/')}",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Row {
                    if (!doc.fileUrl.isNullOrBlank()) {
                      IconButton(
                        onClick = {
                          runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(doc.fileUrl)))
                          }
                        },
                      ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Buka Dokumen")
                      }
                    }
                    if (canManage) {
                      IconButton(onClick = { onDeleteRecord("documents", doc.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Dokumen")
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    if (canManage && selectedTab in listOf(0, 1, 3)) {
      FloatingActionButton(
        onClick = {
          when (selectedTab) {
            0 -> {
              editingMaterial = null
              showMaterialDialog = true
            }
            1 -> {
              editingAssignment = null
              showAssignmentDialog = true
            }
            3 -> showDocumentDialog = true
          }
        },
        modifier =
          Modifier.align(Alignment.BottomEnd).padding(20.dp).testTag("learning_add_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = "Tambah Data")
      }
    }
  }

  if (showMaterialDialog) {
    MaterialFormDialog(
      initial = editingMaterial,
      classes = uiState.classes,
      defaultSchoolId = uiState.currentProfile?.schoolId ?: uiState.schools.firstOrNull()?.id.orEmpty(),
      onDismiss = { showMaterialDialog = false },
      onSave = { schoolId, classId, title, subject, desc, body ->
        onSaveMaterial(
          editingMaterial?.id,
          schoolId,
          classId,
          title,
          subject,
          desc,
          body,
          editingMaterial?.version ?: 1,
        )
        showMaterialDialog = false
      },
    )
  }

  if (showAssignmentDialog) {
    AssignmentFormDialog(
      initial = editingAssignment,
      classes = uiState.classes,
      defaultSchoolId = uiState.currentProfile?.schoolId ?: uiState.schools.firstOrNull()?.id.orEmpty(),
      onDismiss = { showAssignmentDialog = false },
      onSave = { schoolId, classId, title, subject, instructions, dueAt, maxScore ->
        onSaveAssignment(
          editingAssignment?.id,
          schoolId,
          classId,
          title,
          subject,
          instructions,
          dueAt,
          maxScore,
          editingAssignment?.version ?: 1,
        )
        showAssignmentDialog = false
      },
    )
  }

  submittingAssignment?.let { task ->
    val existing =
      uiState.submissions.firstOrNull {
        it.assignmentId == task.id && it.studentId == uiState.currentProfile?.id
      }
    SubmissionDialog(
      taskTitle = task.title,
      initialAnswer = existing?.answerText.orEmpty(),
      onDismiss = { submittingAssignment = null },
      onSubmit = { answer ->
        onSubmitAssignment(existing?.id, task.id, answer, existing?.version ?: 1)
        submittingAssignment = null
      },
    )
  }

  gradingSubmission?.let { sub ->
    GradeSubmissionDialog(
      initialScore = sub.score?.toString().orEmpty(),
      initialFeedback = sub.feedback.orEmpty(),
      onDismiss = { gradingSubmission = null },
      onSave = { score, feedback ->
        onGradeSubmission(sub, score, feedback)
        gradingSubmission = null
      },
    )
  }

  if (showDocumentDialog) {
    DocumentUploadDialog(
      classes = uiState.classes,
      defaultSchoolId = uiState.currentProfile?.schoolId ?: uiState.schools.firstOrNull()?.id.orEmpty(),
      onDismiss = { showDocumentDialog = false },
      onUpload = { schoolId, classId, title, category, visibility, fileName, mimeType, bytes ->
        onUploadDocument(schoolId, classId, title, category, visibility, fileName, mimeType, bytes)
        showDocumentDialog = false
      },
    )
  }
}

@Composable
private fun TagChip(text: String) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(8.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun SyncPill(syncState: String) {
  val color =
    when (syncState) {
      SyncState.PENDING_UPLOAD.name -> StatusWarning
      SyncState.CONFLICT.name -> MaterialTheme.colorScheme.error
      else -> StatusSuccess
    }
  Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
    Text(
      text = if (syncState == SyncState.PENDING_UPLOAD.name) "Antrean Offline" else "Konflik",
      color = color,
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassPickerDropdown(
  classes: List<SchoolClassEntity>,
  selectedClassId: String,
  onSelect: (SchoolClassEntity) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = classes.firstOrNull { it.id == selectedClassId } ?: classes.firstOrNull()

  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
    OutlinedTextField(
      value = selected?.name ?: "Pilih Kelas",
      onValueChange = {},
      readOnly = true,
      label = { Text("Kelas") },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier =
        Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      classes.forEach { cls ->
        DropdownMenuItem(
          text = { Text("${cls.name} (${cls.gradeLevel})") },
          onClick = {
            onSelect(cls)
            expanded = false
          },
        )
      }
    }
  }
}

@Composable
private fun MaterialFormDialog(
  initial: MaterialEntity?,
  classes: List<SchoolClassEntity>,
  defaultSchoolId: String,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String, String) -> Unit,
) {
  var selectedClass by remember {
    mutableStateOf(classes.firstOrNull { it.id == initial?.classId } ?: classes.firstOrNull())
  }
  var title by remember { mutableStateOf(initial?.title.orEmpty()) }
  var subject by remember { mutableStateOf(initial?.subject ?: "PAI") }
  var description by remember { mutableStateOf(initial?.description.orEmpty()) }
  var body by remember { mutableStateOf(initial?.contentBody.orEmpty()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Tambah Materi" else "Edit Materi") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (classes.isNotEmpty()) {
          ClassPickerDropdown(classes, selectedClass?.id.orEmpty()) { selectedClass = it }
        } else {
          Text(
            text = "Belum ada Kelas. Buat Sekolah & Kelas terlebih dahulu di tab Kelola.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Materi") })
        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Mata Pelajaran") })
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Ringkasan") })
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text("Isi Materi") },
          minLines = 3,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cls = selectedClass ?: return@Button
          onSave(cls.schoolId.ifBlank { defaultSchoolId }, cls.id, title, subject, description, body)
        },
        enabled = title.isNotBlank() && selectedClass != null,
      ) {
        Text("Simpan")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@Composable
private fun AssignmentFormDialog(
  initial: AssignmentEntity?,
  classes: List<SchoolClassEntity>,
  defaultSchoolId: String,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String, String?, Int) -> Unit,
) {
  var selectedClass by remember {
    mutableStateOf(classes.firstOrNull { it.id == initial?.classId } ?: classes.firstOrNull())
  }
  var title by remember { mutableStateOf(initial?.title.orEmpty()) }
  var subject by remember { mutableStateOf(initial?.subject ?: "PAI") }
  var instructions by remember { mutableStateOf(initial?.instructions.orEmpty()) }
  var maxScore by remember { mutableStateOf((initial?.maxScore ?: 100).toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Buat Tugas Baru" else "Edit Tugas") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (classes.isNotEmpty()) {
          ClassPickerDropdown(classes, selectedClass?.id.orEmpty()) { selectedClass = it }
        } else {
          Text(
            text = "Belum ada Kelas. Buat Sekolah & Kelas terlebih dahulu di tab Kelola.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Tugas") })
        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Mata Pelajaran") })
        OutlinedTextField(
          value = instructions,
          onValueChange = { instructions = it },
          label = { Text("Instruksi Tugas") },
          minLines = 3,
        )
        OutlinedTextField(
          value = maxScore,
          onValueChange = { maxScore = it.filter(Char::isDigit) },
          label = { Text("Skor Maksimal") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cls = selectedClass ?: return@Button
          onSave(
            cls.schoolId.ifBlank { defaultSchoolId },
            cls.id,
            title,
            subject,
            instructions,
            initial?.dueAt,
            maxScore.toIntOrNull() ?: 100,
          )
        },
        enabled = title.isNotBlank() && selectedClass != null,
      ) {
        Text("Simpan")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@Composable
private fun SubmissionDialog(
  taskTitle: String,
  initialAnswer: String,
  onDismiss: () -> Unit,
  onSubmit: (String) -> Unit,
) {
  var answer by remember { mutableStateOf(initialAnswer) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Kumpulkan: $taskTitle") },
    text = {
      OutlinedTextField(
        value = answer,
        onValueChange = { answer = it },
        label = { Text("Jawaban Tugas") },
        minLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("submission_answer_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(answer) },
        enabled = answer.isNotBlank(),
        modifier = Modifier.testTag("submission_confirm_button"),
      ) {
        Text("Kirim Jawaban")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@Composable
private fun GradeSubmissionDialog(
  initialScore: String,
  initialFeedback: String,
  onDismiss: () -> Unit,
  onSave: (Double, String) -> Unit,
) {
  var scoreText by remember { mutableStateOf(initialScore) }
  var feedback by remember { mutableStateOf(initialFeedback) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Penilaian Tugas") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = scoreText,
          onValueChange = { scoreText = it },
          label = { Text("Nilai (0 - 100)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
          value = feedback,
          onValueChange = { feedback = it },
          label = { Text("Catatan / Umpan Balik") },
          minLines = 2,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val score = scoreText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: return@Button
          onSave(score, feedback)
        },
        enabled = scoreText.toDoubleOrNull() != null,
      ) {
        Text("Simpan Nilai")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@Composable
private fun DocumentUploadDialog(
  classes: List<SchoolClassEntity>,
  defaultSchoolId: String,
  onDismiss: () -> Unit,
  onUpload: (String, String?, String, String, String, String, String?, ByteArray?) -> Unit,
) {
  val context = LocalContext.current
  var title by remember { mutableStateOf("") }
  var category by remember { mutableStateOf("administrasi") }
  var selectedClass by remember { mutableStateOf(classes.firstOrNull()) }
  var pickedFileName by remember { mutableStateOf<String?>(null) }
  var pickedMime by remember { mutableStateOf<String?>(null) }
  var pickedBytes by remember { mutableStateOf<ByteArray?>(null) }

  val picker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        val resolver = context.contentResolver
        pickedMime = resolver.getType(uri)
        resolver.query(uri, null, null, null, null)?.use { cursor ->
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (cursor.moveToFirst() && idx >= 0) {
            pickedFileName = cursor.getString(idx)
          }
        }
        pickedBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        if (title.isBlank() && pickedFileName != null) {
          title = pickedFileName!!.substringBeforeLast('.')
        }
      }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Unggah Dokumen ke Cloud") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Dokumen") })
        OutlinedTextField(
          value = category,
          onValueChange = { category = it },
          label = { Text("Kategori (silabus/rpp/administrasi/sertifikat)") },
        )
        if (classes.isNotEmpty()) {
          ClassPickerDropdown(classes, selectedClass?.id.orEmpty()) { selectedClass = it }
        }
        OutlinedButton(
          onClick = { picker.launch(arrayOf("*/*")) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.CloudUpload, contentDescription = null)
          Spacer(modifier = Modifier.padding(4.dp))
          Text(pickedFileName ?: "Pilih Berkas dari Perangkat")
        }
        if (pickedBytes != null) {
          Text(
            text = "Berkas siap: ${pickedFileName ?: "file"} (${pickedBytes!!.size / 1024} KB)",
            style = MaterialTheme.typography.bodyMedium,
            color = StatusInfo,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onUpload(
            selectedClass?.schoolId ?: defaultSchoolId,
            selectedClass?.id,
            title,
            category.lowercase().ifBlank { "administrasi" },
            "public_school",
            pickedFileName ?: "${title.lowercase().replace(' ', '_')}.txt",
            pickedMime ?: "application/octet-stream",
            pickedBytes,
          )
        },
        enabled = title.isNotBlank() && (selectedClass != null || defaultSchoolId.isNotBlank()),
      ) {
        Text("Unggah")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}
