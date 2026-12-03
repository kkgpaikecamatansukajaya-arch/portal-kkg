package com.example.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class UserRole(val dbValue: String, val label: String) {
  SUPER_ADMIN("super_admin", "Super Admin"),
  ADMIN("admin", "Admin Sekolah"),
  GURU("guru", "Guru"),
  SISWA("siswa", "Siswa");

  fun isSuperAdmin(): Boolean = this == SUPER_ADMIN

  fun isAdminTier(): Boolean = this == SUPER_ADMIN || this == ADMIN

  fun canManageContent(): Boolean = this == SUPER_ADMIN || this == ADMIN || this == GURU

  fun canGrade(): Boolean = this == SUPER_ADMIN || this == ADMIN || this == GURU

  companion object {
    fun fromDb(value: String?): UserRole =
      entries.firstOrNull { it.dbValue.equals(value, ignoreCase = true) } ?: SISWA
  }
}

enum class SyncState {
  SYNCED,
  PENDING_UPLOAD,
  CONFLICT,
}

@Serializable
data class SchoolDto(
  val id: String,
  val name: String,
  val npsn: String? = null,
  val address: String? = null,
  val phone: String? = null,
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class ProfileDto(
  val id: String,
  val email: String,
  @SerialName("full_name") val fullName: String,
  val role: String = "siswa",
  @SerialName("school_id") val schoolId: String? = null,
  @SerialName("nip_nisn") val nipNisn: String? = null,
  @SerialName("avatar_url") val avatarUrl: String? = null,
  @SerialName("is_active") val isActive: Boolean = true,
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class SchoolClassDto(
  val id: String,
  @SerialName("school_id") val schoolId: String,
  val name: String,
  @SerialName("grade_level") val gradeLevel: String = "",
  @SerialName("academic_year") val academicYear: String = "2026/2027",
  @SerialName("teacher_id") val teacherId: String? = null,
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class ClassEnrollmentDto(
  val id: String,
  @SerialName("class_id") val classId: String,
  @SerialName("student_id") val studentId: String,
  @SerialName("enrolled_at") val enrolledAt: String? = null,
)

@Serializable
data class MaterialDto(
  val id: String,
  @SerialName("school_id") val schoolId: String,
  @SerialName("class_id") val classId: String,
  @SerialName("author_id") val authorId: String,
  val title: String,
  val description: String = "",
  val subject: String = "Umum",
  @SerialName("content_body") val contentBody: String = "",
  @SerialName("attachment_url") val attachmentUrl: String? = null,
  @SerialName("attachment_path") val attachmentPath: String? = null,
  @SerialName("is_published") val isPublished: Boolean = true,
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class AssignmentDto(
  val id: String,
  @SerialName("school_id") val schoolId: String,
  @SerialName("class_id") val classId: String,
  @SerialName("teacher_id") val teacherId: String,
  val title: String,
  val instructions: String = "",
  val subject: String = "Umum",
  @SerialName("due_at") val dueAt: String? = null,
  @SerialName("max_score") val maxScore: Int = 100,
  @SerialName("attachment_url") val attachmentUrl: String? = null,
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class SubmissionDto(
  val id: String,
  @SerialName("assignment_id") val assignmentId: String,
  @SerialName("student_id") val studentId: String,
  @SerialName("answer_text") val answerText: String = "",
  @SerialName("attachment_url") val attachmentUrl: String? = null,
  @SerialName("attachment_path") val attachmentPath: String? = null,
  val status: String = "submitted",
  val score: Double? = null,
  val feedback: String? = null,
  @SerialName("graded_by") val gradedBy: String? = null,
  @SerialName("submitted_at") val submittedAt: String? = null,
  @SerialName("graded_at") val gradedAt: String? = null,
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class DocumentDto(
  val id: String,
  @SerialName("school_id") val schoolId: String,
  @SerialName("class_id") val classId: String? = null,
  @SerialName("uploaded_by") val uploadedBy: String,
  val title: String,
  val category: String = "administrasi",
  @SerialName("file_path") val filePath: String,
  @SerialName("file_url") val fileUrl: String? = null,
  @SerialName("mime_type") val mimeType: String? = null,
  @SerialName("file_size_bytes") val fileSizeBytes: Long = 0L,
  val visibility: String = "public_school",
  @SerialName("created_at") val createdAt: String? = null,
  @SerialName("updated_at") val updatedAt: String? = null,
  val version: Int = 1,
)

@Serializable
data class AuditLogDto(
  val id: String,
  @SerialName("actor_id") val actorId: String? = null,
  @SerialName("actor_email") val actorEmail: String? = null,
  @SerialName("actor_role") val actorRole: String? = null,
  val action: String,
  @SerialName("table_name") val tableName: String,
  @SerialName("record_id") val recordId: String? = null,
  @SerialName("device_source") val deviceSource: String? = null,
  @SerialName("created_at") val createdAt: String? = null,
)
