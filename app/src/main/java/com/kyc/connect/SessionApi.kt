package com.kyc.connect

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private val SESSION_URL = Regex("""^https?://[^/\s?#@]+/sessions/[0-9a-fA-F-]{36}$""")

fun isSessionUrl(value: String): Boolean = SESSION_URL.matches(value)

/** Binds the session to this phone and returns the token needed to send the result. */
suspend fun claimSession(sessionUrl: String): String = withContext(Dispatchers.IO) {
    val connection = open("$sessionUrl/claim")
    try {
        connection.requestMethod = "POST"
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("HTTP ${connection.responseCode}")
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        JSONObject(body).getString("token")
    } finally {
        connection.disconnect()
    }
}

suspend fun sendResult(
    sessionUrl: String,
    token: String,
    success: Boolean,
    identity: JSONObject? = null,
): Unit = withContext(Dispatchers.IO) {
    val connection = open("$sessionUrl/result")
    try {
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $token")
        val body = JSONObject().put("success", success).put("identity", identity).toString()
        connection.outputStream.use { it.write(body.toByteArray()) }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("HTTP ${connection.responseCode}")
        }
    } finally {
        connection.disconnect()
    }
}

private fun open(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 5_000
        readTimeout = 5_000
    }
