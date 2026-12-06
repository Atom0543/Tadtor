package app.tadtor

import app.tadtor.video.agentTools
import app.tadtor.video.callTool
import app.tadtor.video.toMcp
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** Where AI helpers reach Tadtor: http://127.0.0.1:[MCP_PORT]/mcp, only from this computer. */
const val MCP_PORT = 47811

/**
 * The MCP server inside the running app (streamable HTTP, plain JSON answers). Tools act on the open editor on the
 * UI thread, so the person sees every change and can undo it.
 */
object McpServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)

    /** Starts listening; false when another Tadtor already holds the port (it answers instead). */
    fun start(): Boolean {
        val server = runCatching { HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), MCP_PORT), 0) }.getOrNull() ?: return false
        server.createContext("/mcp") { ex -> runCatching { handle(ex) }.onFailure { runCatching { send(ex, 500, "") } } }
        server.executor = Executors.newFixedThreadPool(4) { r -> Thread(r, "tadtor-mcp").apply { isDaemon = true } }
        server.start()
        return true
    }

    private fun send(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray()
        if (body.isNotEmpty()) ex.responseHeaders.add("Content-Type", "application/json")
        ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) }
        ex.close()
    }

    private fun handle(ex: HttpExchange) {
        // a web page in a browser may not drive the editor: only local programs (no Origin, or a local one)
        val origin = ex.requestHeaders.getFirst("Origin")
        if (origin != null && !origin.startsWith("http://localhost") && !origin.startsWith("http://127.0.0.1")) return send(ex, 403, "")
        if (ex.requestMethod != "POST") { ex.responseHeaders.add("Allow", "POST"); return send(ex, 405, "") }
        val text = ex.requestBody.use { it.readBytes().decodeToString() }
        val msg = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return send(ex, 400, error(JsonNull, -32700, "Parse error").toString())
        val answer: JsonElement? = if (msg is JsonArray) buildJsonArray { msg.mapNotNull { answer(it.jsonObject) }.forEach { add(it) } }.takeIf { it.isNotEmpty() } else answer(msg.jsonObject)
        if (answer == null) send(ex, 202, "") else send(ex, 200, answer.toString())
    }

    private fun error(id: JsonElement, code: Int, message: String) = buildJsonObject {
        put("jsonrpc", "2.0"); put("id", id)
        putJsonObject("error") { put("code", code); put("message", message) }
    }

    private fun ok(id: JsonElement, result: JsonElement) = buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", result) }

    /** The reply to one JSON-RPC message; null for a notification. */
    private fun answer(m: JsonObject): JsonElement? {
        val id = m["id"] ?: return null
        val method = m["method"]?.jsonPrimitive?.content ?: return error(id, -32600, "Invalid request")
        val params = m["params"] as? JsonObject ?: JsonObject(emptyMap())
        if (method == "initialize") return ok(id, buildJsonObject {
            put("protocolVersion", params["protocolVersion"]?.jsonPrimitive?.content ?: "2025-06-18")
            putJsonObject("capabilities") { putJsonObject("tools") {} }
            putJsonObject("serverInfo") { put("name", "tadtor"); put("version", "0.3") }
            put(
                "instructions",
                "Tadtor is a video editor open on this computer. Edits happen live in its window and each tool call is one undo step. " +
                    "Start with list_projects and open_project (or create_video_project), then get_timeline. Times are timeline seconds. " +
                    "For subtitles: auto_subtitle, poll subtitle_status, then proofread with get_timeline and edit_subtitles (fix misheard words, names and punctuation; keep lines short). " +
                    "Use render_frame to look at the result.",
            )
        })
        if (method == "ping") return ok(id, JsonObject(emptyMap()))
        if (method == "tools/list") return ok(id, buildJsonObject {
            putJsonArray("tools") {
                for (t in agentTools) add(buildJsonObject { put("name", t.name); put("description", t.description); put("inputSchema", t.schema) })
            }
        })
        if (method == "tools/call") {
            val name = params["name"]?.jsonPrimitive?.content ?: return error(id, -32602, "Missing tool name")
            if (agentTools.none { it.name == name }) return error(id, -32602, "Unknown tool: $name")
            val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
            val result = runBlocking(Dispatchers.Swing) { callTool(name, args, scope) }
            return ok(id, result.toMcp())
        }
        return error(id, -32601, "Method not found: $method")
    }
}

actual fun mcpEndpoint() = "http://127.0.0.1:$MCP_PORT/mcp"

actual fun mcpBridge(): List<String>? = System.getProperty("jpackage.app-path")?.let { listOf(it, "--mcp") }
