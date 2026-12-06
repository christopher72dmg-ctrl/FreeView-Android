package ca.freeview.android

import android.app.Activity
import android.content.Intent
import android.content.Context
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
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
    val pageUrl: String,
    val source: String = "Internet Archive"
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
    var liveMode by remember { mutableStateOf(false) }
    var liveCatalog by remember { mutableStateOf(emptyList<VideoItem>()) }
    var playbackError by remember { mutableStateOf("") }
    var fullScreen by remember { mutableStateOf(false) }
    var activeSection by remember { mutableStateOf("videos") }
    val preferences = remember { context.getSharedPreferences("freeview_preferences", Context.MODE_PRIVATE) }
    var favoriteSiteIds by remember { mutableStateOf(preferences.getStringSet("favorite_sites", emptySet())?.toSet() ?: emptySet()) }
    var favoriteChannelIds by remember { mutableStateOf(preferences.getStringSet("favorite_channels", emptySet())?.toSet() ?: emptySet()) }
    fun toggleSiteFavorite(id: String) {
        val updated = favoriteSiteIds.toMutableSet()
        if (!updated.add(id)) updated.remove(id)
        favoriteSiteIds = updated
        preferences.edit().putStringSet("favorite_sites", updated).apply()
    }
    fun toggleChannelFavorite(id: String) {
        val updated = favoriteChannelIds.toMutableSet()
        if (!updated.add(id)) updated.remove(id)
        favoriteChannelIds = updated
        preferences.edit().putStringSet("favorite_channels", updated).apply()
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = "This stream could not be played. Try another channel."
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    DisposableEffect(fullScreen) {
        val activity = context as? Activity
        val decor = activity?.window?.decorView
        decor?.systemUiVisibility = if (fullScreen) (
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
        if (activeSection == "sites" || activeSection == "favorites") return
        query = term
        if (liveMode) {
            val q = term.lowercase().trim()
            results = liveCatalog.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.description.contains(q, ignoreCase = true)
            }
            message = if (results.isEmpty()) "No matching live channels. Try another search." else "${results.size} live channels found"
            scope.launch { listState.scrollToItem(0) }
            return
        }
        loading = true
        message = "Looking for playable videos…"
        (context as? ComponentActivity)?.lifecycleScope?.launch {
            try {
                val found = withContext(Dispatchers.IO) { FederatedSearch.search(term) }
                results = found
                message = if (found.isEmpty()) "No playable videos found. Try another search." else "${found.size} playable videos found"
                listState.scrollToItem(0)
            } catch (e: Exception) {
                results = emptyList()
                message = "Search unavailable. Check your internet connection and try again."
            } finally {
                loading = false
            }
        }
    }

    fun loadLiveTv() {
        liveMode = true
        query = ""
        if (liveCatalog.isNotEmpty()) {
            results = liveCatalog
            message = "${liveCatalog.size} free live channels loaded"
            return
        }
        loading = true
        message = "Finding free live channels…"
        (context as? ComponentActivity)?.lifecycleScope?.launch {
            try {
                val found = withContext(Dispatchers.IO) { FederatedSearch.liveTv() }
                liveCatalog = found
                results = found
                message = if (found.isEmpty()) "No live channels loaded. Try again later." else "${found.size} free live channels loaded"
                listState.scrollToItem(0)
            } catch (e: Exception) {
                results = emptyList()
                message = "Live TV sources are temporarily unavailable."
            } finally {
                loading = false
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Page, surface = Panel, primary = Accent,
        onBackground = Color.White, onSurface = Color.White
    )) {
        if (fullScreen && selected != null && playing) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    } },
                    modifier = Modifier.fillMaxSize()
                )
                Button(
                    onClick = { fullScreen = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) { Text("EXIT FULL SCREEN") }
                if (playbackError.isNotBlank()) {
                    Text(playbackError, color = Color.White,
                        modifier = Modifier.align(Alignment.BottomCenter).background(Panel).padding(14.dp))
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().background(Page).padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Free", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("View", color = Accent, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text("FIND SOMETHING TO WATCH", color = Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(when (activeSection) {
                            "sites" -> "Search streaming websites…"
                            "favorites" -> "Saved websites and channels"
                            else -> if (liveMode) "Search live channels…" else "Search movies, nature, science…"
                        }) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(query) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Accent, unfocusedBorderColor = Muted,
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White
                        )
                    )
                    Spacer(Modifier.width(7.dp))
                    Button(onClick = { search(query) }, enabled = !loading) { Text("SEARCH") }
                }
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val compactPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp)
                    if (activeSection == "videos") Button(onClick = { activeSection = "videos"; liveMode = false; results = emptyList(); message = "Search free videos to watch"; query = "" }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("VIDEOS", fontSize = 10.sp) }
                    else OutlinedButton(onClick = { activeSection = "videos"; liveMode = false; results = emptyList(); message = "Search free videos to watch"; query = "" }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("VIDEOS", fontSize = 10.sp) }
                    if (activeSection == "live") Button(onClick = { activeSection = "live"; loadLiveTv() }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("LIVE TV", fontSize = 10.sp) }
                    else OutlinedButton(onClick = { activeSection = "live"; loadLiveTv() }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("LIVE TV", fontSize = 10.sp) }
                    if (activeSection == "sites") Button(onClick = { activeSection = "sites"; liveMode = false; query = "" }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("WEBSITES", fontSize = 10.sp) }
                    else OutlinedButton(onClick = { activeSection = "sites"; liveMode = false; query = "" }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("WEBSITES", fontSize = 10.sp) }
                    if (activeSection == "favorites") Button(onClick = { activeSection = "favorites"; liveMode = false; if (liveCatalog.isEmpty()) loadLiveTv() }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("SAVED", fontSize = 10.sp) }
                    else OutlinedButton(onClick = { activeSection = "favorites"; liveMode = false; query = ""; if (liveCatalog.isEmpty()) loadLiveTv() }, modifier = Modifier.weight(1f), contentPadding = compactPadding) { Text("SAVED", fontSize = 10.sp) }
                }
                if (activeSection == "videos" && !liveMode) {
                    Spacer(Modifier.height(5.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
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

                if (selected != null && playing && activeSection != "sites" && activeSection != "favorites") {
                    val item = selected!!
                    Spacer(Modifier.height(7.dp))
                    Box(Modifier.fillMaxWidth().height(210.dp).background(Color.Black, RoundedCornerShape(8.dp))) {
                        AndroidView(
                            factory = { ctx -> PlayerView(ctx).apply {
                                this.player = player
                                useController = true
                            } },
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            OutlinedButton(onClick = { fullScreen = true }) { Text("FULL SCREEN") }
                            OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl)))
                            }) { Text("SOURCE") }
                        }
                        if (playbackError.isNotBlank()) {
                            Text(playbackError, color = Color.White,
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                    .background(Panel).padding(8.dp))
                        }
                    }
                    Text("NOW PLAYING: ${item.title}", color = Accent, fontSize = 11.sp,
                        maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                }

                Spacer(Modifier.height(6.dp))
                Text(message, color = Muted, fontSize = 11.sp)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent)
                Spacer(Modifier.height(5.dp))
                if (activeSection == "sites") {
                    StreamingDirectory(favoriteSiteIds, query, { toggleSiteFavorite(it) }, { address ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) }
                    }, modifier = Modifier.weight(1f))
                } else if (activeSection == "favorites") {
                    Column(Modifier.weight(1f)) {
                        StreamingDirectory(favoriteSiteIds, "", { toggleSiteFavorite(it) }, { address ->
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) }
                        }, onlyFavorites = true, modifier = Modifier.weight(1f))
                        Text("SAVED LIVE CHANNELS", color = Accent, fontSize = 11.sp)
                        val savedChannels = liveCatalog.filter { it.identifier in favoriteChannelIds }
                        if (savedChannels.isEmpty()) {
                            Text("Load Live TV once to refresh saved channel details.", color = Muted, fontSize = 10.sp)
                        } else {
                            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(savedChannels, key = { it.identifier }) { item ->
                                    VideoRow(item, true, { toggleChannelFavorite(item.identifier) }) {
                                        playbackError = ""
                                        selected = item
                                        playing = true
                                        val stream = item.streamUrl.lowercase()
                                        val mediaItem = if (stream.substringBefore("?").endsWith(".m3u8"))
                                            MediaItem.Builder().setUri(item.streamUrl).setMimeType(MimeTypes.APPLICATION_M3U8).build()
                                        else if (stream.substringBefore("?").endsWith(".mpd"))
                                            MediaItem.Builder().setUri(item.streamUrl).setMimeType(MimeTypes.APPLICATION_MPD).build()
                                        else MediaItem.fromUri(item.streamUrl)
                                        player.setMediaItem(mediaItem); player.prepare(); player.playWhenReady = true
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(results, key = { it.identifier }) { item ->
                            VideoRow(item, liveMode && item.identifier in favoriteChannelIds,
                                { toggleChannelFavorite(item.identifier) }) {
                                playbackError = ""
                                selected = item
                                playing = true
                                val stream = item.streamUrl.lowercase()
                                val mediaItem = when {
                                    stream.substringBefore("?").endsWith(".m3u8") ->
                                        MediaItem.Builder().setUri(item.streamUrl).setMimeType(MimeTypes.APPLICATION_M3U8).build()
                                    stream.substringBefore("?").endsWith(".mpd") ->
                                        MediaItem.Builder().setUri(item.streamUrl).setMimeType(MimeTypes.APPLICATION_MPD).build()
                                    else -> MediaItem.fromUri(item.streamUrl)
                                }
                                runCatching {
                                    player.setMediaItem(mediaItem); player.prepare(); player.playWhenReady = true
                                }.onFailure { playbackError = "This stream could not be opened. Try another channel." }
                            }
                        }
                    }
                }
                Text("Free-to-access sources • No subscriptions • Content remains hosted by its source",
                    color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun VideoRow(item: VideoItem, isFavorite: Boolean = false, onFavorite: () -> Unit = {}, onPlay: () -> Unit) {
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
            Text(item.source.uppercase(), color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            if (item.year.isNotBlank()) Text(item.year, color = Accent, fontSize = 11.sp)
            Text(item.description, color = Muted, fontSize = 11.sp, maxLines = 2)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (item.source == "LIVE TV") {
                Text(if (isFavorite) "★" else "☆", color = Accent, fontSize = 21.sp,
                    modifier = Modifier.clickable { onFavorite() }.padding(3.dp))
            }
            Text("▶", color = Accent, fontSize = 22.sp)
        }
    }
}

private object FederatedSearch {
    private val livePlaylists = listOf(
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/countries/ca.m3u",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/languages/en.m3u",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/categories/news.m3u",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/categories/documentary.m3u",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/categories/science.m3u",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/categories/music.m3u",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/categories/entertainment.m3u"
    )

    suspend fun liveTv(): List<VideoItem> = coroutineScope {
        livePlaylists.map { address ->
            async(Dispatchers.IO) {
                runCatching { parseM3u(get(address)) }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
            .distinctBy { it.streamUrl.substringBefore("?") }
            .sortedBy { it.title.lowercase() }
            .take(1200)
    }

    private fun parseM3u(playlist: String): List<VideoItem> {
        val output = mutableListOf<VideoItem>()
        var title = ""
        var logo = ""
        var group = ""
        for (raw in playlist.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val comma = line.indexOf(',')
                val metadata = if (comma >= 0) line.substring(0, comma) else line
                title = if (comma >= 0) line.substring(comma + 1).trim() else "Live channel"
                val attributes = Regex("([A-Za-z0-9_-]+)=\\\"([^\\\"]*)\\\"")
                    .findAll(metadata)
                    .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                logo = attributes["tvg-logo"].orEmpty()
                group = attributes["group-title"].orEmpty()
            } else if (line.isNotBlank() && !line.startsWith("#")) {
                val stream = line
                val lower = stream.lowercase()
                val isYoutube = lower.contains("youtube.com") || lower.contains("youtu.be") ||
                    lower.contains("youtube-nocookie.com")
                if (stream.startsWith("https://", ignoreCase = true) && !isYoutube) {
                    val host = runCatching { URL(stream).host }.getOrDefault("")
                    val details = listOf(group, host).filter { it.isNotBlank() }.joinToString(" · ")
                    output.add(
                        VideoItem(
                            "live:${stream.hashCode()}",
                            title.ifBlank { "Live channel" },
                            details,
                            "",
                            logo.takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty(),
                            stream,
                            if (host.isNotBlank()) "https://$host" else stream,
                            "LIVE TV"
                        )
                    )
                }
                title = ""
                logo = ""
                group = ""
            }
        }
        return output
    }

    suspend fun search(term: String): List<VideoItem> = coroutineScope {
        val jobs = listOf(
            async(Dispatchers.IO) { runCatching { archive(term) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { nasa(term) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { wikimedia(term) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { peertube(term) }.getOrDefault(emptyList()) }
        )
        jobs.awaitAll().flatten()
            .distinctBy { it.streamUrl.substringBefore("?") }
            .sortedByDescending { relevance(it, term) }
            .take(40)
    }

    private fun relevance(item: VideoItem, term: String): Int {
        val q = term.lowercase().trim()
        val title = item.title.lowercase()
        return when {
            title == q -> 100
            title.contains(q) -> 60
            q.split(Regex("\\s+")).count { it.length > 2 && title.contains(it) } > 0 -> 30
            else -> 0
        }
    }

    private fun archive(term: String): List<VideoItem> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val api = "https://archive.org/advancedsearch.php?q=mediatype%3Amovies%20AND%20(${encoded})&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&sort[]=downloads%20desc&rows=18&page=1&output=json"
        val docs = JSONObject(get(api)).getJSONObject("response").getJSONArray("docs")
        val output = mutableListOf<VideoItem>()
        for (i in 0 until docs.length()) {
            val doc = docs.getJSONObject(i)
            val id = doc.optString("identifier")
            if (id.isBlank()) continue
            try {
                val files = JSONObject(get("https://archive.org/metadata/$id")).optJSONArray("files") ?: continue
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
                val desc = description(doc.opt("description"))
                val stream = "https://archive.org/download/$id/${URLEncoder.encode(chosen, "UTF-8").replace("+", "%20")}"
                output.add(VideoItem(id, doc.optString("title", id).ifBlank { id }, desc,
                    doc.optString("year"), "https://archive.org/services/img/$id",
                    stream, "https://archive.org/details/$id", "Internet Archive"))
                if (output.size >= 10) break
            } catch (_: Exception) { }
        }
        return output
    }

    private fun nasa(term: String): List<VideoItem> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val root = JSONObject(get("https://images-api.nasa.gov/search?q=${encoded}&media_type=video&page_size=12"))
        val items = root.optJSONObject("collection")?.optJSONArray("items") ?: return emptyList()
        val output = mutableListOf<VideoItem>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val data = item.optJSONArray("data")?.optJSONObject(0) ?: continue
            val id = data.optString("nasa_id")
            if (id.isBlank()) continue
            try {
                val assets = JSONObject(get("https://images-api.nasa.gov/asset/${URLEncoder.encode(id, "UTF-8")}"))
                    .optJSONObject("collection")?.optJSONArray("items") ?: continue
                var stream = ""
                for (j in 0 until assets.length()) {
                    val href = assets.optJSONObject(j)?.optString("href") ?: continue
                    if (href.substringBefore("?").lowercase().endsWith(".mp4")) {
                        stream = href.replaceFirst("http://", "https://")
                        break
                    }
                }
                if (stream.isBlank()) continue
                val thumb = item.optJSONArray("links")?.optJSONObject(0)?.optString("href").orEmpty()
                output.add(VideoItem("nasa:$id", data.optString("title", "NASA video"),
                    data.optString("description").take(180), data.optString("date_created").take(4),
                    thumb, stream, "https://images.nasa.gov/details/$id", "NASA"))
            } catch (_: Exception) { }
        }
        return output
    }

    private fun wikimedia(term: String): List<VideoItem> {
        val encoded = URLEncoder.encode("filetype:video $term", "UTF-8")
        val api = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=${encoded}&gsrnamespace=6&gsrlimit=16&prop=imageinfo&iiprop=url%7Cmime&iiurlwidth=320&format=json"
        val pages = JSONObject(get(api)).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val output = mutableListOf<VideoItem>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.getJSONObject(keys.next())
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mime = info.optString("mime").lowercase()
            if (!mime.startsWith("video/")) continue
            val stream = info.optString("url")
            if (stream.isBlank() || !(stream.endsWith(".webm", true) || stream.endsWith(".ogv", true))) continue
            val title = page.optString("title").removePrefix("File:")
            val thumb = info.optString("thumburl")
            output.add(VideoItem("commons:${page.optString("pageid")}", title,
                "Wikimedia Commons video", "", thumb, stream,
                "https://commons.wikimedia.org/wiki/${URLEncoder.encode(page.optString("title"), "UTF-8")}",
                "Wikimedia Commons"))
            if (output.size >= 8) break
        }
        return output
    }

    private fun peertube(term: String): List<VideoItem> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val root = JSONObject(get("https://peertube.cpy.re/api/v1/search/videos?search=${encoded}&count=12&sort=-views"))
        val data = root.optJSONArray("data") ?: return emptyList()
        val output = mutableListOf<VideoItem>()
        for (i in 0 until data.length()) {
            val video = data.optJSONObject(i) ?: continue
            val files = video.optJSONArray("files") ?: continue
            var stream = ""
            for (j in 0 until files.length()) {
                val file = files.optJSONObject(j) ?: continue
                val candidate = file.optString("fileUrl")
                if (candidate.startsWith("https://")) { stream = candidate; break }
            }
            if (stream.isBlank()) continue
            val uuid = video.optString("uuid")
            val base = video.optString("url").takeIf { it.startsWith("https://") }
                ?: "https://peertube.cpy.re/videos/watch/$uuid"
            val thumbPath = video.optString("thumbnailPath")
            val thumb = if (thumbPath.startsWith("http")) thumbPath else "https://peertube.cpy.re$thumbPath"
            output.add(VideoItem("peertube:$uuid", video.optString("name", "PeerTube video"),
                video.optString("description").take(180), video.optString("publishedAt").take(4),
                thumb, stream, base, "PeerTube"))
        }
        return output
    }

    private fun description(value: Any?): String = when (value) {
        is String -> value
        is org.json.JSONArray -> if (value.length() > 0) value.optString(0) else ""
        else -> ""
    }.replace(Regex("<[^>]*>"), "").take(180)

    private fun get(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 9000
        connection.readTimeout = 12000
        connection.setRequestProperty("User-Agent", "FreeViewAndroid/0.2 (free video discovery)")
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }
}
