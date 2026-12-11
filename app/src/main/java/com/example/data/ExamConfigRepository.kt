package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class RemoteExamConfigDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "exit_password") val exitPassword: String? = null,
    @Json(name = "default_url") val defaultUrl: String? = null,
)

data class RemoteExamConfig(
    val exitPassword: String,
    val defaultUrl: String?,
    val isFromServer: Boolean,
)

interface ExamConfigApiService {
    @GET("kunci_exambrowser/proteksi_khusus.php")
    suspend fun fetchExamConfig(
        @Header("X-Exam-Key") examKey: String,
    ): Response<RemoteExamConfigDto>
}

interface ExamConfigRepository {
    suspend fun fetchConfig(): RemoteExamConfig
}

class NetworkExamConfigRepository(
    private val apiService: ExamConfigApiService = createDefaultApiService(),
    private val apiKeyProvider: () -> String = { BuildConfig.EXAM_API_KEY },
) : ExamConfigRepository {

    override suspend fun fetchConfig(): RemoteExamConfig = withContext(Dispatchers.IO) {
        val fallback = RemoteExamConfig(
            exitPassword = FALLBACK_EXIT_PASSWORD,
            defaultUrl = null,
            isFromServer = false,
        )

        val key = apiKeyProvider().trim()
        if (key.isEmpty()) {
            return@withContext fallback
        }

        try {
            val response = apiService.fetchExamConfig(examKey = key)
            if (!response.isSuccessful) {
                return@withContext fallback
            }
            val body = response.body() ?: return@withContext fallback
            if (!body.status.equals("ok", ignoreCase = true)) {
                return@withContext fallback
            }

            val parsedPassword = body.exitPassword?.trim()?.takeIf { it.isNotEmpty() }
                ?: FALLBACK_EXIT_PASSWORD
            val parsedDefaultUrl = body.defaultUrl?.trim()?.takeIf { it.isNotEmpty() }

            RemoteExamConfig(
                exitPassword = parsedPassword,
                defaultUrl = parsedDefaultUrl,
                isFromServer = true,
            )
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        const val BASE_URL = "https://smkut.sch.id/"
        const val FALLBACK_EXIT_PASSWORD = "998877"
        private const val TIMEOUT_SECONDS = 8L

        private fun createDefaultApiService(): ExamConfigApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder().build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(ExamConfigApiService::class.java)
        }
    }
}
