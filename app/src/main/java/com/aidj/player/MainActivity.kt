package com.aidj.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer

private val Bg = Color(0xFF080808)
private val Panel = Color(0xFF171717)
private val Gold = Color(0xFFFFC857)
private val Muted = Color(0xFFAAAAAA)

data class Track(val uri: Uri, val title: String)

class MainActivity : ComponentActivity() {
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Bg, surface = Panel, primary = Gold,
                onPrimary = Color.Black, onBackground = Color.White,
                onSurface = Color.White
            )) {
                DJScreen(
                    onPlayTrack = { tracks, index ->
                        val p = player ?: return@DJScreen
                        p.setMediaItems(tracks.map { MediaItem.fromUri(it.uri) }, index, 0L)
                        p.prepare()
                        p.play()
                    },
                    onToggle = { update ->
                        val exo = player ?: return@DJScreen
                        if (exo.isPlaying) exo.pause() else exo.play()
                        update(exo.isPlaying)
                    },
                    onNext = { player?.seekToNextMediaItem(); player?.play() },
                    onPrevious = { player?.seekToPreviousMediaItem(); player?.play() }
                )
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
private fun DJScreen(
    onPlayTrack: (List<Track>, Int) -> Unit,
    onToggle: ((Boolean) -> Unit) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    var tracks by remember { mutableStateOf(listOf<Track>()) }
    var playing by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(0) }
    var autoDj by remember { mutableStateOf(true) }
    var beat by remember { mutableStateOf("Deep Bass") }
    var beatLevel by remember { mutableFloatStateOf(0.35f) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { uri ->
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
                Track(uri, uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "Audio track")
            }
            tracks = (tracks + added).distinctBy { it.uri }
            if (tracks.isNotEmpty()) {
                current = 0
                onPlayTrack(tracks, 0)
                playing = true
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Bg).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GraphicEq, null, tint = Gold, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(9.dp))
            Text("AI DJ PLAYER", color = Gold, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            Text("BETA", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(22.dp))
        Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AUTO DJ", color = Gold, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.height(12.dp))
                Icon(Icons.Default.Album, null, tint = Gold, modifier = Modifier.size(76.dp))
                Text(
                    tracks.getOrNull(current)?.title ?: "İlk mahnını əlavə et",
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                )
                Text(if (playing) "Səslənir" else "Hazırdır", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, null) }
                    FilledIconButton(
                        onClick = { onToggle { playing = it } },
                        modifier = Modifier.size(62.dp)
                    ) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null,
                            modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = {
                        if (tracks.isNotEmpty()) current = (current + 1) % tracks.size
                        onNext()
                    }) { Icon(Icons.Default.SkipNext, null) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto DJ", color = Color.White)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoDj, onCheckedChange = { autoDj = it })
                }
                Text(
                    "Auto DJ aktiv olduqda növbəti mahnı siyahıdan davam edir.",
                    color = Muted, fontSize = 11.sp
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp)) {
                Text("BEAT MIXER", color = Gold, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("Deep Bass", "Drum", "Club", "House").forEach { name ->
                        FilterChip(selected = beat == name, onClick = { beat = name },
                            label = { Text(name, fontSize = 10.sp) })
                    }
                }
                Text("Ritm səviyyəsi", color = Muted, fontSize = 12.sp)
                Slider(value = beatLevel, onValueChange = { beatLevel = it })
                Text("Effekt seçimi: $beat", color = Muted, fontSize = 11.sp)
                Text("İlkin paneldir; real audio ritm qatı növbəti mərhələdə qoşulacaq.",
                    color = Muted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("MƏNİM PLAYLIST-İM", color = Gold, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                Icon(Icons.Default.Add, null)
                Text(" MP3 əlavə et")
            }
        }
        Spacer(Modifier.height(6.dp))
        if (tracks.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Telefondan MP3 mahnılar əlavə et", color = Muted)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(tracks) { index, track ->
                    ListItem(
                        headlineContent = { Text(track.title, maxLines = 1) },
                        supportingContent = { Text(if (index == current) "Hazırda seçilib" else "Playlist") },
                        leadingContent = {
                            Icon(Icons.Default.MusicNote, null,
                                tint = if (index == current) Gold else Muted)
                        },
                        modifier = Modifier.background(if (index == current) Panel else Bg)
                    )
                }
            }
        }
        Text("İlkin prototip • AI seçim və YouTube inteqrasiyası sonrakı mərhələdədir",
            color = Muted, fontSize = 9.sp)
    }
}
