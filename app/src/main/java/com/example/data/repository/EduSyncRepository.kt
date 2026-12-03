package com.example.data.repository

import android.content.Context
import com.example.data.local.AssignmentEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.EduSyncDatabase
import com.example.data.local.MaterialEntity
import com.example.data.local.PendingSyncEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SchoolClassEntity
import com.example.data.local.SchoolEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.local.toEntity
import com.example.data.model.AssignmentDto
import com.example.data.model.AuditLogDto
import com.example.data.model.DocumentDto
import com.example.data.model.MaterialDto
import com.example.data.model.ProfileDto
import com.example.data.model.SchoolClassDto
import com.example.data.model.SchoolDto
import com.example.data.model.SubmissionDto
import com.example.data.model.SyncState
import com.example.data.model.UserRole
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecord
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import java.time.Instant
import java.util.UUID
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class RealtimeConnectionState {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  OFFLINE,
  UNCONFIGURED,
}

class EduSyncRepository(
  private val context: Context,
  private val db: EduSyncDatabase,
  val connectivityObserver: ConnectivityObserver,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val syncMutex = Mutex()
  @OptIn(ExperimentalSerializationApi::class)
  private val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
  }

  private var realtimeChannel: RealtimeChannel? = null
  private var realtimeJob: Job? = null
  private var retryJob: Job? = null

  private val _currentUserId = MutableStateFlow<String?>(null)
  val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val _realtimeState =
    MutableStateFlow(
      if (SupabaseProvider.isConfigured) RealtimeConnectionState.DISCONNECTED
      else RealtimeConnectionState.UNCONFIGURED
    )
  val realtimeState: StateFlow<RealtimeConnectionState> = _realtimeState.asStateFlow()

  private val _lastSyncAt = MutableStateFlow<String?>(null)
  val lastSyncAt: StateFlow<String?> = _lastSyncAt.asStateFlow()

  private val _syncError = MutableStateFlow<String?>(null)
  val syncError: StateFlow<String?> = _syncError.asStateFlow()

  val schools: Flow<List<SchoolEntity>> = db.schoolDao().observeAll()
  val profiles: Flow<List<ProfileEntity>> = db.profileDao().observeAll()
  val classes: Flow<List<SchoolClassEntity>> = db.schoolClassDao().observeAll()
  val materials: Flow<List<MaterialEntity>> = db.materialDao().observeAll()
  val assignments: Flow<List<AssignmentEntity>> = db.assignmentDao().observeAll()
  val submissions: Flow<List<SubmissionEntity>> = db.submissionDao().observeAll()
  val documents: Flow<List<DocumentEntity>> = db.documentDao().observeAll()
  val auditLogs: Flow<List<AuditLogEntity>> = db.auditLogDao().observeRecent()
  val pendingQueue: Flow<List<PendingSyncEntity>> = db.pendingSyncDao().observeAll()
  val pendingCount: Flow<Int> = db.pendingSyncDao().observePendingCount()
  val conflicts: Flow<List<SyncConflictEntity>> = db.syncConflictDao().observeAll()

  fun observeProfile(userId: String): Flow<ProfileEntity?> = db.profileDao().observeById(userId)

  init {
    observeConnectivityChanges()
    observeAuthStatus()
  }

  private fun observeConnectivityChanges() {
    scope.launch {
      connectivityObserver.isOnline.collectLatest { online ->
        if (!SupabaseProvider.isConfigured) {
          _realtimeState.value = RealtimeConnectionState.UNCONFIGURED
          return@collectLatest
        }
        if (online) {
          if (_currentUserId.value != null) {
            flushSyncQueue()
            refreshAll()
            startRealtimeSync()
          }
        } else {
          _realtimeState.value = RealtimeConnectionState.OFFLINE
        }
      }
    }
  }

  private fun observeAuthStatus() {
    val client = SupabaseProvider.client ?: return
    scope.launch {
      client.auth.awaitInitialization()
      client.auth.sessionStatus.collectLatest { status ->
        when (status) {
          is SessionStatus.Authenticated -> {
            val uid = status.session.user?.id
            _currentUserId.value = uid
            if (uid != null && connectivityObserver.isOnline.value) {
              refreshAll()
              flushSyncQueue()
              startRealtimeSync()
            }
          }
          is SessionStatus.NotAuthenticated -> {
            _currentUserId.value = null
            stopRealtimeSync()
          }
          else -> Unit
        }
      }
    }
  }

  suspend fun signIn(email: String, password: String): Result<ProfileEntity?> {
    val client =
      SupabaseProvider.client
        ?: return Result.failure(
          IllegalStateException(
            "SUPABASE_PUBLISHABLE_KEY belum diatur di panel Secrets AI Studio."
          )
        )
    return runCatching {
      client.auth.signInWith(Email) {
        this.email = email.trim()
        this.password = password
      }
      val uid =
        client.auth.currentUserOrNull()?.id
          ?: error("Sesi tidak ditemukan setelah login.")
      _currentUserId.value = uid
      refreshAll()
      flushSyncQueue()
      startRealtimeSync()
      db.profileDao().getById(uid)
    }
  }

  suspend fun signUp(
    email: String,
    password: String,
    fullName: String,
    nipNisn: String?,
  ): Result<String> {
    val client =
      SupabaseProvider.client
        ?: return Result.failure(
          IllegalStateException(
            "SUPABASE_PUBLISHABLE_KEY belum diatur di panel Secrets AI Studio."
          )
        )
    return runCatching {
      client.auth.signUpWith(Email) {
        this.email = email.trim()
        this.password = password
        data = buildJsonObject {
          put("full_name", fullName.trim())
          if (!nipNisn.isNullOrBlank()) {
            put("nip_nisn", nipNisn.trim())
          }
        }
      }
      val uid = client.auth.currentUserOrNull()?.id
      if (uid != null) {
        _currentUserId.value = uid
        refreshAll()
        startRealtimeSync()
        "Registrasi berhasil dan sesi aktif."
      } else {
        "Registrasi berhasil! Silakan verifikasi email Anda lalu masuk."
      }
    }
  }

  suspend fun signOut() {
    stopRealtimeSync()
    _currentUserId.value = null
    SupabaseProvider.client?.let { client ->
      runCatching { client.auth.signOut() }
    }
  }

  suspend fun refreshOnResume() {
    if (!SupabaseProvider.isConfigured || _currentUserId.value == null) return
    if (connectivityObserver.isOnline.value) {
      flushSyncQueue()
      refreshAll()
      if (_realtimeState.value != RealtimeConnectionState.CONNECTED) {
        startRealtimeSync()
      }
    }
  }

  suspend fun testConnection(): Result<String> {
    val client =
      SupabaseProvider.client
        ?: return Result.failure(
          IllegalStateException(
            "SUPABASE_PUBLISHABLE_KEY belum diatur di panel Secrets AI Studio."
          )
        )
    if (!connectivityObserver.isOnline.value) {
      return Result.failure(
        IllegalStateException("Perangkat sedang offline. Periksa koneksi internet.")
      )
    }
    return runCatching {
      val startedAt = System.currentTimeMillis()
      client.postgrest["schools"].select { limit(1) }
      val elapsed = System.currentTimeMillis() - startedAt
      "Berhasil terhubung ke Supabase ($elapsed ms) • Database & RLS siap."
    }.recoverCatching { err ->
      val msg = err.message.orEmpty()
      when {
        msg.contains("PGRST205", ignoreCase = true) ||
          msg.contains("Could not find the table", ignoreCase = true) ->
          throw IllegalStateException(
            "Server Supabase terjangkau, tetapi tabel SQL belum dijalankan di Supabase SQL Editor."
          )
        msg.contains("Invalid API key", ignoreCase = true) ||
          msg.contains("401", ignoreCase = true) ->
          throw IllegalStateException(
            "Publishable Key ditolak Supabase. Periksa nilai SUPABASE_PUBLISHABLE_KEY di Secrets."
          )
        else ->
          throw IllegalStateException(
            "Gagal terhubung ke Supabase: ${msg.ifBlank { "Periksa URL & jaringan" }}"
          )
      }
    }
  }

  suspend fun refreshAll(): Result<Unit> {
    val client = SupabaseProvider.client ?: return Result.success(Unit)
    if (!connectivityObserver.isOnline.value) {
      _realtimeState.value = RealtimeConnectionState.OFFLINE
      return Result.failure(IllegalStateException("Perangkat sedang offline"))
    }
    return runCatching {
      _isSyncing.value = true
      _syncError.value = null

      val schoolList = client.postgrest["schools"].select().decodeList<SchoolDto>()
      db.schoolDao().upsertAll(schoolList.map { it.toEntity() })
      if (schoolList.isNotEmpty()) db.schoolDao().deleteSyncedNotIn(schoolList.map { it.id })

      val profileList = client.postgrest["profiles"].select().decodeList<ProfileDto>()
      db.profileDao().upsertAll(profileList.map { it.toEntity() })

      val classList = client.postgrest["classes"].select().decodeList<SchoolClassDto>()
      db.schoolClassDao().upsertAll(classList.map { it.toEntity() })
      if (classList.isNotEmpty()) db.schoolClassDao().deleteSyncedNotIn(classList.map { it.id })

      val materialList = client.postgrest["materials"].select().decodeList<MaterialDto>()
      db.materialDao().upsertAll(materialList.map { it.toEntity() })
      if (materialList.isNotEmpty()) db.materialDao().deleteSyncedNotIn(materialList.map { it.id })

      val assignmentList = client.postgrest["assignments"].select().decodeList<AssignmentDto>()
      db.assignmentDao().upsertAll(assignmentList.map { it.toEntity() })
      if (assignmentList.isNotEmpty()) {
        db.assignmentDao().deleteSyncedNotIn(assignmentList.map { it.id })
      }

      val submissionList = client.postgrest["submissions"].select().decodeList<SubmissionDto>()
      db.submissionDao().upsertAll(submissionList.map { it.toEntity() })
      if (submissionList.isNotEmpty()) {
        db.submissionDao().deleteSyncedNotIn(submissionList.map { it.id })
      }

      val documentList = client.postgrest["documents"].select().decodeList<DocumentDto>()
      db.documentDao().upsertAll(documentList.map { it.toEntity() })
      if (documentList.isNotEmpty()) db.documentDao().deleteSyncedNotIn(documentList.map { it.id })

      runCatching {
        val logList =
          client.postgrest["audit_logs"]
            .select {
              order("created_at", Order.DESCENDING)
              limit(80)
            }
            .decodeList<AuditLogDto>()
        db.auditLogDao().upsertAll(logList.map { it.toEntity() })
      }

      _lastSyncAt.value = Instant.now().toString()
    }.onFailure { err ->
      _syncError.value = err.message ?: "Gagal menyinkronkan data dari Supabase"
    }.also {
      _isSyncing.value = false
    }
  }

  // --- CRUD with Offline Cache + Outbox Queue ---

  suspend fun saveSchool(
    id: String?,
    name: String,
    npsn: String?,
    address: String?,
    phone: String?,
    currentVersion: Int = 1,
  ) {
    val isNew = id == null
    val recordId = id ?: UUID.randomUUID().toString()
    val now = Instant.now().toString()
    val dto =
      SchoolDto(
        id = recordId,
        name = name.trim(),
        npsn = npsn?.trim()?.takeIf { it.isNotEmpty() },
        address = address?.trim()?.takeIf { it.isNotEmpty() },
        phone = phone?.trim()?.takeIf { it.isNotEmpty() },
        updatedAt = now,
        version = currentVersion,
      )
    db.schoolDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("schools", recordId, if (isNew) "INSERT" else "UPDATE", json.encodeToString(dto), currentVersion)
  }

  suspend fun saveClass(
    id: String?,
    schoolId: String,
    name: String,
    gradeLevel: String,
    academicYear: String,
    teacherId: String?,
    currentVersion: Int = 1,
  ) {
    val isNew = id == null
    val recordId = id ?: UUID.randomUUID().toString()
    val dto =
      SchoolClassDto(
        id = recordId,
        schoolId = schoolId,
        name = name.trim(),
        gradeLevel = gradeLevel.trim(),
        academicYear = academicYear.trim(),
        teacherId = teacherId,
        updatedAt = Instant.now().toString(),
        version = currentVersion,
      )
    db.schoolClassDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("classes", recordId, if (isNew) "INSERT" else "UPDATE", json.encodeToString(dto), currentVersion)
  }

  suspend fun saveMaterial(
    id: String?,
    schoolId: String,
    classId: String,
    authorId: String,
    title: String,
    subject: String,
    description: String,
    contentBody: String,
    attachmentUrl: String? = null,
    isPublished: Boolean = true,
    currentVersion: Int = 1,
  ) {
    val isNew = id == null
    val recordId = id ?: UUID.randomUUID().toString()
    val dto =
      MaterialDto(
        id = recordId,
        schoolId = schoolId,
        classId = classId,
        authorId = authorId,
        title = title.trim(),
        description = description.trim(),
        subject = subject.trim().ifEmpty { "Umum" },
        contentBody = contentBody.trim(),
        attachmentUrl = attachmentUrl?.takeIf { it.isNotBlank() },
        isPublished = isPublished,
        updatedAt = Instant.now().toString(),
        version = currentVersion,
      )
    db.materialDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("materials", recordId, if (isNew) "INSERT" else "UPDATE", json.encodeToString(dto), currentVersion)
  }

  suspend fun saveAssignment(
    id: String?,
    schoolId: String,
    classId: String,
    teacherId: String,
    title: String,
    subject: String,
    instructions: String,
    dueAt: String?,
    maxScore: Int,
    currentVersion: Int = 1,
  ) {
    val isNew = id == null
    val recordId = id ?: UUID.randomUUID().toString()
    val dto =
      AssignmentDto(
        id = recordId,
        schoolId = schoolId,
        classId = classId,
        teacherId = teacherId,
        title = title.trim(),
        instructions = instructions.trim(),
        subject = subject.trim().ifEmpty { "Umum" },
        dueAt = dueAt?.takeIf { it.isNotBlank() },
        maxScore = maxScore,
        updatedAt = Instant.now().toString(),
        version = currentVersion,
      )
    db.assignmentDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("assignments", recordId, if (isNew) "INSERT" else "UPDATE", json.encodeToString(dto), currentVersion)
  }

  suspend fun submitAssignment(
    existingId: String?,
    assignmentId: String,
    studentId: String,
    answerText: String,
    attachmentUrl: String? = null,
    attachmentPath: String? = null,
    currentVersion: Int = 1,
  ) {
    val isNew = existingId == null
    val recordId = existingId ?: UUID.randomUUID().toString()
    val now = Instant.now().toString()
    val dto =
      SubmissionDto(
        id = recordId,
        assignmentId = assignmentId,
        studentId = studentId,
        answerText = answerText.trim(),
        attachmentUrl = attachmentUrl,
        attachmentPath = attachmentPath,
        status = "submitted",
        submittedAt = now,
        updatedAt = now,
        version = currentVersion,
      )
    db.submissionDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("submissions", recordId, if (isNew) "INSERT" else "UPDATE", json.encodeToString(dto), currentVersion)
  }

  suspend fun gradeSubmission(
    submission: SubmissionEntity,
    score: Double,
    feedback: String,
    graderId: String,
  ) {
    val now = Instant.now().toString()
    val dto =
      SubmissionDto(
        id = submission.id,
        assignmentId = submission.assignmentId,
        studentId = submission.studentId,
        answerText = submission.answerText,
        attachmentUrl = submission.attachmentUrl,
        attachmentPath = submission.attachmentPath,
        status = "graded",
        score = score,
        feedback = feedback.trim(),
        gradedBy = graderId,
        submittedAt = submission.submittedAt,
        gradedAt = now,
        updatedAt = now,
        version = submission.version,
      )
    db.submissionDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("submissions", submission.id, "UPDATE", json.encodeToString(dto), submission.version)
  }

  suspend fun uploadDocumentWithFile(
    schoolId: String,
    classId: String?,
    uploadedBy: String,
    title: String,
    category: String,
    visibility: String,
    fileName: String,
    mimeType: String?,
    bytes: ByteArray?,
  ) {
    val docId = UUID.randomUUID().toString()
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val storagePath = "$schoolId/$category/$uploadedBy/${docId}_$safeName"
    var publicOrSignedUrl: String? = null

    if (bytes != null && SupabaseProvider.isConfigured && connectivityObserver.isOnline.value) {
      val client = SupabaseProvider.client
      if (client != null) {
        runCatching {
          val bucket = client.storage.from("edusync-files")
          bucket.upload(storagePath, bytes) { upsert = true }
          publicOrSignedUrl = bucket.createSignedUrl(storagePath, expiresIn = kotlin.time.Duration.parse("365d"))
        }
      }
    }

    val dto =
      DocumentDto(
        id = docId,
        schoolId = schoolId,
        classId = classId,
        uploadedBy = uploadedBy,
        title = title.trim(),
        category = category,
        filePath = storagePath,
        fileUrl = publicOrSignedUrl,
        mimeType = mimeType,
        fileSizeBytes = bytes?.size?.toLong() ?: 0L,
        visibility = visibility,
        updatedAt = Instant.now().toString(),
        version = 1,
      )
    db.documentDao().upsert(dto.toEntity(SyncState.PENDING_UPLOAD))
    enqueueAndFlush("documents", docId, "INSERT", json.encodeToString(dto), 1)
  }

  suspend fun updateProfileRole(profile: ProfileEntity, newRole: UserRole, schoolId: String?) {
    val dto =
      ProfileDto(
        id = profile.id,
        email = profile.email,
        fullName = profile.fullName,
        role = newRole.dbValue,
        schoolId = schoolId,
        nipNisn = profile.nipNisn,
        avatarUrl = profile.avatarUrl,
        isActive = profile.isActive,
        updatedAt = Instant.now().toString(),
        version = profile.version,
      )
    db.profileDao().upsert(dto.toEntity())
    enqueueAndFlush("profiles", profile.id, "UPDATE", json.encodeToString(dto), profile.version)
  }

  suspend fun deleteRecord(entityType: String, entityId: String) {
    when (entityType) {
      "schools" -> db.schoolDao().deleteById(entityId)
      "classes" -> db.schoolClassDao().deleteById(entityId)
      "materials" -> db.materialDao().deleteById(entityId)
      "assignments" -> db.assignmentDao().deleteById(entityId)
      "documents" -> db.documentDao().deleteById(entityId)
    }
    enqueueAndFlush(entityType, entityId, "DELETE", "{}", 1)
  }

  private suspend fun enqueueAndFlush(
    entityType: String,
    entityId: String,
    operation: String,
    payloadJson: String,
    expectedVersion: Int,
  ) {
    db.pendingSyncDao().deleteByEntity(entityType, entityId)
    db.pendingSyncDao().enqueue(
      PendingSyncEntity(
        entityType = entityType,
        entityId = entityId,
        operation = operation,
        payloadJson = payloadJson,
        expectedVersion = expectedVersion,
      )
    )
    flushSyncQueue()
  }

  suspend fun flushSyncQueue() {
    val client = SupabaseProvider.client ?: return
    if (!connectivityObserver.isOnline.value) return

    syncMutex.withLock {
      val now = System.currentTimeMillis()
      val queue = db.pendingSyncDao().getReadyOperations(now)
      if (queue.isEmpty()) return

      _isSyncing.value = true
      var earliestRetryDelayMs: Long? = null

      for (item in queue) {
        try {
          when (item.operation) {
            "DELETE" -> {
              client.postgrest[item.entityType].delete { filter { eq("id", item.entityId) } }
              db.pendingSyncDao().deleteByQueueId(item.queueId)
            }
            "INSERT" -> {
              upsertEntityToSupabase(client, item)
              db.pendingSyncDao().deleteByQueueId(item.queueId)
            }
            "UPDATE" -> {
              val updated = updateWithOptimisticLock(client, item)
              if (updated) {
                db.pendingSyncDao().deleteByQueueId(item.queueId)
              }
            }
          }
          _syncError.value = null
        } catch (ex: Exception) {
          val nextRetry = item.retryCount + 1
          val backoffMs = min(60_000L, 2000L * (1L shl min(nextRetry, 5)))
          val status = if (nextRetry >= 8) "FAILED" else "PENDING"
          db.pendingSyncDao().updateAttempt(
            queueId = item.queueId,
            retryCount = nextRetry,
            nextRetryAtMillis = System.currentTimeMillis() + backoffMs,
            lastError = ex.message ?: "Koneksi terputus",
            status = status,
          )
          _syncError.value = "Menunggu koneksi untuk sinkronisasi (${item.entityType})"
          if (status == "PENDING") {
            earliestRetryDelayMs =
              if (earliestRetryDelayMs == null) backoffMs else min(earliestRetryDelayMs, backoffMs)
          }
        }
      }

      _isSyncing.value = false
      if (earliestRetryDelayMs != null) {
        scheduleRetry(earliestRetryDelayMs)
      }
    }
  }

  private fun scheduleRetry(delayMs: Long) {
    retryJob?.cancel()
    retryJob =
      scope.launch {
        delay(delayMs)
        flushSyncQueue()
      }
  }

  private suspend fun upsertEntityToSupabase(
    client: io.github.jan.supabase.SupabaseClient,
    item: PendingSyncEntity,
  ) {
    when (item.entityType) {
      "schools" -> {
        val dto = json.decodeFromString<SchoolDto>(item.payloadJson)
        val res = client.postgrest["schools"].upsert(dto) { select() }.decodeSingle<SchoolDto>()
        db.schoolDao().upsert(res.toEntity(SyncState.SYNCED))
      }
      "classes" -> {
        val dto = json.decodeFromString<SchoolClassDto>(item.payloadJson)
        val res =
          client.postgrest["classes"].upsert(dto) { select() }.decodeSingle<SchoolClassDto>()
        db.schoolClassDao().upsert(res.toEntity(SyncState.SYNCED))
      }
      "materials" -> {
        val dto = json.decodeFromString<MaterialDto>(item.payloadJson)
        val res = client.postgrest["materials"].upsert(dto) { select() }.decodeSingle<MaterialDto>()
        db.materialDao().upsert(res.toEntity(SyncState.SYNCED))
      }
      "assignments" -> {
        val dto = json.decodeFromString<AssignmentDto>(item.payloadJson)
        val res =
          client.postgrest["assignments"].upsert(dto) { select() }.decodeSingle<AssignmentDto>()
        db.assignmentDao().upsert(res.toEntity(SyncState.SYNCED))
      }
      "submissions" -> {
        val dto = json.decodeFromString<SubmissionDto>(item.payloadJson)
        val res =
          client.postgrest["submissions"].upsert(dto) { select() }.decodeSingle<SubmissionDto>()
        db.submissionDao().upsert(res.toEntity(SyncState.SYNCED))
      }
      "documents" -> {
        val dto = json.decodeFromString<DocumentDto>(item.payloadJson)
        val res = client.postgrest["documents"].upsert(dto) { select() }.decodeSingle<DocumentDto>()
        db.documentDao().upsert(res.toEntity(SyncState.SYNCED))
      }
    }
  }

  private suspend fun updateWithOptimisticLock(
    client: io.github.jan.supabase.SupabaseClient,
    item: PendingSyncEntity,
  ): Boolean {
    return when (item.entityType) {
      "schools" -> {
        val dto = json.decodeFromString<SchoolDto>(item.payloadJson)
        val updated =
          client.postgrest["schools"]
            .update(dto) {
              filter {
                eq("id", item.entityId)
                eq("version", item.expectedVersion)
              }
              select()
            }
            .decodeList<SchoolDto>()
        if (updated.isNotEmpty()) {
          db.schoolDao().upsert(updated.first().toEntity(SyncState.SYNCED))
          true
        } else {
          val server =
            client.postgrest["schools"]
              .select { filter { eq("id", item.entityId) } }
              .decodeSingleOrNull<SchoolDto>()
          if (server != null) {
            recordConflict(
              item = item,
              title = "Sekolah: ${dto.name}",
              localSummary = "Lokal (v${item.expectedVersion}): ${dto.name}",
              serverSummary = "Server (v${server.version}): ${server.name}",
              serverJson = json.encodeToString(server),
              serverVersion = server.version,
            )
            db.schoolDao().upsert(dto.toEntity(SyncState.CONFLICT))
            false
          } else {
            val inserted =
              client.postgrest["schools"].upsert(dto) { select() }.decodeSingle<SchoolDto>()
            db.schoolDao().upsert(inserted.toEntity(SyncState.SYNCED))
            true
          }
        }
      }
      "materials" -> {
        val dto = json.decodeFromString<MaterialDto>(item.payloadJson)
        val updated =
          client.postgrest["materials"]
            .update(dto) {
              filter {
                eq("id", item.entityId)
                eq("version", item.expectedVersion)
              }
              select()
            }
            .decodeList<MaterialDto>()
        if (updated.isNotEmpty()) {
          db.materialDao().upsert(updated.first().toEntity(SyncState.SYNCED))
          true
        } else {
          val server =
            client.postgrest["materials"]
              .select { filter { eq("id", item.entityId) } }
              .decodeSingleOrNull<MaterialDto>()
          if (server != null) {
            recordConflict(
              item = item,
              title = "Materi: ${dto.title}",
              localSummary = "Lokal (v${item.expectedVersion}): ${dto.title}",
              serverSummary = "Server (v${server.version}): ${server.title}",
              serverJson = json.encodeToString(server),
              serverVersion = server.version,
            )
            db.materialDao().upsert(dto.toEntity(SyncState.CONFLICT))
            false
          } else {
            val inserted =
              client.postgrest["materials"].upsert(dto) { select() }.decodeSingle<MaterialDto>()
            db.materialDao().upsert(inserted.toEntity(SyncState.SYNCED))
            true
          }
        }
      }
      "assignments" -> {
        val dto = json.decodeFromString<AssignmentDto>(item.payloadJson)
        val updated =
          client.postgrest["assignments"]
            .update(dto) {
              filter {
                eq("id", item.entityId)
                eq("version", item.expectedVersion)
              }
              select()
            }
            .decodeList<AssignmentDto>()
        if (updated.isNotEmpty()) {
          db.assignmentDao().upsert(updated.first().toEntity(SyncState.SYNCED))
          true
        } else {
          val server =
            client.postgrest["assignments"]
              .select { filter { eq("id", item.entityId) } }
              .decodeSingleOrNull<AssignmentDto>()
          if (server != null) {
            recordConflict(
              item = item,
              title = "Tugas: ${dto.title}",
              localSummary = "Lokal (v${item.expectedVersion}): ${dto.title}",
              serverSummary = "Server (v${server.version}): ${server.title}",
              serverJson = json.encodeToString(server),
              serverVersion = server.version,
            )
            db.assignmentDao().upsert(dto.toEntity(SyncState.CONFLICT))
            false
          } else {
            val inserted =
              client.postgrest["assignments"].upsert(dto) { select() }.decodeSingle<AssignmentDto>()
            db.assignmentDao().upsert(inserted.toEntity(SyncState.SYNCED))
            true
          }
        }
      }
      "submissions" -> {
        val dto = json.decodeFromString<SubmissionDto>(item.payloadJson)
        val updated =
          client.postgrest["submissions"]
            .update(dto) {
              filter {
                eq("id", item.entityId)
                eq("version", item.expectedVersion)
              }
              select()
            }
            .decodeList<SubmissionDto>()
        if (updated.isNotEmpty()) {
          db.submissionDao().upsert(updated.first().toEntity(SyncState.SYNCED))
          true
        } else {
          val server =
            client.postgrest["submissions"]
              .select { filter { eq("id", item.entityId) } }
              .decodeSingleOrNull<SubmissionDto>()
          if (server != null) {
            recordConflict(
              item = item,
              title = "Pengumpulan / Nilai",
              localSummary = "Lokal (v${item.expectedVersion}): Nilai ${dto.score ?: "-"}",
              serverSummary = "Server (v${server.version}): Nilai ${server.score ?: "-"}",
              serverJson = json.encodeToString(server),
              serverVersion = server.version,
            )
            db.submissionDao().upsert(dto.toEntity(SyncState.CONFLICT))
            false
          } else {
            val inserted =
              client.postgrest["submissions"].upsert(dto) { select() }.decodeSingle<SubmissionDto>()
            db.submissionDao().upsert(inserted.toEntity(SyncState.SYNCED))
            true
          }
        }
      }
      "profiles" -> {
        val dto = json.decodeFromString<ProfileDto>(item.payloadJson)
        val res =
          client.postgrest["profiles"]
            .update({
              set("role", dto.role)
              set("school_id", dto.schoolId)
            }) {
              filter { eq("id", item.entityId) }
              select()
            }
            .decodeSingle<ProfileDto>()
        db.profileDao().upsert(res.toEntity())
        true
      }
      "classes" -> {
        val dto = json.decodeFromString<SchoolClassDto>(item.payloadJson)
        val res =
          client.postgrest["classes"]
            .upsert(dto) { select() }
            .decodeSingle<SchoolClassDto>()
        db.schoolClassDao().upsert(res.toEntity(SyncState.SYNCED))
        true
      }
      else -> true
    }
  }

  private suspend fun recordConflict(
    item: PendingSyncEntity,
    title: String,
    localSummary: String,
    serverSummary: String,
    serverJson: String,
    serverVersion: Int,
  ) {
    db.pendingSyncDao().updateAttempt(
      queueId = item.queueId,
      retryCount = item.retryCount,
      nextRetryAtMillis = Long.MAX_VALUE,
      lastError = "Konflik versi data dengan perangkat lain",
      status = "CONFLICT",
    )
    db.syncConflictDao().upsert(
      SyncConflictEntity(
        id = "${item.entityType}:${item.entityId}",
        entityType = item.entityType,
        entityId = item.entityId,
        title = title,
        localSummary = localSummary,
        serverSummary = serverSummary,
        localPayloadJson = item.payloadJson,
        serverPayloadJson = serverJson,
        serverVersion = serverVersion,
      )
    )
  }

  suspend fun resolveConflictKeepServer(conflict: SyncConflictEntity) {
    when (conflict.entityType) {
      "schools" -> db.schoolDao().upsert(json.decodeFromString<SchoolDto>(conflict.serverPayloadJson).toEntity(SyncState.SYNCED))
      "materials" -> db.materialDao().upsert(json.decodeFromString<MaterialDto>(conflict.serverPayloadJson).toEntity(SyncState.SYNCED))
      "assignments" -> db.assignmentDao().upsert(json.decodeFromString<AssignmentDto>(conflict.serverPayloadJson).toEntity(SyncState.SYNCED))
      "submissions" -> db.submissionDao().upsert(json.decodeFromString<SubmissionDto>(conflict.serverPayloadJson).toEntity(SyncState.SYNCED))
    }
    db.pendingSyncDao().deleteByEntity(conflict.entityType, conflict.entityId)
    db.syncConflictDao().deleteById(conflict.id)
  }

  suspend fun resolveConflictKeepLocal(conflict: SyncConflictEntity) {
    val updatedPayload =
      when (conflict.entityType) {
        "schools" -> json.encodeToString(json.decodeFromString<SchoolDto>(conflict.localPayloadJson).copy(version = conflict.serverVersion))
        "materials" -> json.encodeToString(json.decodeFromString<MaterialDto>(conflict.localPayloadJson).copy(version = conflict.serverVersion))
        "assignments" -> json.encodeToString(json.decodeFromString<AssignmentDto>(conflict.localPayloadJson).copy(version = conflict.serverVersion))
        "submissions" -> json.encodeToString(json.decodeFromString<SubmissionDto>(conflict.localPayloadJson).copy(version = conflict.serverVersion))
        else -> conflict.localPayloadJson
      }
    db.pendingSyncDao().deleteByEntity(conflict.entityType, conflict.entityId)
    db.pendingSyncDao().enqueue(
      PendingSyncEntity(
        entityType = conflict.entityType,
        entityId = conflict.entityId,
        operation = "UPDATE",
        payloadJson = updatedPayload,
        expectedVersion = conflict.serverVersion,
      )
    )
    db.syncConflictDao().deleteById(conflict.id)
    flushSyncQueue()
  }

  // --- Supabase Realtime Subscriptions ---

  fun startRealtimeSync() {
    val client = SupabaseProvider.client ?: return
    if (!connectivityObserver.isOnline.value) {
      _realtimeState.value = RealtimeConnectionState.OFFLINE
      return
    }
    if (realtimeJob?.isActive == true && _realtimeState.value == RealtimeConnectionState.CONNECTED) {
      return
    }

    realtimeJob?.cancel()
    realtimeJob =
      scope.launch {
        runCatching {
          _realtimeState.value = RealtimeConnectionState.CONNECTING
          realtimeChannel?.let { runCatching { client.realtime.removeChannel(it) } }
          val channel = client.channel("edusync-multi-device-live")
          realtimeChannel = channel

          bindTableChanges(channel, "schools")
          bindTableChanges(channel, "profiles")
          bindTableChanges(channel, "classes")
          bindTableChanges(channel, "materials")
          bindTableChanges(channel, "assignments")
          bindTableChanges(channel, "submissions")
          bindTableChanges(channel, "documents")
          bindTableChanges(channel, "audit_logs")

          channel.subscribe()
          _realtimeState.value = RealtimeConnectionState.CONNECTED
        }.onFailure { err ->
          _realtimeState.value = RealtimeConnectionState.DISCONNECTED
          _syncError.value = "Realtime terputus: ${err.message}"
        }
      }
  }

  private fun bindTableChanges(channel: RealtimeChannel, tableName: String) {
    channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = tableName }
      .onEach { action ->
        runCatching {
          when (tableName) {
            "schools" -> handleAction<SchoolDto>(action, { it.id }, { db.schoolDao().upsert(it.toEntity()) }, { db.schoolDao().deleteById(it) })
            "profiles" -> handleAction<ProfileDto>(action, { it.id }, { db.profileDao().upsert(it.toEntity()) }, { db.profileDao().deleteById(it) })
            "classes" -> handleAction<SchoolClassDto>(action, { it.id }, { db.schoolClassDao().upsert(it.toEntity()) }, { db.schoolClassDao().deleteById(it) })
            "materials" -> handleAction<MaterialDto>(action, { it.id }, { db.materialDao().upsert(it.toEntity()) }, { db.materialDao().deleteById(it) })
            "assignments" -> handleAction<AssignmentDto>(action, { it.id }, { db.assignmentDao().upsert(it.toEntity()) }, { db.assignmentDao().deleteById(it) })
            "submissions" -> handleAction<SubmissionDto>(action, { it.id }, { db.submissionDao().upsert(it.toEntity()) }, { db.submissionDao().deleteById(it) })
            "documents" -> handleAction<DocumentDto>(action, { it.id }, { db.documentDao().upsert(it.toEntity()) }, { db.documentDao().deleteById(it) })
            "audit_logs" -> if (action is PostgresAction.Insert) db.auditLogDao().upsert(action.decodeRecord<AuditLogDto>().toEntity())
          }
          _lastSyncAt.value = Instant.now().toString()
        }
      }
      .launchIn(scope)
  }

  private suspend inline fun <reified T : Any> handleAction(
    action: PostgresAction,
    crossinline idOf: (T) -> String,
    crossinline onUpsert: suspend (T) -> Unit,
    crossinline onDelete: suspend (String) -> Unit,
  ) {
    when (action) {
      is PostgresAction.Insert -> onUpsert(action.decodeRecord<T>())
      is PostgresAction.Update -> onUpsert(action.decodeRecord<T>())
      is PostgresAction.Delete -> {
        val oldId = action.oldRecord["id"]?.jsonPrimitive?.content ?: idOf(action.decodeOldRecord<T>())
        onDelete(oldId)
      }
      is PostgresAction.Select -> Unit
    }
  }

  fun stopRealtimeSync() {
    realtimeJob?.cancel()
    realtimeJob = null
    val channel = realtimeChannel ?: return
    realtimeChannel = null
    scope.launch {
      runCatching { SupabaseProvider.client?.realtime?.removeChannel(channel) }
      _realtimeState.value = RealtimeConnectionState.DISCONNECTED
    }
  }
}
