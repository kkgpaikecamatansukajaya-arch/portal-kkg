package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AssignmentEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.MaterialEntity
import com.example.data.local.PendingSyncEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SchoolClassEntity
import com.example.data.local.SchoolEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.model.UserRole
import com.example.data.remote.SupabaseProvider
import com.example.data.repository.EduSyncRepository
import com.example.data.repository.RealtimeConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EduSyncUiState(
  val isSupabaseConfigured: Boolean = SupabaseProvider.isConfigured,
  val isAuthenticated: Boolean = false,
  val currentProfile: ProfileEntity? = null,
  val currentRole: UserRole = UserRole.SISWA,
  val isOnline: Boolean = true,
  val isSyncing: Boolean = false,
  val realtimeState: RealtimeConnectionState = RealtimeConnectionState.DISCONNECTED,
  val pendingCount: Int = 0,
  val lastSyncAt: String? = null,
  val syncError: String? = null,
  val authLoading: Boolean = false,
  val authMessage: String? = null,
  val authError: String? = null,
  val isTestingConnection: Boolean = false,
  val connectionTestMessage: String? = null,
  val connectionTestIsError: Boolean = false,
  val schools: List<SchoolEntity> = emptyList(),
  val profiles: List<ProfileEntity> = emptyList(),
  val classes: List<SchoolClassEntity> = emptyList(),
  val materials: List<MaterialEntity> = emptyList(),
  val assignments: List<AssignmentEntity> = emptyList(),
  val submissions: List<SubmissionEntity> = emptyList(),
  val documents: List<DocumentEntity> = emptyList(),
  val auditLogs: List<AuditLogEntity> = emptyList(),
  val pendingQueue: List<PendingSyncEntity> = emptyList(),
  val conflicts: List<SyncConflictEntity> = emptyList(),
)

private data class AuthStatusBundle(
  val userId: String?,
  val profile: ProfileEntity?,
  val online: Boolean,
  val syncing: Boolean,
  val realtime: RealtimeConnectionState,
  val pendingCount: Int,
  val lastSyncAt: String?,
  val syncError: String?,
)

private data class CatalogBundle(
  val schools: List<SchoolEntity>,
  val profiles: List<ProfileEntity>,
  val classes: List<SchoolClassEntity>,
  val materials: List<MaterialEntity>,
  val assignments: List<AssignmentEntity>,
)

private data class ActivityBundle(
  val submissions: List<SubmissionEntity>,
  val documents: List<DocumentEntity>,
  val auditLogs: List<AuditLogEntity>,
  val pendingQueue: List<PendingSyncEntity>,
  val conflicts: List<SyncConflictEntity>,
)

private data class AuthFormFeedback(
  val loading: Boolean = false,
  val message: String? = null,
  val error: String? = null,
)

private data class ConnectionTestFeedback(
  val testing: Boolean = false,
  val message: String? = null,
  val isError: Boolean = false,
)

class EduSyncViewModel(private val repository: EduSyncRepository) : ViewModel() {

  private val authFormFeedback = MutableStateFlow(AuthFormFeedback())
  private val connectionTestFeedback = MutableStateFlow(ConnectionTestFeedback())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  private val currentProfileFlow =
    repository.currentUserId.flatMapLatest { uid ->
      if (uid == null) flowOf(null) else repository.observeProfile(uid)
    }

  private val authStatusFlow =
    combine(
      repository.currentUserId,
      currentProfileFlow,
      repository.connectivityObserver.isOnline,
      repository.isSyncing,
      repository.realtimeState,
    ) { uid, profile, online, syncing, realtime ->
      AuthStatusBundle(uid, profile, online, syncing, realtime, 0, null, null)
    }.combine(
      combine(repository.pendingCount, repository.lastSyncAt, repository.syncError) { p, l, e ->
        Triple(p, l, e)
      }
    ) { base, extra ->
      base.copy(pendingCount = extra.first, lastSyncAt = extra.second, syncError = extra.third)
    }

