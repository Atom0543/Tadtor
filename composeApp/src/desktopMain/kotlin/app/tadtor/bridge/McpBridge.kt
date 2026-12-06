package app.tadtor.bridge

import app.tadtor.MCP_PORT

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.PrintStream
import java.net.HttpURLConnection
import java.net.URI

/**
 * For AI apps that start MCP servers as programs (Claude Desktop): passes each line of stdin to the running
 * Tadtor's MCP endpoint and prints its answer. Started as: Tadtor.exe --mcp
 */
fun runMcpBridge() {
    val out = PrintStream(System.out, true, "UTF-8")
    val input = System.`in`.bufferedReader(Charsets.UTF_8)
    while (true) {
        val line = input.readLine()?.removePrefix("﻿") ?: break
        if (line.isBlank()) continue
        val sent = runCatching { post(line) }
        val answer = sent.getOrNull() ?: run {
            // Tadtor is not open: answer requests (not notifications) with an error the AI can pass on
            val id = runCatching { (Json.parseToJsonElement(line) as JsonObject)["id"] }.getOrNull() ?: return@run ""
            buildJsonObject {
                put("jsonrpc", "2.0"); put("id", id)
                putJsonObject("error") { put("code", -32000); put("message", "Tadtor is not running. Open the Tadtor app first. (${sent.exceptionOrNull()?.message})") }
            }.toString()
        }
        if (answer.isNotBlank()) out.println(answer)
    }
}

private fun post(body: String): String {
    val c = URI("http://127.0.0.1:$MCP_PORT/mcp").toURL().openConnection() as HttpURLConnection
    c.requestMethod = "POST"
    c.doOutput = true
    c.connectTimeout = 3000
    c.readTimeout = 600000
    c.setRequestProperty("Content-Type", "application/json")
    c.setRequestProperty("Accept", "application/json, text/event-stream")
    c.outputStream.use { it.write(body.toByteArray()) }
    val code = c.responseCode
    val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
    c.disconnect()
    return text.trim()
}
