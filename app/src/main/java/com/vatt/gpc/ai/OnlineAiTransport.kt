package com.vatt.gpc.ai

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

interface OnlineAiTransport {
    fun postJson(url: String, body: JSONObject, headers: Map<String, String>): String
}

class HttpOnlineAiTransport(private val httpErrorFormatter: (status: Int, body: String) -> String = { status, body -> "Online AI HTTP $status: $body" }) : OnlineAiTransport {
    override fun postJson(url: String, body: JSONObject, headers: Map<String, String>): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException(httpErrorFormatter(status, response.take(500)))
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