  private val catalogFlow =
    combine(
      repository.schools,
      repository.profiles,
      repository.classes,
      repository.materials,
      repository.assignments,
    ) { schools, profiles, classes, materials, assignments ->
      CatalogBundle(schools, profiles, classes, materials, assignments)
    }

  private val activityFlow =
    combine(
      repository.submissions,
      repository.documents,
      repository.auditLogs,
      repository.pendingQueue,
      repository.conflicts,
    ) { submissions, documents, logs, queue, conflicts ->
      ActivityBundle(submissions, documents, logs, queue, conflicts)
    }

  val uiState: StateFlow<EduSyncUiState> =
    combine(authStatusFlow, authFormFeedback, connectionTestFeedback, catalogFlow, activityFlow) {
      auth,
      feedback,
      connTest,
      catalog,
      activity ->
      val role = UserRole.fromDb(auth.profile?.role)
      EduSyncUiState(
        isSupabaseConfigured = SupabaseProvider.isConfigured,
        isAuthenticated = auth.userId != null,
        currentProfile = auth.profile,
        currentRole = role,
        isOnline = auth.online,
        isSyncing = auth.syncing,
        realtimeState = auth.realtime,
        pendingCount = auth.pendingCount,
        lastSyncAt = auth.lastSyncAt,
        syncError = auth.syncError,
        authLoading = feedback.loading,
        authMessage = feedback.message,
        authError = feedback.error,
        isTestingConnection = connTest.testing,
        connectionTestMessage = connTest.message,
        connectionTestIsError = connTest.isError,
        schools = catalog.schools,
        profiles = catalog.profiles,
        classes = catalog.classes,
        materials = catalog.materials,
        assignments = catalog.assignments,
        submissions = activity.submissions,
        documents = activity.documents,
        auditLogs = activity.auditLogs,
        pendingQueue = activity.pendingQueue,
        conflicts = activity.conflicts,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = EduSyncUiState(),
    )

  fun clearAuthMessages() {
    authFormFeedback.value = AuthFormFeedback()
  }

  fun testConnection() {
    viewModelScope.launch {
      connectionTestFeedback.value = ConnectionTestFeedback(testing = true)
      repository
        .testConnection()
        .onSuccess { msg ->
          connectionTestFeedback.value =
            ConnectionTestFeedback(testing = false, message = msg, isError = false)
        }
        .onFailure { err ->
          connectionTestFeedback.value =
            ConnectionTestFeedback(
              testing = false,
              message = err.message ?: "Gagal menguji koneksi ke Supabase.",
              isError = true,
            )
        }
    }
  }

  fun signIn(email: String, password: String) {
    if (email.isBlank() || password.isBlank()) {
      authFormFeedback.value = AuthFormFeedback(error = "Email dan kata sandi wajib diisi.")
      return
    }
    viewModelScope.launch {
      authFormFeedback.value = AuthFormFeedback(loading = true)
      repository
        .signIn(email, password)
        .onSuccess { authFormFeedback.value = AuthFormFeedback() }
        .onFailure { err ->
          authFormFeedback.value =
            AuthFormFeedback(error = err.message ?: "Gagal masuk. Periksa email & kata sandi.")
        }
    }
  }

  fun signUp(email: String, password: String, fullName: String, nipNisn: String?) {
    if (email.isBlank() || password.length < 6 || fullName.isBlank()) {
      authFormFeedback.value =
        AuthFormFeedback(error = "Nama lengkap, email valid, dan sandi minimal 6 karakter wajib diisi.")
      return
    }
    viewModelScope.launch {
      authFormFeedback.value = AuthFormFeedback(loading = true)
      repository
        .signUp(email, password, fullName, nipNisn)
        .onSuccess { msg -> authFormFeedback.value = AuthFormFeedback(message = msg) }
        .onFailure { err ->
          authFormFeedback.value = AuthFormFeedback(error = err.message ?: "Gagal mendaftar.")
        }
    }
  }

  fun signOut() {
    viewModelScope.launch { repository.signOut() }
  }

  fun onAppResumed() {
    viewModelScope.launch { repository.refreshOnResume() }
  }

  fun syncNow() {
    viewModelScope.launch {
      repository.flushSyncQueue()
      repository.refreshAll()
    }
  }

  fun saveSchool(id: String?, name: String, npsn: String?, address: String?, phone: String?, version: Int = 1) {
    viewModelScope.launch { repository.saveSchool(id, name, npsn, address, phone, version) }
  }

  fun saveClass(
    id: String?,
    schoolId: String,
    name: String,
    gradeLevel: String,
    academicYear: String,
    teacherId: String?,
    version: Int = 1,
  ) {
    viewModelScope.launch {
      repository.saveClass(id, schoolId, name, gradeLevel, academicYear, teacherId, version)
    }
  }

  fun saveMaterial(
    id: String?,
    schoolId: String,
    classId: String,
    title: String,
    subject: String,
    description: String,
    contentBody: String,
    attachmentUrl: String? = null,
    version: Int = 1,
  ) {
    val authorId = uiState.value.currentProfile?.id ?: return
    viewModelScope.launch {
      repository.saveMaterial(
        id = id,
        schoolId = schoolId,
        classId = classId,
        authorId = authorId,
        title = title,
        subject = subject,
        description = description,
        contentBody = contentBody,
        attachmentUrl = attachmentUrl,
        currentVersion = version,
      )
    }
  }

  fun saveAssignment(
    id: String?,
    schoolId: String,
    classId: String,
    title: String,
    subject: String,
    instructions: String,
    dueAt: String?,
    maxScore: Int,
    version: Int = 1,
  ) {
    val teacherId = uiState.value.currentProfile?.id ?: return
    viewModelScope.launch {
      repository.saveAssignment(
        id = id,
        schoolId = schoolId,
        classId = classId,
        teacherId = teacherId,
        title = title,
        subject = subject,
        instructions = instructions,
        dueAt = dueAt,
        maxScore = maxScore,
        currentVersion = version,
      )
    }
  }

  fun submitAssignment(existingId: String?, assignmentId: String, answerText: String, version: Int = 1) {
    val studentId = uiState.value.currentProfile?.id ?: return
    viewModelScope.launch {
      repository.submitAssignment(
        existingId = existingId,
        assignmentId = assignmentId,
        studentId = studentId,
        answerText = answerText,
        currentVersion = version,
      )
    }
  }

  fun gradeSubmission(submission: SubmissionEntity, score: Double, feedback: String) {
    val graderId = uiState.value.currentProfile?.id ?: return
    viewModelScope.launch { repository.gradeSubmission(submission, score, feedback, graderId) }
  }

  fun uploadDocument(
    schoolId: String,
    classId: String?,
    title: String,
    category: String,
    visibility: String,
    fileName: String,
    mimeType: String?,
    bytes: ByteArray?,
  ) {
    val uploaderId = uiState.value.currentProfile?.id ?: return
    viewModelScope.launch {
      repository.uploadDocumentWithFile(
        schoolId = schoolId,
        classId = classId,
        uploadedBy = uploaderId,
        title = title,
        category = category,
        visibility = visibility,
        fileName = fileName,
        mimeType = mimeType,
        bytes = bytes,
      )
    }
  }

  fun updateUserRole(profile: ProfileEntity, newRole: UserRole, schoolId: String?) {
    viewModelScope.launch { repository.updateProfileRole(profile, newRole, schoolId) }
  }

  fun deleteRecord(entityType: String, entityId: String) {
    viewModelScope.launch { repository.deleteRecord(entityType, entityId) }
  }

  fun resolveConflictKeepServer(conflict: SyncConflictEntity) {
    viewModelScope.launch { repository.resolveConflictKeepServer(conflict) }
  }

  fun resolveConflictKeepLocal(conflict: SyncConflictEntity) {
    viewModelScope.launch { repository.resolveConflictKeepLocal(conflict) }
  }

  class Factory(private val repository: EduSyncRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      EduSyncViewModel(repository) as T
  }
}
