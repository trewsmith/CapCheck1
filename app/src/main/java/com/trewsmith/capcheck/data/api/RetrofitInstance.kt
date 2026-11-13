package com.trewsmith.capcheck.data.api

import com.google.gson.GsonBuilder
import com.trewsmith.capcheck.DebugLog
import com.trewsmith.capcheck.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * REST auth matches Massive OpenAPI (`apiKey` query param on `https://api.massive.com/`).
 * See https://github.com/massive-com/client-js (securitySchemes.apiKey, in: query).
 */
object MassiveHttp {
    fun apiKey(): String =
        BuildConfig.MASSIVE_API_KEY.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .trim()
}

object RetrofitInstance {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val key = MassiveHttp.apiKey()
                val original = chain.request()
                val httpUrl = original.url()
                val urlBuilder = httpUrl.newBuilder()
                if (key.isNotBlank() && httpUrl.queryParameter("apiKey") == null) {
                    urlBuilder.addQueryParameter("apiKey", key)
                }
                chain.proceed(original.newBuilder().url(urlBuilder.build()).build())
            }
            .addInterceptor { chain ->
                // Lightweight retry/backoff for 429 (rate limited).
                // Keeps UI usable under bursty multi-endpoint fetches.
                val request = chain.request()
                var response: Response? = null
                val maxRetries = 2

                for (attempt in 0..maxRetries) {
                    response?.close()
                    response = chain.proceed(request)
                    if (response.code() != 429) return@addInterceptor response

                    // Respect Retry-After if present; otherwise exponential backoff.
                    val retryAfterSeconds = response.header("Retry-After")?.toLongOrNull()
                    val sleepMs = when {
                        retryAfterSeconds != null && retryAfterSeconds > 0 -> retryAfterSeconds * 1000L
                        else -> 500L * (1L shl attempt) // 500, 1000, 2000
                    }.coerceAtMost(4000L)

                    DebugLog.w(
                        "MassiveHttp",
                        "429 rate limited (attempt=${attempt + 1}/${maxRetries + 1}); backing off ${sleepMs}ms"
                    )

                    if (attempt == maxRetries) return@addInterceptor response
                    Thread.sleep(sleepMs)
                }

                // Unreachable, but keep compiler happy.
                return@addInterceptor response ?: chain.proceed(request)
            }
            .addInterceptor { chain ->
                if (!BuildConfig.DEBUG) return@addInterceptor chain.proceed(chain.request())

                val request = chain.request()
                val startedAtNs = System.nanoTime()
                val safeUrl = request.url()
                    .newBuilder()
                    .setQueryParameter("apiKey", "<redacted>")
                    .build()

                DebugLog.d("MassiveHttp", "--> ${request.method()} $safeUrl")

                try {
                    val response = chain.proceed(request)
                    val tookMs = (System.nanoTime() - startedAtNs) / 1_000_000
                    DebugLog.d("MassiveHttp", "<-- ${response.code()} (${tookMs}ms) $safeUrl")

                    if (!response.isSuccessful) {
                        val peek = runCatching { response.peekBody(2048).string() }.getOrNull()
                        if (!peek.isNullOrBlank()) {
                            DebugLog.w("MassiveHttp", "error body: ${peek.trim()}")
                        }
                    }
                    response
                } catch (t: Throwable) {
                    val tookMs = (System.nanoTime() - startedAtNs) / 1_000_000
                    DebugLog.w("MassiveHttp", "<-- HTTP FAILED (${tookMs}ms) $safeUrl (${t::class.java.simpleName}: ${t.message})")
                    throw t
                }
            }
            .build()
    }

    val api: StockApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.massive.com/")
            .client(httpClient)
            .addConverterFactory(
                GsonConverterFactory.create(GsonBuilder().setLenient().create())
            )
            .build()
            .create(StockApi::class.java)
    }
}
