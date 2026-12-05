package ca.freeview.android

import android.app.Activity
import android.content.Intent
import android.view.View
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

private val Page = Color(0xFF101318)
private val Panel = Color(0xFF1C222B)
private val Accent = Color(0xFF66D9C2)
private val Muted = Color(0xFFADB7C4)

data class VideoItem(
    val identifier: String,
    val title: String,
    val description: String,
    val year: String,
    val thumbnail: String,
    val streamUrl: String,
    val pageUrl: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FreeViewApp() }
    }
}

@Composable
private fun FreeViewApp() {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<VideoItem>()) }
    var selected by remember { mutableStateOf<VideoItem?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Search free videos to watch") }
    var playing by remember { mutableStateOf(false) }
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) { onDispose { player.release() } }

    DisposableEffect(playing) {
        val activity = context as? Activity
        val decor = activity?.window?.decorView
        decor?.systemUiVisibility = if (playing) (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        ) else View.SYSTEM_UI_FLAG_VISIBLE
        onDispose { decor?.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE }
    }

    fun search(term: String) {
        if (term.isBlank()) return
        query = term
        loading = true
        message = "Looking for playable videos…"
        selected = null
        playing = false
        player.stop()
        (context as? ComponentActivity)?.lifecycleScope?.launch {
            try {
                val found = withContext(Dispatchers.IO) { ArchiveSearch.search(term) }
                results = found
                message = if (found.isEmpty()) "No playable videos found. Try another search." else "${found.size} playable videos found"
            } catch (e: Exception) {
                results = emptyList()
                message = "Search unavailable. Check your internet connection and try again."
            } finally {
                loading = false
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Page, surface = Panel, primary = Accent,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(
            Modifier.fillMaxSize().background(Page).then(if (playing) Modifier else Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
        ) {
            if (!playing) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Free", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("View", color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("FIND SOMETHING TO WATCH", color = Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search movies, nature, science…") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search(query) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent, unfocusedBorderColor = Muted,
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White
                    )
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { search(query) }, enabled = !loading) { Text("SEARCH") }
            }
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                listOf("Documentaries", "Nature", "Science", "History", "Space").forEach { category ->
                    SuggestionChip(
                        onClick = { search(category) },
                        label = { Text(category, fontSize = 11.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            labelColor = Accent, containerColor = Panel
                        )
                    )
                }
            }
            }
            Spacer(Modifier.height(8.dp))
            if (selected != null && playing) {
                val item = selected!!
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                this.player = player
                                useController = true
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = {
                            playing = false
                            player.pause()
                        }) { Text("BACK TO RESULTS") }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl)))
                        }) { Text("SOURCE PAGE") }
                    }
                }
            } else {
                Text(message, color = Muted, fontSize = 12.sp)
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent)
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(results, key = { it.identifier }) { item ->
                        VideoRow(item) {
                            selected = item
                            playing = true
                            player.setMediaItem(MediaItem.fromUri(item.streamUrl))
                            player.prepare()
                            player.playWhenReady = true
                        }
                    }
                }
            }
            if (!playing) {
                Text(
                    "Free-to-access sources • No subscriptions • Content remains hosted by its source",
                    color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoRow(item: VideoItem, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp))
            .clickable { onPlay() }.padding(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = item.thumbnail,
            contentDescription = null,
            modifier = Modifier.width(112.dp).height(70.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
            if (item.year.isNotBlank()) Text(item.year, color = Accent, fontSize = 11.sp)
            Text(item.description, color = Muted, fontSize = 11.sp, maxLines = 2)
        }
        Spacer(Modifier.width(8.dp))
        Text("▶", color = Accent, fontSize = 22.sp)
    }
}

private object ArchiveSearch {
    fun search(term: String): List<VideoItem> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val api = "https://archive.org/advancedsearch.php?q=mediatype%3Amovies%20AND%20(${encoded})&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&sort[]=downloads%20desc&rows=24&page=1&output=json"
        val root = JSONObject(get(api))
        val docs = root.getJSONObject("response").getJSONArray("docs")
        val output = mutableListOf<VideoItem>()
        for (i in 0 until docs.length()) {
            val doc = docs.getJSONObject(i)
            val id = doc.optString("identifier")
            if (id.isBlank()) continue
            try {
                val meta = JSONObject(get("https://archive.org/metadata/${id}"))
                val files = meta.optJSONArray("files") ?: continue
                var chosen = ""
                for (j in 0 until files.length()) {
                    val file = files.optJSONObject(j) ?: continue
                    val name = file.optString("name")
                    val lower = name.lowercase()
                    val format = file.optString("format").lowercase()
                    val playable = lower.endsWith(".mp4") || lower.endsWith(".m4v") ||
                        lower.endsWith(".webm") || lower.endsWith(".ogv")
                    val derivative = format.contains("mpeg4") || format.contains("webm") ||
                        format.contains("ogg video")
                    if ((playable || derivative) && !name.contains("__ia_thumb")) {
                        chosen = name
                        if (lower.endsWith(".mp4")) break
                    }
                }
                if (chosen.isBlank()) continue
                val title = doc.optString("title", id).ifBlank { id }
                val descRaw = doc.opt("description")
                val desc = when (descRaw) {
                    is String -> descRaw
                    is org.json.JSONArray -> if (descRaw.length() > 0) descRaw.optString(0) else ""
                    else -> ""
                }.replace(Regex("<[^>]*>"), "").take(180)
                val year = doc.optString("year")
                val stream = "https://archive.org/download/${id}/${URLEncoder.encode(chosen, "UTF-8").replace("+", "%20")}"
                output.add(VideoItem(
                    id, title, desc, year,
                    "https://archive.org/services/img/${id}",
                    stream, "https://archive.org/details/${id}"
                ))
                if (output.size >= 16) break
            } catch (_: Exception) {
                // Skip an item with incomplete metadata and continue with the rest.
            }
        }
        return output
    }

    private fun get(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 16000
        connection.setRequestProperty("User-Agent", "FreeViewAndroid/0.1 (free video discovery)")
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
