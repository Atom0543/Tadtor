package app.tadtor

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.tadtor.video.Agent
import app.tadtor.video.VideoEditor
import app.tadtor.video.createVideoProject
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Drives the editor through the MCP endpoint the way an AI client does. */
class McpTest {
    private var next = 1

    // HttpClient, because HttpURLConnection silently drops an Origin header
    private val http = HttpClient.newHttpClient()

    private fun post(body: String, origin: String? = null): Pair<Int, String> {
        val b = HttpRequest.newBuilder(URI("http://127.0.0.1:$MCP_PORT/mcp")).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body))
        if (origin != null) b.header("Origin", origin)
        val r = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
        return r.statusCode() to r.body()
    }

    private fun rpc(method: String, params: String = "{}"): JsonObject {
        val (code, text) = post("""{"jsonrpc":"2.0","id":${next++},"method":"$method","params":$params}""")
        assertEquals(200, code, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    /** Calls a tool; returns its text and whether it failed. */
    private fun tool(name: String, args: String = "{}"): Pair<String, Boolean> {
        val r = rpc("tools/call", """{"name":"$name","arguments":$args}""")["result"]!!.jsonObject
        return r["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content to r["isError"]!!.jsonPrimitive.boolean
    }

    @Test
    fun aiEditsTheOpenProject() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        // with the installed Tadtor open, the port is its: never drive the person's own projects from a test
        if (!McpServer.start()) { println("skipped: another Tadtor holds port $MCP_PORT"); return@runBlocking }
        val init = rpc("initialize", """{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"1"}}""")
        assertEquals("2025-06-18", init["result"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)
        assertEquals(202, post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""").first)
        // a web page may not drive it
        assertEquals(403, post("""{"jsonrpc":"2.0","id":99,"method":"ping"}""", origin = "https://evil.example").first)
        val names = rpc("tools/list")["result"]!!.jsonObject["tools"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content }
        assertTrue("auto_subtitle" in names && "edit_subtitles" in names && "render_frame" in names, names.toString())
        // nothing open yet (an editor another test left behind does not count)
        Agent.link = null
        assertTrue(tool("get_timeline").second)

        val video = File("build/screens/mcp-clip.mp4")
        if (!video.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc=size=640x360:rate=30", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "4", "-pix_fmt", "yuv420p", "-shortest", video.path)))
        val meta = createVideoProject("AI", app.tadtor.video.ASPECT_16_9)
        ImageComposeScene(1536, 800, Density(1f)) { TadtorTheme(LANG_TH) { VideoEditor(meta, emptyList(), {}, {}) } }.use { scene ->
            repeat(20) { scene.render(it * 50_000_000L) }
            assertEquals(meta.id, Agent.link?.meta?.id)
            val (imported, bad) = tool("import_media", """{"paths":["${video.absolutePath.replace("\\", "\\\\")}"]}""")
            assertTrue(!bad, imported)
            assertEquals(1, Agent.link!!.doc().clips.size)
            tool("add_text", """{"text":"สวัสดี","at":0.5,"length":2,"y":200}""")
            val text = Agent.link!!.doc().overlays.single()
            assertEquals(200f, text.keys[0].y)
            // proofreading subtitles: add two, then fix one and delete the other, each call one undo step
            tool("edit_subtitles", """{"add":[{"at":0,"length":1.5,"text":"สวัสดีครับ"},{"at":1.5,"length":1,"text":"ผิด"}]}""")
            val subs = Agent.link!!.doc().subs
            assertEquals(2, subs.size)
            tool("edit_subtitles", """{"change":[{"id":"${subs[0].id}","text":"สวัสดีค่ะ"}],"delete":["${subs[1].id}"]}""")
            assertEquals(listOf("สวัสดีค่ะ"), Agent.link!!.doc().subs.map { it.text })
            tool("undo")
            assertEquals(2, Agent.link!!.doc().subs.size)
            tool("update_items", """{"changes":[{"id":"${text.id}","text":"แก้แล้ว","at":1}]}""")
            assertEquals("แก้แล้ว", Agent.link!!.doc().overlays.single().text?.text)
            val timeline = Json.parseToJsonElement(tool("get_timeline").first).jsonObject
            assertEquals(2, timeline["subtitles"]!!.jsonArray.size)
            // it can look at the result
            val frame = rpc("tools/call", """{"name":"render_frame","arguments":{"at":0.6}}""")["result"]!!.jsonObject["content"]!!.jsonArray
            assertEquals("image", frame[1].jsonObject["type"]!!.jsonPrimitive.content)
            val png = java.util.Base64.getDecoder().decode(frame[1].jsonObject["data"]!!.jsonPrimitive.content)
            File("build/screens/mcp-frame.png").writeBytes(png)
            assertTrue(png.size > 1000)
        }
        Store.deleteProject(meta.id)
    }
}
