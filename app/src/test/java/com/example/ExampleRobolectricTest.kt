package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EduSyncDatabase
import com.example.data.local.MaterialEntity
import com.example.data.local.PendingSyncEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.model.SyncState
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches EduSync`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("EduSync", appName)
  }

  @Test
  fun `user role hierarchy enforces expected permissions`() {
    assertTrue(UserRole.SUPER_ADMIN.isSuperAdmin())
    assertTrue(UserRole.SUPER_ADMIN.isAdminTier())
    assertTrue(UserRole.ADMIN.isAdminTier())
    assertFalse(UserRole.ADMIN.isSuperAdmin())
    assertTrue(UserRole.GURU.canManageContent())
    assertTrue(UserRole.GURU.canGrade())
    assertFalse(UserRole.GURU.isAdminTier())
    assertFalse(UserRole.SISWA.canManageContent())
    assertFalse(UserRole.SISWA.canGrade())
    assertEquals(UserRole.SISWA, UserRole.fromDb("unknown_role"))
  }

  @Test
  fun `room offline cache stores pending sync queue and conflicts`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, EduSyncDatabase::class.java).allowMainThreadQueries().build()

    try {
      val material =
        MaterialEntity(
          id = "mat-1",
          schoolId = "sch-1",
          classId = "cls-1",
          authorId = "usr-1",
          title = "Fiqih Ibadah",
          description = "Bab Shalat",
          subject = "PAI",
          contentBody = "Materi lengkap",
          attachmentUrl = null,
          attachmentPath = null,
          isPublished = true,
          updatedAt = "2026-11-25T10:00:00Z",
          version = 1,
          syncState = SyncState.PENDING_UPLOAD.name,
        )
      db.materialDao().upsert(material)
      db.pendingSyncDao().enqueue(
        PendingSyncEntity(
          entityType = "materials",
          entityId = "mat-1",
          operation = "INSERT",
          payloadJson = "{}",
          expectedVersion = 1,
        )
      )
      db.syncConflictDao().upsert(
        SyncConflictEntity(
          id = "materials:mat-1",
          entityType = "materials",
          entityId = "mat-1",
          title = "Materi: Fiqih Ibadah",
          localSummary = "Lokal v1",
          serverSummary = "Server v2",
          localPayloadJson = "{}",
          serverPayloadJson = "{}",
          serverVersion = 2,
        )
      )

      val materials = db.materialDao().observeAll().first()
      val readyQueue = db.pendingSyncDao().getReadyOperations(System.currentTimeMillis() + 1000)
      val conflicts = db.syncConflictDao().observeAll().first()

      assertEquals(1, materials.size)
      assertEquals(SyncState.PENDING_UPLOAD.name, materials.first().syncState)
      assertEquals(1, readyQueue.size)
      assertEquals(1, conflicts.size)
    } finally {
      db.close()
    }
  }
}
