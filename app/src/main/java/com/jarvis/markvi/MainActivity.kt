package com.jarvis.markvi

import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

private val Navy = Color(0xFF06111D)
private val Panel = Color(0xFF0B1D2B)
private val Cyan = Color(0xFF59D9FF)
private val Muted = Color(0xFF8AA9BB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisApp() }
    }
}

data class ChatMessage(val role: String, val content: String)

private object SecureStore {
    private const val PREF = "jarvis_secure"
    private const val KEY = "openrouter_key"
    private const val ALIAS = "jarvis_mark_vi_aes"

    private fun secretKey(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    fun save(context: android.content.Context, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        val packed = cipher.iv + encrypted
        val encoded = Base64.encodeToString(packed, Base64.NO_WRAP)
        context.getSharedPreferences(PREF, 0).edit().putString(KEY, encoded).apply()
    }

    fun read(context: android.content.Context): String {
        val packedText = context.getSharedPreferences(PREF, 0).getString(KEY, null) ?: return ""
        return try {
            val packed = Base64.decode(packedText, Base64.NO_WRAP)
            val iv = packed.copyOfRange(0, 12)
            val encrypted = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        } catch (_: Exception) { "" }
    }
}

private object LocalMemory {
    fun load(context: android.content.Context): MutableList<ChatMessage> {
        val raw = context.getSharedPreferences("jarvis_memory", 0).getString("history", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { i ->
                val item = arr.getJSONObject(i)
                ChatMessage(item.getString("role"), item.getString("content"))
            }
        } catch (_: Exception) { mutableListOf() }
    }

    fun save(context: android.content.Context, messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(80).forEach {
            arr.put(JSONObject().put("role", it.role).put("content", it.content))
        }
        context.getSharedPreferences("jarvis_memory", 0).edit().putString("history", arr.toString()).apply()
    }
}

private fun postJson(endpoint: String, headers: Map<String, String>, body: JSONObject): String {
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 90000
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    return try {
        connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        val text = stream.bufferedReader().use { it.readText() }
        if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}: ${text.take(500)}")
        text
    } finally { connection.disconnect() }
}

