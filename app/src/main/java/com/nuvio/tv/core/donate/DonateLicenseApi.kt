package com.nuvio.tv.core.donate

import com.nuvio.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed class RemoteLicenseResult {
    data class SignedEnvelope(
        val status: String,
        val canonical: String,
        val signatureB64: String,
        val rev: Long
    ) : RemoteLicenseResult()

    data class Locked(
        val deviceCode: String,
        val minAmountVnd: Long,
        val transferMemo: String,
        val vietQrUrl: String?,
        val vietQrPayload: String?,
        val telegramBotUrl: String?
    ) : RemoteLicenseResult()

    data object NotConfigured : RemoteLicenseResult()
    data class Error(val message: String) : RemoteLicenseResult()
}

interface DonateLicenseRemoteSource {
    suspend fun fetchStatus(deviceCode: String): RemoteLicenseResult
}

@Singleton
class DonateLicenseApi @Inject constructor() : DonateLicenseRemoteSource {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override suspend fun fetchStatus(deviceCode: String): RemoteLicenseResult =
        withContext(Dispatchers.IO) {
            val base = BuildConfig.DONATE_API_BASE_URL.trim().trimEnd('/')
            if (base.isEmpty()) return@withContext RemoteLicenseResult.NotConfigured

            val url = "$base/v1/license/status".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("device_code", deviceCode)
                ?.build()
                ?: return@withContext RemoteLicenseResult.Error("Invalid donate server URL")

            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .build()

            runCatching {
                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext RemoteLicenseResult.Error("HTTP ${response.code}")
                    }
                    parseStatusJson(bodyStr, deviceCode)
                }
            }.getOrElse { err ->
                RemoteLicenseResult.Error(err.message ?: "Network error")
            }
        }

    companion object {
        internal fun parseStatusJson(bodyStr: String, fallbackDeviceCode: String): RemoteLicenseResult {
            val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                ?: return RemoteLicenseResult.Error("Invalid server response")
            val status = json.optString("status", "").uppercase()
            return when (status) {
                VerifiedLicense.STATUS_ACTIVE,
                VerifiedLicense.STATUS_REVOKED -> {
                    val canonical = json.optString("canonical", "")
                    val sig = json.optString("signature_b64", "")
                    val rev = json.optLong("rev", 0L)
                    if (canonical.isBlank() || sig.isBlank()) {
                        RemoteLicenseResult.Error("Incomplete signed license envelope")
                    } else {
                        RemoteLicenseResult.SignedEnvelope(
                            status = status,
                            canonical = canonical,
                            signatureB64 = sig,
                            rev = rev
                        )
                    }
                }
                "LOCKED" -> {
                    val code = json.optString("device_code", fallbackDeviceCode)
                    val minAmt = json.optLong("min_amount_vnd", 5_000L)
                    val memo = json.optString("transfer_memo", "NUVIO $code")
                    val vietQr = json.optString("vietqr_url", "").takeIf { it.isNotBlank() && it != "null" }
                    val vietQrPayload = json.optString("vietqr_payload", "").takeIf { it.isNotBlank() && it != "null" }
                    val botUrl = json.optString("telegram_bot_url", "").takeIf { it.isNotBlank() && it != "null" }
                    RemoteLicenseResult.Locked(
                        deviceCode = code,
                        minAmountVnd = minAmt,
                        transferMemo = memo,
                        vietQrUrl = vietQr,
                        vietQrPayload = vietQrPayload,
                        telegramBotUrl = botUrl
                    )
                }
                else -> RemoteLicenseResult.Error("Unknown status: $status")
            }
        }
    }
}
