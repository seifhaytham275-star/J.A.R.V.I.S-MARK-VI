package com.jarvis.markvi

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val VybeBg = Color(0xFF090A12)
private val VybePanel = Color(0xFF171827)
private val VybeAlt = Color(0xFF22243A)
private val VybePurple = Color(0xFF9B7BFF)
private val VybeMint = Color(0xFF63D8C5)
private val VybeText = Color(0xFFF7F5FF)
private val VybeMuted = Color(0xFF9CA2B8)

private data class VybeTrack(
    val title: String,
    val artist: String,
    val uri: String? = null,
    val videoId: String? = null
)

@Composable
fun VybeMusicScreen(
    youtubeApiKey: String,
    onSaveApiKey: (String) -> Unit,
    onSendInsightsToJarvis: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("jarvis_vybe_music", 0) }
    var selectedTab by remember { mutableStateOf("Home") }
    var tracks by remember { mutableStateOf(loadVybeTracks(prefs)) }
    var currentTrack by remember { mutableStateOf<VybeTrack?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(youtubeApiKey) }
    var showSettings by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf(listOf<VybeTrack>()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf("") }
    var playCount by remember { mutableIntStateOf(prefs.getInt("play_count", 0)) }
    var history by remember { mutableStateOf(prefs.getString("history", "")?.lines()?.filter { it.contains("|") } ?: emptyList()) }
    var activeVideo by remember { mutableStateOf<String?>(null) }

    fun recordTrack(track: VybeTrack) {
        val row = "${track.title.replace("|", " ")}|${track.artist.replace("|", " ")}"
        history = (history + row).takeLast(200)
        prefs.edit().putString("history", history.joinToString("\n")).apply()
        playCount += 1
        prefs.edit().putInt("play_count", playCount).apply()
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val added = uris.map { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            VybeTrack(
                title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Local audio",
                artist = "On this device",
                uri = uri.toString()
            )
        }
        tracks = (tracks + added).distinctBy { it.uri }
        saveVybeTracks(prefs, tracks)
    }

    DisposableEffect(Unit) {
        onDispose { runCatching { player?.release() }; player = null }
    }

    fun playTrack(track: VybeTrack) {
        runCatching { player?.release() }
        player = null
        currentTrack = track
        activeVideo = track.videoId
        recordTrack(track)
        if (track.uri != null) {
            runCatching {
                player = MediaPlayer().apply {
                    setDataSource(context, Uri.parse(track.uri))
                    setOnPreparedListener { it.start(); playing = true }
                    setOnCompletionListener { playing = false }
                    prepareAsync()
                }
            }.onFailure { searchError = "This audio file could not be played: ${it.message ?: "unsupported format"}" }
        }
    }

    fun search() {
        if (searchText.isBlank()) { searchError = "Enter a song or artist."; return }
        if (apiKey.isBlank()) { showSettings = true; searchError = "Add your YouTube Data API key in JARVIS Music settings."; return }
        isSearching = true
        searchError = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) { searchVybeYouTube(searchText, apiKey) }
            searchResults = result.first
            searchError = result.second
            isSearching = false
        }
    }

    val topArtist = history.map { it.substringAfter("|", "Unknown") }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "Not enough data"
    val topTrack = history.map { it.substringBefore("|") }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "Not enough data"
    val insightText = buildString {
        appendLine("JARVIS MUSIC LISTENING INTELLIGENCE")
        appendLine("Total play sessions: $playCount")
        appendLine("Local tracks: ${tracks.size}")
        appendLine("Top artist: $topArtist")
        appendLine("Most played track: $topTrack")
        appendLine("Recent listening history:")
        history.takeLast(10).forEach { appendLine("- ${it.substringBefore("|")} — ${it.substringAfter("|")}") }
        append("These statistics only include playback started inside JARVIS Music.")
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = VybePurple, secondary = VybeMint, background = VybeBg, surface = VybePanel, onSurface = VybeText)) {
        Column(Modifier.fillMaxSize().background(VybeBg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("JARVIS MUSIC", color = VybeText, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                    Text("MARK XI • OFFLINE MUSIC", color = VybeMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                }
                IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "JARVIS Music settings", tint = VybeText) }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close VYBE", tint = VybeText) }
            }
            if (currentTrack != null) {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp), colors = CardDefaults.cardColors(containerColor = VybeAlt), shape = RoundedCornerShape(15.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GraphicEq, null, tint = VybePurple)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(currentTrack?.title.orEmpty(), color = VybeText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(currentTrack?.artist.orEmpty(), color = VybeMuted, fontSize = 10.sp)
                        }
                        if (currentTrack?.uri != null) IconButton(onClick = {
                            val p = player
                            if (p != null) { if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true } }
                        }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", tint = VybePurple) }
                        IconButton(onClick = { runCatching { player?.release() }; player = null; currentTrack = null; activeVideo = null; playing = false }) { Icon(Icons.Default.Close, "Stop", tint = VybeMuted) }
                    }
                }
            }
            ScrollableTabRow(selectedTabIndex = listOf("Home", "Search", "Library", "Insights").indexOf(selectedTab), containerColor = VybeBg, contentColor = VybePurple, edgePadding = 8.dp) {
                listOf("Home", "Search", "Library", "Insights").forEach { tab ->
                    Tab(selected = selectedTab == tab, onClick = { selectedTab = tab }, text = { Text(tab) })
                }
            }
            when (selectedTab) {
                "Home" -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF432C79), Color(0xFF1B1D38), Color(0xFF174A50))), RoundedCornerShape(24.dp)).padding(22.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text("YOUR SOUND. YOUR SPACE.", color = Color(0xFFD9CEFF), fontSize = 10.sp, letterSpacing = 2.sp)
                                Text("Your music.\nOne intelligent hub.", color = VybeText, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 35.sp)
                                Text("JARVIS Music is built into JARVIS MARK XI. Local audio plays offline.", color = Color(0xFFD3CDE3))
                                Button(onClick = { selectedTab = "Search" }, colors = ButtonDefaults.buttonColors(containerColor = VybePurple)) { Text("Explore music") }
                            }
                        }
                    }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { VybeMetric("LOCAL TRACKS", tracks.size.toString(), Modifier.weight(1f)); VybeMetric("PLAY SESSIONS", playCount.toString(), Modifier.weight(1f)) } }
                    item {
                        Card(Modifier.fillMaxWidth().clickable { audioPicker.launch(arrayOf("audio/*")) }, colors = CardDefaults.cardColors(containerColor = VybePanel)) {
                            Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AddCircle, null, tint = VybePurple, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) { Text("Import your music", color = VybeText, fontWeight = FontWeight.SemiBold); Text("Add audio files stored on your device", color = VybeMuted, fontSize = 11.sp) }
                                Icon(Icons.Default.ChevronRight, null, tint = VybeMuted)
                            }
                        }
                    }
                    item { Text("Your listening history is stored locally on this device.", color = VybeMuted, fontSize = 11.sp) }
                }
                "Search" -> Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text("DISCOVER MUSIC", color = VybeMuted, fontSize = 10.sp, letterSpacing = 2.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(searchText, { searchText = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Song, artist or album") })
                        IconButton(onClick = ::search, enabled = !isSearching) { Icon(Icons.Default.Search, "Search", tint = VybePurple) }
                    }
                    if (isSearching) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (searchError.isNotBlank()) Text(searchError, color = Color(0xFFFF9B9B), fontSize = 11.sp)
                    LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchResults) { track ->
                            Card(Modifier.fillMaxWidth().clickable { playTrack(track) }, colors = CardDefaults.cardColors(containerColor = VybePanel)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.PlayCircle, null, tint = VybePurple, modifier = Modifier.size(28.dp))
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(track.title, color = VybeText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = VybeMuted, fontSize = 11.sp)
                                    }
                                    Icon(Icons.Default.PlayArrow, null, tint = VybeText)
                                }
                            }
                        }
                    }
                }
                "Library" -> Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("MY LIBRARY", color = VybeText, fontSize = 25.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) { Icon(Icons.Default.Add, "Import audio", tint = VybePurple) }
                    }
                    if (tracks.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Import audio files to get started.", color = VybeMuted) }
                    else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tracks) { track ->
                            Card(Modifier.fillMaxWidth().clickable { playTrack(track) }, colors = CardDefaults.cardColors(containerColor = VybePanel)) {
                                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.MusicNote, null, tint = VybePurple)
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(track.title, color = VybeText, maxLines = 1); Text(track.artist, color = VybeMuted, fontSize = 11.sp) }
                                    Icon(Icons.Default.PlayArrow, null, tint = VybeText)
                                }
                            }
                        }
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("MUSIC INTELLIGENCE", color = VybeMuted, fontSize = 10.sp, letterSpacing = 2.sp); Text("Your listening", color = VybeText, fontSize = 27.sp, fontWeight = FontWeight.Bold) }
                    item { VybeMetric("TOTAL PLAY SESSIONS", playCount.toString(), Modifier.fillMaxWidth()) }
                    item { VybeMetric("LOCAL TRACKS", tracks.size.toString(), Modifier.fillMaxWidth()) }
                    item { VybeMetric("TOP ARTIST", topArtist, Modifier.fillMaxWidth()) }
                    item { VybeMetric("MOST PLAYED TRACK", topTrack, Modifier.fillMaxWidth()) }
                    item { Button(onClick = { onSendInsightsToJarvis(insightText) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = VybePurple)) { Icon(Icons.Default.Sync, null); Spacer(Modifier.width(8.dp)); Text("Share insights with JARVIS") } }
                    item { Text("Only playback started inside JARVIS Music is counted. No tracking of other apps.", color = VybeMuted, fontSize = 11.sp) }
                }
            }
            if (activeVideo != null) {
                Column(Modifier.fillMaxWidth().padding(12.dp).background(VybeAlt, RoundedCornerShape(14.dp)).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("OFFICIAL YOUTUBE PLAYER", color = VybeText, modifier = Modifier.weight(1f), fontSize = 10.sp); IconButton(onClick = { activeVideo = null }) { Icon(Icons.Default.Close, "Close player", tint = VybeText) } }
                    AndroidView(factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                            val html = "<!doctype html><html><body style='margin:0;background:#090a12'><div id='player'></div><script src='https://www.youtube.com/iframe_api'></script><script>let player;function onYouTubeIframeAPIReady(){player=new YT.Player('player',{height:'190',width:'100%',videoId:'$activeVideo',playerVars:{playsinline:1,rel:0},events:{onReady:function(e){e.target.playVideo();}}});}</script></body></html>"
                            loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
                        }
                    }, modifier = Modifier.fillMaxWidth().height(190.dp))
                    Text("YouTube playback uses the official embedded player. Online discovery requires internet; local audio remains available offline.", color = VybeMuted, fontSize = 10.sp)
                }
            }
        }
    }

    if (showSettings) AlertDialog(
        onDismissRequest = { showSettings = false },
        containerColor = VybePanel,
        title = { Text("JARVIS MUSIC SETTINGS", color = VybeText) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("YouTube Data API v3 key", color = VybeMuted)
            OutlinedTextField(apiKey, { apiKey = it }, singleLine = true, placeholder = { Text("Paste your restricted API key") })
            Text("The key is stored in JARVIS encrypted settings. Restrict it to YouTube Data API v3 in Google Cloud.", color = VybeMuted, fontSize = 10.sp)
        } },
        confirmButton = { TextButton(onClick = { onSaveApiKey(apiKey.trim()); showSettings = false }) { Text("SAVE", color = VybePurple) } },
        dismissButton = { TextButton(onClick = { showSettings = false }) { Text("CANCEL", color = VybeMuted) } }
    )
}