@Composable
private fun JarvisApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(LocalMemory.load(context)) }
    var input by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(SecureStore.read(context)) }
    var model by remember { mutableStateOf("openai/gpt-4o-mini") }
    var status by remember { mutableStateOf("SYSTEM STANDBY") }
    var busy by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(apiKey.isBlank()) }
    var keyDraft by remember { mutableStateOf("") }
    var modelDraft by remember { mutableStateOf(model) }
    var mcpUrl by remember { mutableStateOf("") }
    var mcpResult by remember { mutableStateOf("") }
    var showMcp by remember { mutableStateOf(false) }

    fun send() {
        val prompt = input.trim()
        if (prompt.isEmpty() || busy) return
        if (apiKey.isBlank()) { showSettings = true; return }
        input = ""
        val updated = messages.toMutableList().apply { add(ChatMessage("user", prompt)) }
        messages = updated
        LocalMemory.save(context, updated)
        busy = true
        status = "PROCESSING"
        scope.launch {
            try {
                val answer = withContext(Dispatchers.IO) {
                    val history = JSONArray()
                    history.put(JSONObject().put("role", "system").put(
                        "content", "You are J.A.R.V.I.S., a precise, calm and helpful AI assistant. Be honest about actions and limitations. Do not claim to control the device unless an authorized integration actually does so."
                    ))
                    updated.takeLast(24).forEach { history.put(JSONObject().put("role", it.role).put("content", it.content)) }
                    val body = JSONObject().put("model", model).put("messages", history).put("temperature", 0.7)
                    val response = JSONObject(postJson(
                        "https://openrouter.ai/api/v1/chat/completions",
                        mapOf("Authorization" to "Bearer $apiKey", "HTTP-Referer" to "https://github.com/seifhaytham275-star/J.A.R.V.I.S-MARK-VI", "X-Title" to "JARVIS MARK VI Android"),
                        body
                    ))
                    response.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                }
                val finalMessages = messages.toMutableList().apply { add(ChatMessage("assistant", answer)) }
                messages = finalMessages
                LocalMemory.save(context, finalMessages)
                status = "SYSTEM ONLINE"
            } catch (e: Exception) {
                messages = messages.toMutableList().apply { add(ChatMessage("assistant", "Connection error: ${e.message ?: "Unknown error"}")) }
                status = "CONNECTION ERROR"
            } finally { busy = false }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan, background = Navy, surface = Panel,
        onBackground = Color(0xFFE5F6FF), onSurface = Color(0xFFE5F6FF)
    )) {
        Column(Modifier.fillMaxSize().background(Navy).statusBarsPadding().navigationBarsPadding().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("J.A.R.V.I.S.", color = Cyan, fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("MARK VI  •  PERSONAL INTELLIGENCE", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                }
                IconButton(onClick = { keyDraft = ""; modelDraft = model; showSettings = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Cyan)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).background(if (busy) Color(0xFFFFC857) else Color(0xFF50E3A4), RoundedCornerShape(50)))
                Spacer(Modifier.width(9.dp))
                Text(status, color = Muted, fontSize = 11.sp, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showMcp = true }) { Text("MCP", color = Cyan) }
            }
            Spacer(Modifier.height(10.dp))
            if (messages.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("◉", color = Cyan, fontSize = 72.sp)
                    Text("AT YOUR SERVICE", color = Cyan, letterSpacing = 3.sp, fontSize = 13.sp)
                    Text("Open a conversation with JARVIS.", color = Muted, modifier = Modifier.padding(top = 8.dp))
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = false, contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(messages) { message ->
                        val isUser = message.role == "user"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
                            Column(Modifier.fillMaxWidth(0.88f).padding(vertical = 5.dp)
                                .background(if (isUser) Color(0xFF10364A) else Panel, RoundedCornerShape(13.dp)).padding(12.dp)) {
                                Text(if (isUser) "YOU" else "J.A.R.V.I.S.", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Spacer(Modifier.height(5.dp))
                                Text(message.content, color = Color(0xFFE5F6FF), fontSize = 14.sp, lineHeight = 20.sp)
                            }
                        }
                    }
                    if (busy) item { Text("JARVIS IS THINKING…", color = Cyan, fontSize = 11.sp, modifier = Modifier.padding(10.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).padding(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    decorationBox = { inner -> if (input.isEmpty()) Text("Transmit a message…", color = Muted); inner() }
                )
                IconButton(onClick = { send() }, enabled = !busy) { Icon(Icons.Default.Send, contentDescription = "Send", tint = Cyan) }
            }
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { if (apiKey.isNotBlank()) showSettings = false },
                title = { Text("INITIALISE J.A.R.V.I.S.", color = Cyan) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Add your OpenRouter key once. It is encrypted on this device.", color = Muted, fontSize = 12.sp)
                        OutlinedTextField(keyDraft, { keyDraft = it }, label = { Text("OpenRouter API key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        OutlinedTextField(modelDraft, { modelDraft = it }, label = { Text("Model ID") }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (keyDraft.isNotBlank()) { SecureStore.save(context, keyDraft); apiKey = keyDraft }
                        if (modelDraft.isNotBlank()) model = modelDraft.trim()
                        showSettings = false
                    }) { Text("SAVE", color = Cyan) }
                },
                dismissButton = { if (apiKey.isNotBlank()) TextButton(onClick = { showSettings = false }) { Text("CANCEL") } },
                containerColor = Panel
            )
        }

        if (showMcp) {
            AlertDialog(
                onDismissRequest = { showMcp = false },
                title = { Text("MCP REMOTE SERVER", color = Cyan) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Connect to an MCP Streamable HTTP endpoint. Android cannot launch local stdio server processes.", color = Muted, fontSize = 12.sp)
                        OutlinedTextField(mcpUrl, { mcpUrl = it }, label = { Text("https://server.example/mcp") }, singleLine = true)
                        if (mcpResult.isNotBlank()) Text(mcpResult, color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showMcp = false
                        scope.launch {
                            mcpResult = "Connecting…"
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    val init = JSONObject().put("jsonrpc", "2.0").put("id", 1)
                                        .put("method", "initialize")
                                        .put("params", JSONObject().put("protocolVersion", "2024-11-05")
                                            .put("capabilities", JSONObject()).put("clientInfo", JSONObject().put("name", "JARVIS MARK VI Android").put("version", "6.0.0")))
                                    val initialized = postJson(mcpUrl.trim(), mapOf("Accept" to "application/json, text/event-stream"), init)
                                    val list = JSONObject().put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list").put("params", JSONObject())
                                    val tools = postJson(mcpUrl.trim(), mapOf("Accept" to "application/json, text/event-stream"), list)
                                    "MCP endpoint responded. Tools response: " + tools.take(1200)
                                }
                                mcpResult = result
                            } catch (e: Exception) { mcpResult = "MCP connection failed: ${e.message}" }
                            showMcp = true
                        }
                    }) { Text("CONNECT & LIST TOOLS", color = Cyan) }
                },
                dismissButton = { TextButton(onClick = { showMcp = false }) { Text("CLOSE") } },
                containerColor = Panel
            )
        }
    }
}
