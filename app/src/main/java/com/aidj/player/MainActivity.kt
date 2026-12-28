package com.aidj.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.launch

private val Bg = Color(0xFF080808)
private val Panel = Color(0xFF171717)
private val Gold = Color(0xFFFFC857)
private val Muted = Color(0xFFAAAAAA)

data class Track(val uri: Uri, val title: String, val bpm: Int? = null)

class MainActivity : ComponentActivity() {
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Bg, surface = Panel, primary = Gold,
                onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White
            )) {
                DJScreen(player = requireNotNull(player))
            }
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}

@Composable
private fun DJScreen(player: ExoPlayer) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var tracks by remember { mutableStateOf(listOf<Track>()) }
    var current by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var autoDj by remember { mutableStateOf(true) }
    var beat by remember { mutableStateOf("Deep Bass") }
    var beatLevel by remember { mutableFloatStateOf(0.35f) }
    var analyzing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun tempoOrder(items: List<Track>, start: Int): List<Track> {
        if (items.isEmpty()) return items
        val remaining = items.toMutableList()
        val first = remaining.removeAt(start.coerceIn(0, remaining.lastIndex))
        val ordered = mutableListOf(first)
        var bpm = first.bpm
        while (remaining.isNotEmpty()) {
            val next = if (bpm == null) remaining.firstOrNull { it.bpm != null } ?: remaining.first()
            else remaining.filter { it.bpm != null }.minByOrNull { kotlin.math.abs((it.bpm ?: bpm) - bpm) } ?: remaining.first()
            ordered.add(next)
            remaining.remove(next)
            if (next.bpm != null) bpm = next.bpm
        }
        return ordered
    }

    fun loadAndPlay(items: List<Track>, start: Int) {
        if (items.isEmpty()) return
        val safeIndex = start.coerceIn(0, items.lastIndex)
        val ordered = if (autoDj) tempoOrder(items, safeIndex) else items
        tracks = ordered
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.setMediaItems(ordered.map { MediaItem.fromUri(it.uri) }, 0, 0L)
        player.prepare()
        player.play()
        current = 0
        playing = true
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                current = player.currentMediaItemIndex.coerceAtLeast(0)
                playing = player.isPlaying
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(autoDj) { player.repeatMode = Player.REPEAT_MODE_OFF }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) { }
                val title = runCatching {
                    context.contentResolver.query(
                        uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Audio track"
                Track(uri, title)
            }
            scope.launch {
                analyzing = true
                val merged = (tracks + added).distinctBy { it.uri }
                val analyzed = merged.map { track ->
                    if (track.bpm != null) track else track.copy(bpm = AudioBpmAnalyzer.analyze(context, track.uri))
                }
                tracks = analyzed
                analyzing = false
                loadAndPlay(analyzed, if (analyzed.size == added.size) 0 else current)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GraphicEq, null, tint = Gold, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(9.dp))
            Text("AI DJ PLAYER", color = Gold, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            Text("BETA", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AUTO DJ", color = Gold, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.height(10.dp))
                Icon(Icons.Default.Album, null, tint = Gold, modifier = Modifier.size(68.dp))
                Text(tracks.getOrNull(current)?.title ?: "İlk mahnını əlavə et",
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(if (playing) "Səslənir" else "Hazırdır", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { player.seekToPreviousMediaItem(); player.play() },
                        enabled = tracks.isNotEmpty()) { Icon(Icons.Default.SkipPrevious, null) }
                    FilledIconButton(onClick = {
                        if (player.isPlaying) player.pause()
                        else if (tracks.isNotEmpty()) {
                            if (player.mediaItemCount == 0) loadAndPlay(tracks, current)
                            else player.play()
                        }
                    }, modifier = Modifier.size(58.dp)) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null,
                            modifier = Modifier.size(32.dp))
                    }
                    IconButton(onClick = { player.seekToNextMediaItem(); player.play() },
                        enabled = tracks.isNotEmpty()) { Icon(Icons.Default.SkipNext, null) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto DJ – BPM və ritmə görə ardıcıllıq", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoDj, onCheckedChange = { autoDj = it })
                }
                Button(onClick = { player.seekToNextMediaItem(); player.play() },
                    enabled = tracks.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    Text("ATLA  /  NÖVBƏTİ MAHNI")
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        YouTubeSection()
        Spacer(Modifier.height(14.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("BEAT MIXER", color = Gold, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Deep Bass", "Drum", "Club", "House").forEach { name ->
                        FilterChip(selected = beat == name, onClick = { beat = name },
                            label = { Text(name, fontSize = 10.sp) })
                    }
                }
                Text("Miks səviyyəsi • ${(beatLevel * 100).toInt()}%", color = Muted, fontSize = 11.sp)
                Slider(value = beatLevel, onValueChange = { beatLevel = it })
                Text("BPM analizi cihazda aparılır. Bu sürgü yalnız interfeys parametridir.",
                    color = Muted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("MƏNİM PLAYLIST-İM", color = Gold, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                Icon(Icons.Default.Add, null)
                Text(" MP3 əlavə et")
            }
        }
        if (analyzing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Mahnılar analiz edilir, BPM hesablanır…", color = Gold, fontSize = 12.sp)
        }
        if (tracks.isEmpty()) {
            Box(Modifier.height(150.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Telefondan MP3 mahnılar əlavə et", color = Muted)
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
                itemsIndexed(tracks) { index, track ->
                    ListItem(
                        headlineContent = { Text(track.title, maxLines = 1) },
                        supportingContent = { Text(listOfNotNull(if (index == current) "Hazırda səslənir" else "Playlist", track.bpm?.let { "${it} BPM" } ?: "BPM tapılmadı").joinToString(" • ")) },
                        leadingContent = {
                            Icon(Icons.Default.MusicNote, null, tint = if (index == current) Gold else Muted)
                        },
                        modifier = Modifier.clickable {
                            loadAndPlay(tracks, index)
                        }.background(if (index == current) Panel else Bg)
                    )
                }
            }
        }
        Text("Auto DJ mahnıları analiz edir və BPM yaxınlığına görə ardıcıllıq qurur. Bu, tam beatmatching deyil.",
            color = Muted, fontSize = 9.sp)
    }
}

@Composable
private fun YouTubeSection() {
    var searchText by remember { mutableStateOf("") }
    var searchUrl by remember { mutableStateOf<String?>(null) }
    var videoUrl by remember { mutableStateOf("") }
    var videoId by remember { mutableStateOf<String?>(null) }
    var youtubeQueue by remember { mutableStateOf(listOf<String>()) }
    var message by remember { mutableStateOf("YouTube-da axtar və video linkini bura yapışdır.") }

    fun addYoutubeVideo(id: String) {
        if (videoId == null) {
            videoId = id
            message = "Video başladı. Növbəti mahnıları da seçə bilərsən."
        } else if (id != videoId && id !in youtubeQueue) {
            youtubeQueue = youtubeQueue + id
            message = "Növbəyə əlavə edildi. Növbədə: ${youtubeQueue.size} mahnı."
        }
    }

    fun playNextYoutubeVideo() {
        if (youtubeQueue.isNotEmpty()) {
            videoId = youtubeQueue.first()
            youtubeQueue = youtubeQueue.drop(1)
            message = "Növbəti mahnı başladılır..."
        } else {
            message = "Mahnı bitdi. Növbədə başqa mahnı yoxdur; axtarışdan mahnı əlavə et."
        }
    }

    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PlayCircle, null, tint = Gold)
                Spacer(Modifier.width(8.dp))
                Text("YOUTUBE", color = Gold, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = searchText, onValueChange = { searchText = it },
                    modifier = Modifier.weight(1f), singleLine = true,
                    label = { Text("Mahnı / ifaçı axtar") })
                Spacer(Modifier.width(6.dp))
                Button(onClick = {
                    if (searchText.isNotBlank()) {
                        searchUrl = "https://www.youtube.com/results?search_query=" + Uri.encode(searchText)
                        message = "Axtarış nəticələri açılır. İlk videonu seç, sonra başqalarını növbəyə əlavə et."
                    }
                }, enabled = searchText.isNotBlank()) { Text("Axtar") }
            }
            OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("YouTube video linki") },
                placeholder = { Text("https://www.youtube.com/watch?v=...") })
            Button(onClick = {
                val id = extractYouTubeId(videoUrl)
                if (id != null) {
                    addYoutubeVideo(id)
                } else {
                    message = "Düzgün YouTube video linki daxil et."
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = videoUrl.isNotBlank()) {
                Text("VİDEONU TƏTBİQ DAXİLİNDƏ AÇ")
            }
            Text(message, color = Muted, fontSize = 11.sp)
            searchUrl?.let { url ->
                YouTubeSearchWebView(
                    url = url,
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    onVideoSelected = { id -> addYoutubeVideo(id) }
                )
            }
            videoId?.let { id -> YouTubeEmbed(videoId = id, onEnded = { playNextYoutubeVideo() }) }
            if (youtubeQueue.isNotEmpty()) {
                Text("Növbədə ${youtubeQueue.size} mahnı var", color = Gold, fontSize = 12.sp)
            }
            Text("Qeyd: YouTube videosu rəsmi pleyerdə görüntü ilə oynayır. YouTube qaydalarına görə videonu gizlədib yalnız fon səsi kimi işlətmək mümkün deyil.",
                color = Muted, fontSize = 10.sp)
        }
    }
}

