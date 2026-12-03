package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SchoolDao {
  @Query("SELECT * FROM schools ORDER BY name ASC")
  fun observeAll(): Flow<List<SchoolEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<SchoolEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: SchoolEntity)

  @Query("DELETE FROM schools WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM schools WHERE syncState = 'SYNCED' AND id NOT IN (:ids)")
  suspend fun deleteSyncedNotIn(ids: List<String>)
}

@Dao
interface ProfileDao {
  @Query("SELECT * FROM profiles ORDER BY fullName ASC")
  fun observeAll(): Flow<List<ProfileEntity>>

  @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
  fun observeById(id: String): Flow<ProfileEntity?>

  @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): ProfileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<ProfileEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: ProfileEntity)

  @Query("DELETE FROM profiles WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface SchoolClassDao {
  @Query("SELECT * FROM classes ORDER BY name ASC")
  fun observeAll(): Flow<List<SchoolClassEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<SchoolClassEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: SchoolClassEntity)

  @Query("DELETE FROM classes WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM classes WHERE syncState = 'SYNCED' AND id NOT IN (:ids)")
  suspend fun deleteSyncedNotIn(ids: List<String>)
}

@Dao
interface MaterialDao {
  @Query("SELECT * FROM materials ORDER BY updatedAt DESC, title ASC")
  fun observeAll(): Flow<List<MaterialEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<MaterialEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: MaterialEntity)

  @Query("DELETE FROM materials WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM materials WHERE syncState = 'SYNCED' AND id NOT IN (:ids)")
  suspend fun deleteSyncedNotIn(ids: List<String>)
}

@Dao
interface AssignmentDao {
  @Query("SELECT * FROM assignments ORDER BY dueAt ASC, updatedAt DESC")
  fun observeAll(): Flow<List<AssignmentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<AssignmentEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: AssignmentEntity)

  @Query("DELETE FROM assignments WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM assignments WHERE syncState = 'SYNCED' AND id NOT IN (:ids)")
  suspend fun deleteSyncedNotIn(ids: List<String>)
}

@Dao
interface SubmissionDao {
  @Query("SELECT * FROM submissions ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<SubmissionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<SubmissionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: SubmissionEntity)

  @Query("DELETE FROM submissions WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM submissions WHERE syncState = 'SYNCED' AND id NOT IN (:ids)")
  suspend fun deleteSyncedNotIn(ids: List<String>)
}

@Dao
interface DocumentDao {
  @Query("SELECT * FROM documents ORDER BY updatedAt DESC, title ASC")
  fun observeAll(): Flow<List<DocumentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<DocumentEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: DocumentEntity)

  @Query("DELETE FROM documents WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM documents WHERE syncState = 'SYNCED' AND id NOT IN (:ids)")
  suspend fun deleteSyncedNotIn(ids: List<String>)
}

@Dao
interface AuditLogDao {
  @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 100")
  fun observeRecent(): Flow<List<AuditLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<AuditLogEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: AuditLogEntity)
}

@Dao
interface PendingSyncDao {
  @Query("SELECT * FROM pending_sync_queue ORDER BY createdAtMillis ASC")
  fun observeAll(): Flow<List<PendingSyncEntity>>

  @Query("SELECT * FROM pending_sync_queue WHERE status = 'PENDING' AND nextRetryAtMillis <= :nowMillis ORDER BY createdAtMillis ASC")
  suspend fun getReadyOperations(nowMillis: Long): List<PendingSyncEntity>

  @Query("SELECT COUNT(*) FROM pending_sync_queue WHERE status != 'CONFLICT'")
  fun observePendingCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun enqueue(item: PendingSyncEntity): Long

  @Query("UPDATE pending_sync_queue SET retryCount = :retryCount, nextRetryAtMillis = :nextRetryAtMillis, lastError = :lastError, status = :status WHERE queueId = :queueId")
  suspend fun updateAttempt(
    queueId: Long,
    retryCount: Int,
    nextRetryAtMillis: Long,
    lastError: String?,
    status: String,
  )

  @Query("DELETE FROM pending_sync_queue WHERE queueId = :queueId")
  suspend fun deleteByQueueId(queueId: Long)

  @Query("DELETE FROM pending_sync_queue WHERE entityType = :entityType AND entityId = :entityId")
  suspend fun deleteByEntity(entityType: String, entityId: String)
}

@Dao
interface SyncConflictDao {
  @Query("SELECT * FROM sync_conflicts ORDER BY detectedAtMillis DESC")
  fun observeAll(): Flow<List<SyncConflictEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(conflict: SyncConflictEntity)

  @Query("DELETE FROM sync_conflicts WHERE id = :id")
  suspend fun deleteById(id: String)
}
