package com.example.engine

import com.example.data.HostStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class HostProbeResult(
    val status: HostStatus,
    val latencyMs: Long?,
    val note: String
)

class CloudHostPinger {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun probe(endpointUrl: String): HostProbeResult = withContext(Dispatchers.IO) {
        val normalized = endpointUrl.trim()
        if (normalized.isEmpty() ||
            (!normalized.startsWith("https://", ignoreCase = true) &&
                !normalized.startsWith("http://", ignoreCase = true))
        ) {
            return@withContext HostProbeResult(
                status = HostStatus.UNCONFIGURED,
                latencyMs = null,
                note = "Enter a valid https:// host endpoint"
            )
        }
        val start = System.currentTimeMillis()
        try {
            val headRequest = Request.Builder()
                .url(normalized)
                .head()
                .build()
            client.newCall(headRequest).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                if (resp.isSuccessful || resp.code in 300..405) {
                    return@withContext HostProbeResult(
                        status = HostStatus.ONLINE,
                        latencyMs = elapsed,
                        note = "HTTP ${resp.code} • ${elapsed}ms RTT"
                    )
                }
                HostProbeResult(
                    status = HostStatus.UNREACHABLE,
                    latencyMs = elapsed,
                    note = "HTTP ${resp.code} response"
                )
            }
        } catch (e: Exception) {
            HostProbeResult(
                status = HostStatus.UNREACHABLE,
                latencyMs = null,
                note = e.message?.take(60) ?: "Host unreachable"
            )
        }
    }
}