@Composable
private fun VybeMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = VybePanel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = VybeMuted, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(value, color = VybeText, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun loadVybeTracks(prefs: android.content.SharedPreferences): List<VybeTrack> = try {
    val array = JSONArray(prefs.getString("tracks", "[]") ?: "[]")
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        VybeTrack(o.optString("title"), o.optString("artist"), o.optString("uri").takeIf { it.isNotBlank() }, o.optString("videoId").takeIf { it.isNotBlank() })
    }
} catch (_: Exception) { emptyList() }

private fun saveVybeTracks(prefs: android.content.SharedPreferences, tracks: List<VybeTrack>) {
    val array = JSONArray()
    tracks.forEach { array.put(JSONObject().put("title", it.title).put("artist", it.artist).put("uri", it.uri ?: "").put("videoId", it.videoId ?: "")) }
    prefs.edit().putString("tracks", array.toString()).apply()
}

private fun searchVybeYouTube(query: String, key: String): Pair<List<VybeTrack>, String> = try {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = URL("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=20&q=$encoded&key=$key")
    val connection = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 20000; requestMethod = "GET" }
    try {
        val code = connection.responseCode
        val body = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) emptyList<VybeTrack>() to "YouTube search failed (HTTP $code). Check the API key and quota."
        else {
            val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
            val found = (0 until items.length()).mapNotNull { i ->
                val item = items.getJSONObject(i)
                val id = item.getJSONObject("id").optString("videoId")
                val snippet = item.getJSONObject("snippet")
                if (id.isBlank()) null else VybeTrack(snippet.optString("title"), snippet.optString("channelTitle"), videoId = id)
            }
            found to ""
        }
    } finally { connection.disconnect() }
} catch (e: Exception) { emptyList<VybeTrack>() to (e.message ?: "Could not reach YouTube.") }
