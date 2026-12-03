package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AssignmentDto
import com.example.data.model.AuditLogDto
import com.example.data.model.DocumentDto
import com.example.data.model.MaterialDto
import com.example.data.model.ProfileDto
import com.example.data.model.SchoolClassDto
import com.example.data.model.SchoolDto
import com.example.data.model.SubmissionDto
import com.example.data.model.SyncState

@Entity(tableName = "schools")
data class SchoolEntity(
  @PrimaryKey val id: String,
  val name: String,
  val npsn: String?,
  val address: String?,
  val phone: String?,
  val updatedAt: String?,
  val version: Int,
  val syncState: String = SyncState.SYNCED.name,
)

@Entity(tableName = "profiles")
data class ProfileEntity(
  @PrimaryKey val id: String,
  val email: String,
  val fullName: String,
  val role: String,
  val schoolId: String?,
  val nipNisn: String?,
  val avatarUrl: String?,
  val isActive: Boolean,
  val updatedAt: String?,
  val version: Int,
)

@Entity(tableName = "classes")
data class SchoolClassEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val name: String,
  val gradeLevel: String,
  val academicYear: String,
  val teacherId: String?,
  val updatedAt: String?,
  val version: Int,
  val syncState: String = SyncState.SYNCED.name,
)

@Entity(tableName = "materials")
data class MaterialEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val classId: String,
  val authorId: String,
  val title: String,
  val description: String,
  val subject: String,
  val contentBody: String,
  val attachmentUrl: String?,
  val attachmentPath: String?,
  val isPublished: Boolean,
  val updatedAt: String?,
  val version: Int,
  val syncState: String = SyncState.SYNCED.name,
)

@Entity(tableName = "assignments")
data class AssignmentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val classId: String,
  val teacherId: String,
  val title: String,
  val instructions: String,
  val subject: String,
  val dueAt: String?,
  val maxScore: Int,
  val attachmentUrl: String?,
  val updatedAt: String?,
  val version: Int,
  val syncState: String = SyncState.SYNCED.name,
)

@Entity(tableName = "submissions")
data class SubmissionEntity(
  @PrimaryKey val id: String,
  val assignmentId: String,
  val studentId: String,
  val answerText: String,
  val attachmentUrl: String?,
  val attachmentPath: String?,
  val status: String,
  val score: Double?,
  val feedback: String?,
  val gradedBy: String?,
  val submittedAt: String?,
  val gradedAt: String?,
  val updatedAt: String?,
  val version: Int,
  val syncState: String = SyncState.SYNCED.name,
)

@Entity(tableName = "documents")
data class DocumentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val classId: String?,
  val uploadedBy: String,
  val title: String,
  val category: String,
  val filePath: String,
  val fileUrl: String?,
  val mimeType: String?,
  val fileSizeBytes: Long,
  val visibility: String,
  val updatedAt: String?,
  val version: Int,
  val syncState: String = SyncState.SYNCED.name,
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
  @PrimaryKey val id: String,
  val actorId: String?,
  val actorEmail: String?,
  val actorRole: String?,
  val action: String,
  val tableName: String,
  val recordId: String?,
  val deviceSource: String?,
  val createdAt: String?,
)

@Entity(tableName = "pending_sync_queue")
data class PendingSyncEntity(
  @PrimaryKey(autoGenerate = true) val queueId: Long = 0,
  val entityType: String, // "schools", "classes", "materials", "assignments", "submissions", "documents", "profiles"
  val entityId: String,
  val operation: String, // "INSERT", "UPDATE", "DELETE"
  val payloadJson: String,
  val expectedVersion: Int,
  val retryCount: Int = 0,
  val nextRetryAtMillis: Long = 0L,
  val lastError: String? = null,
  val status: String = "PENDING", // "PENDING", "CONFLICT", "FAILED"
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sync_conflicts")
data class SyncConflictEntity(
  @PrimaryKey val id: String,
  val entityType: String,
  val entityId: String,
  val title: String,
  val localSummary: String,
  val serverSummary: String,
  val localPayloadJson: String,
  val serverPayloadJson: String,
  val serverVersion: Int,
  val detectedAtMillis: Long = System.currentTimeMillis(),
)

fun SchoolDto.toEntity(syncState: SyncState = SyncState.SYNCED) =
  SchoolEntity(id, name, npsn, address, phone, updatedAt, version, syncState.name)

fun ProfileDto.toEntity() =
  ProfileEntity(id, email, fullName, role, schoolId, nipNisn, avatarUrl, isActive, updatedAt, version)

fun SchoolClassDto.toEntity(syncState: SyncState = SyncState.SYNCED) =
  SchoolClassEntity(id, schoolId, name, gradeLevel, academicYear, teacherId, updatedAt, version, syncState.name)

fun MaterialDto.toEntity(syncState: SyncState = SyncState.SYNCED) =
  MaterialEntity(
    id, schoolId, classId, authorId, title, description, subject, contentBody,
    attachmentUrl, attachmentPath, isPublished, updatedAt, version, syncState.name,
  )

fun AssignmentDto.toEntity(syncState: SyncState = SyncState.SYNCED) =
  AssignmentEntity(
    id, schoolId, classId, teacherId, title, instructions, subject, dueAt,
    maxScore, attachmentUrl, updatedAt, version, syncState.name,
  )

fun SubmissionDto.toEntity(syncState: SyncState = SyncState.SYNCED) =
  SubmissionEntity(
    id, assignmentId, studentId, answerText, attachmentUrl, attachmentPath, status,
    score, feedback, gradedBy, submittedAt, gradedAt, updatedAt, version, syncState.name,
  )

fun DocumentDto.toEntity(syncState: SyncState = SyncState.SYNCED) =
  DocumentEntity(
    id, schoolId, classId, uploadedBy, title, category, filePath, fileUrl,
    mimeType, fileSizeBytes, visibility, updatedAt, version, syncState.name,
  )

fun AuditLogDto.toEntity() =
  AuditLogEntity(id, actorId, actorEmail, actorRole, action, tableName, recordId, deviceSource, createdAt)
