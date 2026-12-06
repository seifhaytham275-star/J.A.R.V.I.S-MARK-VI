package com.jarvis.markvi

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

/**
 * Remote MCP Streamable HTTP client.
 * Supports JSON and text/event-stream responses, session IDs, pagination,
 * tools/list and tools/call. Local stdio processes require a separate bridge.
 */
data class McpTool(
    val serverUrl: String,
    val name: String,
    val description: String,
    val inputSchema: JSONObject
)

class McpClient(
    private val endpoint: String,
    private val bearerToken: String = ""
) {
    private val ids = AtomicInteger(1)
    private var sessionId: String? = null
    private var protocolVersion = "2025-03-26"

    private fun request(method: String, params: JSONObject = JSONObject(), notification: Boolean = false): JSONObject? {
        val id = ids.getAndIncrement()
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", method)
            .put("params", params)
        if (!notification) body.put("id", id)

        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            setRequestProperty("MCP-Protocol-Version", protocolVersion)
            sessionId?.let { setRequestProperty("Mcp-Session-Id", it) }
            if (bearerToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $bearerToken")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 202 && notification) return null
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("MCP HTTP $code: ${raw.take(350)}")
            connection.getHeaderField("Mcp-Session-Id")?.let { sessionId = it }
            if (raw.isBlank()) return null
            val jsonText = if (raw.trimStart().startsWith("data:") || raw.contains("\nevent:") || raw.contains("\ndata:")) {
                raw.lineSequence().filter { it.startsWith("data:") }
                    .map { it.removePrefix("data:").trim() }
                    .firstOrNull { it.isNotBlank() && it != "[DONE]" }
                    ?: error("MCP returned an empty event stream")
            } else raw
            val parsed = JSONObject(jsonText)
            if (parsed.has("error")) error(parsed.optJSONObject("error")?.optString("message") ?: "MCP JSON-RPC error")
            return parsed.optJSONObject("result") ?: parsed
        } finally {
            connection.disconnect()
        }
    }

    fun connectAndListTools(): List<McpTool> {
        val init = request("initialize", JSONObject()
            .put("protocolVersion", protocolVersion)
            .put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "JARVIS MARK VI").put("version", "6.1.0")))
            ?: error("MCP initialization returned no result")
        protocolVersion = init.optString("protocolVersion", protocolVersion)
        request("notifications/initialized", notification = true)
        val result = mutableListOf<McpTool>()
        var cursor: String? = null
        do {
            val params = JSONObject()
            cursor?.let { params.put("cursor", it) }
            val page = request("tools/list", params) ?: error("MCP tools/list returned no result")
            val tools = page.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until tools.length()) {
                val item = tools.getJSONObject(i)
                result += McpTool(endpoint, item.getString("name"), item.optString("description"), item.optJSONObject("inputSchema") ?: JSONObject().put("type", "object"))
            }
            cursor = page.optString("nextCursor").takeIf { it.isNotBlank() }
        } while (cursor != null && result.size < 300)
        return result
    }

    fun callTool(name: String, arguments: JSONObject): JSONObject =
        request("tools/call", JSONObject().put("name", name).put("arguments", arguments))
            ?: JSONObject().put("isError", true).put("content", JSONArray().put(JSONObject().put("text", "Empty MCP response")))
}