private fun extractYouTubeId(input: String): String? {
    val value = input.trim()
    if (value.length == 11 && value.all { it.isLetterOrDigit() || it == '_' || it == '-' }) return value
    return try {
        val uri = Uri.parse(value)
        when {
            uri.host?.lowercase()?.endsWith("youtu.be") == true -> uri.lastPathSegment
            uri.host?.lowercase()?.let { it == "youtube.com" || it.endsWith(".youtube.com") } == true -> {
                uri.getQueryParameter("v") ?: run {
                    val parts = uri.pathSegments
                    val marker = parts.indexOfFirst { it == "embed" || it == "shorts" || it == "live" }
                    if (marker >= 0 && marker + 1 < parts.size) parts[marker + 1] else null
                }
            }
            else -> null
        }?.takeIf { it.length == 11 && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '-' } }
    } catch (_: Exception) { null }
}

@Composable
private fun YouTubeEmbed(videoId: String, onEnded: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentOnEnded by rememberUpdatedState(onEnded)
    val appReferer = "https://www.youtube.com"
    val html = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
        <body style="margin:0;background:#000">
        <div id="player"></div>
        <script>
          var tag=document.createElement('script');
          tag.src="https://www.youtube.com/iframe_api";
          document.head.appendChild(tag);
          var player;
          function onYouTubeIframeAPIReady() {
            player = new YT.Player('player', {
              width:'100%', height:'270', videoId:'$videoId',
              playerVars:{playsinline:1,rel:0,autoplay:1,enablejsapi:1,origin:'https://www.youtube.com'},
              events:{onStateChange:function(event) {
                if(event.data === YT.PlayerState.ENDED) {
                  if(window.AndroidBridge) window.AndroidBridge.onVideoEnded();
                }
              }}
            });
          }
        </script></body></html>
    """.trimIndent()

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(270.dp),
        factory = { viewContext ->
            WebView(viewContext).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webChromeClient = WebChromeClient()
                webViewClient = android.webkit.WebViewClient()
                addJavascriptInterface(object {
                    @android.webkit.JavascriptInterface
                    fun onVideoEnded() {
                        currentOnEnded()
                    }
                }, "AndroidBridge")
                tag = videoId
                loadDataWithBaseURL("https://www.youtube.com/", html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            if (webView.tag != videoId) {
                webView.tag = videoId
                val nextHtml = html
                webView.loadDataWithBaseURL("https://www.youtube.com/", nextHtml, "text/html", "UTF-8", null)
            }
        }
    )
}

@Composable
private fun YouTubeSearchWebView(
    url: String,
    modifier: Modifier = Modifier,
    onVideoSelected: (String) -> Unit
) {
    val currentOnVideoSelected by rememberUpdatedState(onVideoSelected)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                webChromeClient = WebChromeClient()
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: android.webkit.WebResourceRequest
                    ): Boolean {
                        val selectedId = extractYouTubeId(request.url.toString())
                        if (selectedId != null) {
                            currentOnVideoSelected(selectedId)
                            return true
                        }
                        return false
                    }

                    @Suppress("DEPRECATION")
                    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                        val selectedId = extractYouTubeId(url)
                        if (selectedId != null) {
                            currentOnVideoSelected(selectedId)
                            return true
                        }
                        return false
                    }
                }
                val appReferer = "https://www.youtube.com/"
                tag = url
                loadUrl(url, mapOf("Referer" to appReferer))
            }
        },
        update = { webView ->
            if (webView.tag != url) {
                webView.tag = url
                val appReferer = "https://www.youtube.com/"
                webView.loadUrl(url, mapOf("Referer" to appReferer))
            }
        }
    )
}
