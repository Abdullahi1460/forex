package com.example.data.network

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class FirebaseAuthResult(
    val success: Boolean,
    val userId: String? = null,
    val idToken: String? = null,
    val refreshToken: String? = null,
    val email: String? = null,
    val errorMessage: String? = null
)

/**
 * Lightweight Firebase Authentication + Realtime Database (RTDB) REST client.
 * Reads FIREBASE_RTDB_URL and FIREBASE_WEB_API_KEY from BuildConfig (via AI Studio Secrets).
 * Gracefully reports unconfigured status so local/offline workspace mode remains functional.
 *
 * Compatible with both Android clients and ESP32 microcontrollers hitting the exact same
 * RTDB JSON paths (https://<db>.firebaseio.com/orgs/<orgId>/...).
 */
class FirebaseRtdbClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    val rtdbUrl: String
        get() = try { BuildConfig.FIREBASE_RTDB_URL.trim().removeSuffix("/") } catch (_: Exception) { "" }

    val webApiKey: String
        get() = try { BuildConfig.FIREBASE_WEB_API_KEY.trim() } catch (_: Exception) { "" }

    val isRtdbConfigured: Boolean
        get() = rtdbUrl.startsWith("https://") && !rtdbUrl.contains("UNCONFIGURED")

    val isAuthConfigured: Boolean
        get() = webApiKey.length > 20 && !webApiKey.contains("UNCONFIGURED")

    val isConfigured: Boolean
        get() = isRtdbConfigured && isAuthConfigured

    suspend fun signUp(email: String, password: String): FirebaseAuthResult =
        withContext(Dispatchers.IO) {
            if (!isAuthConfigured) {
                return@withContext FirebaseAuthResult(
                    success = false,
                    errorMessage = "Set FIREBASE_WEB_API_KEY and FIREBASE_RTDB_URL in AI Studio Secrets."
                )
            }
            try {
                val payload = JSONObject()
                    .put("email", email)
                    .put("password", password)
                    .put("returnSecureToken", true)
                val req = Request.Builder()
                    .url("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$webApiKey")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                executeAuthRequest(req, email)
            } catch (e: Exception) {
                FirebaseAuthResult(success = false, errorMessage = e.localizedMessage ?: "Firebase sign-up error")
            }
        }

    suspend fun signIn(email: String, password: String): FirebaseAuthResult =
        withContext(Dispatchers.IO) {
            if (!isAuthConfigured) {
                return@withContext FirebaseAuthResult(
                    success = false,
                    errorMessage = "Set FIREBASE_WEB_API_KEY and FIREBASE_RTDB_URL in AI Studio Secrets."
                )
            }
            try {
                val payload = JSONObject()
                    .put("email", email)
                    .put("password", password)
                    .put("returnSecureToken", true)
                val req = Request.Builder()
                    .url("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$webApiKey")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                executeAuthRequest(req, email)
            } catch (e: Exception) {
                FirebaseAuthResult(success = false, errorMessage = e.localizedMessage ?: "Firebase sign-in error")
            }
        }

    suspend fun sendPasswordReset(email: String): Result<String> = withContext(Dispatchers.IO) {
        if (!isAuthConfigured) {
            return@withContext Result.failure(Exception("Firebase Auth is not configured in AI Studio Secrets."))
        }
        try {
            val payload = JSONObject()
                .put("requestType", "PASSWORD_RESET")
                .put("email", email)
            val req = Request.Builder()
                .url("https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=$webApiKey")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success("Password reset email sent to $email.")
                else Result.failure(Exception("Password reset failed (HTTP ${resp.code})."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeAuthRequest(req: Request, fallbackEmail: String): FirebaseAuthResult {
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
            if (!resp.isSuccessful) {
                val msg = json.optJSONObject("error")?.optString("message") ?: "Auth failed (HTTP ${resp.code})"
                return FirebaseAuthResult(success = false, errorMessage = msg)
            }
            return FirebaseAuthResult(
                success = true,
                userId = json.optString("localId").takeIf { it.isNotBlank() },
                idToken = json.optString("idToken").takeIf { it.isNotBlank() },
                refreshToken = json.optString("refreshToken").takeIf { it.isNotBlank() },
                email = json.optString("email").ifBlank { fallbackEmail }
            )
        }
    }

    private fun buildNodeUrl(path: String, authToken: String?): String {
        val cleanPath = path.trim('/').removeSuffix(".json")
        val base = "$rtdbUrl/$cleanPath.json"
        return if (!authToken.isNullOrBlank()) {
            "$base?auth=${URLEncoder.encode(authToken, Charsets.UTF_8.name())}"
        } else {
            base
        }
    }

    suspend fun getJson(path: String, authToken: String?): Result<String> = withContext(Dispatchers.IO) {
        if (!isRtdbConfigured) return@withContext Result.failure(IllegalStateException("FIREBASE_RTDB_URL not configured."))
        try {
            val req = Request.Builder().url(buildNodeUrl(path, authToken)).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) Result.success(body)
                else Result.failure(Exception("RTDB GET failed (HTTP ${resp.code}): ${body.take(120)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun putJson(path: String, jsonBody: String, authToken: String?): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isRtdbConfigured) return@withContext Result.failure(IllegalStateException("FIREBASE_RTDB_URL not configured."))
        try {
            val req = Request.Builder()
                .url(buildNodeUrl(path, authToken))
                .put(jsonBody.toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success(Unit)
                else Result.failure(Exception("RTDB PUT failed (HTTP ${resp.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun patchJson(path: String, jsonBody: String, authToken: String?): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isRtdbConfigured) return@withContext Result.failure(IllegalStateException("FIREBASE_RTDB_URL not configured."))
        try {
            val req = Request.Builder()
                .url(buildNodeUrl(path, authToken))
                .patch(jsonBody.toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success(Unit)
                else Result.failure(Exception("RTDB PATCH failed (HTTP ${resp.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushRates(orgId: String, baseCurrency: String, mode: String, ratesJson: JSONObject, authToken: String?): Result<Unit> {
        val payload = JSONObject()
            .put("base_currency", baseCurrency)
            .put("mode", mode)
            .put("updated_at", System.currentTimeMillis())
            .put("rates", ratesJson)
        return putJson("orgs/$orgId/rates", payload.toString(), authToken)
    }

    suspend fun pushDeviceCommand(orgId: String, deviceId: String, commandId: String, payloadJson: String, authToken: String?): Result<Unit> {
        return putJson("orgs/$orgId/devices/$deviceId/commands/$commandId", payloadJson, authToken)
    }

    suspend fun pushDeviceConfig(orgId: String, deviceId: String, configJson: JSONObject, authToken: String?): Result<Unit> {
        return patchJson("orgs/$orgId/devices/$deviceId/config", configJson.toString(), authToken)
    }
}
