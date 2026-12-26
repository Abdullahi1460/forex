package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Esp32StatusResponse(
    val online: Boolean,
    val deviceUid: String?,
    val mode: String?,
    val wifiRssi: Int?,
    val uptimeSeconds: Long?,
    val freeHeapBytes: Long?,
    val brightness: Int?,
    val powerOn: Boolean?,
    val configVersion: Int?,
    val firmwareVersion: String?
)

data class Esp32CommandResult(
    val success: Boolean,
    val commandId: String,
    val status: String,
    val configVersion: Int? = null,
    val message: String,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L
)

/**
 * Local REST API client for FX Display Board ESP32 controllers (/api/v1/...).
 * Never reports a command as successful until the device explicitly acknowledges it.
 */
class Esp32ApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(hostOrIp: String): String {
        val cleaned = hostOrIp.trim().removeSuffix("/")
        return if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) cleaned
        else "http://$cleaned"
    }

    suspend fun getStatus(hostOrIp: String, token: String?): Result<Esp32StatusResponse> =
        withContext(Dispatchers.IO) {
            if (hostOrIp.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Device local IP address is not configured."))
            }
            try {
                val reqBuilder = Request.Builder()
                    .url("${baseUrl(hostOrIp)}/api/v1/status")
                    .get()
                if (!token.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $token")
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(Exception("HTTP ${resp.code}: ${body.take(120)}"))
                    }
                    val json = JSONObject(body)
                    Result.success(
                        Esp32StatusResponse(
                            online = json.optBoolean("online", true),
                            deviceUid = json.optString("device_uid").takeIf { it.isNotBlank() },
                            mode = json.optString("mode").takeIf { it.isNotBlank() },
                            wifiRssi = if (json.has("wifi_rssi")) json.optInt("wifi_rssi") else null,
                            uptimeSeconds = if (json.has("uptime_seconds")) json.optLong("uptime_seconds") else null,
                            freeHeapBytes = if (json.has("free_heap_bytes")) json.optLong("free_heap_bytes") else null,
                            brightness = if (json.has("brightness")) json.optInt("brightness") else null,
                            powerOn = if (json.has("power_on")) json.optBoolean("power_on") else null,
                            configVersion = if (json.has("configuration_version")) json.optInt("configuration_version") else null,
                            firmwareVersion = json.optString("firmware_version").takeIf { it.isNotBlank() }
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun sendCommand(
        hostOrIp: String,
        token: String?,
        method: String,
        path: String,
        commandId: String,
        jsonPayload: String
    ): Esp32CommandResult = withContext(Dispatchers.IO) {
        if (hostOrIp.isBlank()) {
            return@withContext Esp32CommandResult(
                success = false,
                commandId = commandId,
                status = "unreachable",
                message = "No local IP address configured for this board."
            )
        }
        val startMs = System.currentTimeMillis()
        try {
            val url = "${baseUrl(hostOrIp)}$path"
            val body = jsonPayload.toRequestBody(jsonMediaType)
            val builder = Request.Builder()
                .url(url)
                .header("X-Command-Id", commandId)
                .header("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            when (method.uppercase()) {
                "PUT" -> builder.put(body)
                "POST" -> builder.post(body)
                else -> builder.get()
            }
            client.newCall(builder.build()).execute().use { resp ->
                val latency = System.currentTimeMillis() - startMs
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Esp32CommandResult(
                        success = false,
                        commandId = commandId,
                        status = "http_${resp.code}",
                        message = "Device rejected request (HTTP ${resp.code}): ${raw.take(120)}",
                        httpCode = resp.code,
                        latencyMs = latency
                    )
                }
                val json = try { JSONObject(raw) } catch (_: Exception) { null }
                val ok = json?.optBoolean("success", false) ?: false
                val ackId = json?.optString("command_id").orEmpty()
                val status = json?.optString("status", if (ok) "applied" else "rejected").orEmpty()
                val msg = json?.optString("message", if (ok) "Acknowledged by ESP32" else "Missing acknowledgement").orEmpty()
                val cfgVer = if (json != null && json.has("configuration_version")) json.optInt("configuration_version") else null
                Esp32CommandResult(
                    success = ok && (ackId.isBlank() || ackId == commandId),
                    commandId = commandId,
                    status = status,
                    configVersion = cfgVer,
                    message = msg,
                    httpCode = resp.code,
                    latencyMs = latency
                )
            }
        } catch (e: Exception) {
            Esp32CommandResult(
                success = false,
                commandId = commandId,
                status = "network_error",
                message = e.localizedMessage ?: "Failed to reach ESP32 board over local network.",
                latencyMs = System.currentTimeMillis() - startMs
            )
        }
    }
}
