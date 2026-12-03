package com.example

import android.app.Application
import com.example.data.local.EduSyncDatabase
import com.example.data.remote.ConnectivityObserver
import com.example.data.repository.EduSyncRepository

class EduSyncApplication : Application() {
  lateinit var database: EduSyncDatabase
    private set

  lateinit var connectivityObserver: ConnectivityObserver
    private set

  lateinit var repository: EduSyncRepository
    private set

  override fun onCreate() {
    super.onCreate()
    database = EduSyncDatabase.getInstance(this)
    connectivityObserver = ConnectivityObserver(this)
    repository = EduSyncRepository(this, database, connectivityObserver)
  }
}
