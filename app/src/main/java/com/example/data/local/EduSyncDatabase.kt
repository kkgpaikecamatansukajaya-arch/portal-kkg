package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    SchoolEntity::class,
    ProfileEntity::class,
    SchoolClassEntity::class,
    MaterialEntity::class,
    AssignmentEntity::class,
    SubmissionEntity::class,
    DocumentEntity::class,
    AuditLogEntity::class,
    PendingSyncEntity::class,
    SyncConflictEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class EduSyncDatabase : RoomDatabase() {
  abstract fun schoolDao(): SchoolDao
  abstract fun profileDao(): ProfileDao
  abstract fun schoolClassDao(): SchoolClassDao
  abstract fun materialDao(): MaterialDao
  abstract fun assignmentDao(): AssignmentDao
  abstract fun submissionDao(): SubmissionDao
  abstract fun documentDao(): DocumentDao
  abstract fun auditLogDao(): AuditLogDao
  abstract fun pendingSyncDao(): PendingSyncDao
  abstract fun syncConflictDao(): SyncConflictDao

  companion object {
    @Volatile private var INSTANCE: EduSyncDatabase? = null

    fun getInstance(context: Context): EduSyncDatabase =
      INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                EduSyncDatabase::class.java,
                "edusync_offline_cache.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
  }
}
