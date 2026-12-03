package com.example.data.remote

import com.example.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

object SupabaseProvider {
  val supabaseUrl: String = BuildConfig.SUPABASE_URL
  val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY

  val isConfigured: Boolean
    get() =
      supabaseUrl.isNotBlank() &&
        publishableKey.isNotBlank() &&
        !publishableKey.contains("YOUR_SUPABASE_PUBLISHABLE_KEY")

  @OptIn(ExperimentalSerializationApi::class)
  private val supabaseJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
  }

  val client: SupabaseClient? by lazy {
    if (!isConfigured) {
      null
    } else {
      createSupabaseClient(supabaseUrl = supabaseUrl, supabaseKey = publishableKey) {
        defaultSerializer = KotlinXSerializer(supabaseJson)
        httpEngine = OkHttp.create()
        install(Auth)
        install(Postgrest)
        install(Realtime)
        install(Storage)
      }
    }
  }
}
