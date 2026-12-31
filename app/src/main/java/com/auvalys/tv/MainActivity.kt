package com.auvalys.tv

import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay

private data class Song(val uri: Uri, val title: String)
private data class UserPlaylist(val name: String, val songs: List<Song>)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AuvalysApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuvalysApp() {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(2400); showSplash = false }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<UserPlaylist>>(emptyList()) }
    var selectedPlaylist by remember { mutableIntStateOf(-1) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("LIBRARY") }
    var eqEnabled by remember { mutableStateOf(true) }
    var eqPreset by remember { mutableIntStateOf(0) }
    var eqNames by remember { mutableStateOf(listOf("Flat", "Bass Boost", "Pop", "Rock", "Jazz", "Classical")) }
    var eq by remember { mutableStateOf<Equalizer?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { uri ->
                runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                Song(uri, uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.replace('_', ' ')?.takeIf { it.isNotBlank() } ?: "Audio track")
            }
            songs = (songs + added).distinctBy { it.uri }
            if (currentIndex < 0 && songs.isNotEmpty()) currentIndex = 0
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentIndex = player.currentMediaItemIndex
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            eq?.release()
            player.release()
        }
    }

    LaunchedEffect(player.audioSessionId) {
        if (player.audioSessionId > 0) {
            runCatching {
                eq?.release()
                eq = Equalizer(0, player.audioSessionId).apply { enabled = eqEnabled }
                val e = eq
                if (e != null) {
                    val count = e.numberOfPresets.toInt()
                    if (count > 0) eqNames = (0 until count).map { e.getPresetName(it.toShort()) }
                }
            }
        }
    }
    LaunchedEffect(eqEnabled) { runCatching { eq?.enabled = eqEnabled } }
    LaunchedEffect(eqPreset) {
        runCatching {
            val e = eq
            if (e != null && e.numberOfPresets > 0) e.usePreset(eqPreset.coerceIn(0, e.numberOfPresets - 1).toShort())
        }
    }
    LaunchedEffect(speed) { runCatching { player.setPlaybackSpeed(speed) } }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFD7DCE4),
            secondary = Color(0xFF9BA7B8),
            background = Color(0xFF090B0F),
            surface = Color(0xFF151922),
            onPrimary = Color(0xFF11151B),
            onBackground = Color(0xFFF4F6FA),
            onSurface = Color(0xFFF4F6FA)
        )
    ) {
        Crossfade(targetState = showSplash, animationSpec = tween(650), label = "app-entry") { splash ->
            if (splash) {
                AuvalysSplash()
            } else Row(Modifier.fillMaxSize().background(Color(0xFF090B0F)).padding(28.dp)) {
            Column(Modifier.width(220.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AuvalysBrand()
                Spacer(Modifier.height(20.dp))
                listOf("LIBRARY", "PLAYLISTS", "EQUALIZER").forEach { tab ->
                    val chosen = activeTab == tab
                    Surface(
                        color = if (chosen) Color(0xFF303946) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp).clickable { activeTab = tab }.focusable()
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                            Text(tab, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, color = if (chosen) Color.White else Color(0xFF9AA4B2), letterSpacing = 1.2.sp)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("LOCAL MUSIC PLAYER", color = Color(0xFF667080), fontSize = 10.sp, letterSpacing = 1.sp)
            }
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                when (activeTab) {
                    "LIBRARY" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Your library", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                Text("${songs.size} tracks on this device", color = Color(0xFF8993A3))
                            }
                            Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("＋  ADD MUSIC") }
                        }
                        Spacer(Modifier.height(18.dp))
                        if (songs.isEmpty()) {
                            EmptyPanel("Your music starts here", "Add audio files from USB storage or your device.")
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(songs) { index, song ->
                                    SongRow(song, index == currentIndex, onClick = {
                                        currentIndex = index
                                        player.setMediaItems(songs.map { MediaItem.fromUri(it.uri) }, index, 0L)
                                        player.prepare()
                                        player.play()
                                    }, onFavorite = {
                                        if (selectedPlaylist in playlists.indices) {
                                            playlists = playlists.mapIndexed { i, p ->
                                                if (i == selectedPlaylist) p.copy(songs = (p.songs + song).distinctBy { it.uri }) else p
                                            }
                                        } else {
                                            val existing = playlists.indexOfFirst { it.name == "Favorites" }
                                            playlists = if (existing >= 0) playlists.mapIndexed { i, p ->
                                                if (i == existing) p.copy(songs = (p.songs + song).distinctBy { it.uri }) else p
                                            } else playlists + UserPlaylist("Favorites", listOf(song))
                                        }
                                    })
                                }
                            }
                        }
                    }
                    "PLAYLISTS" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Playlists", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                Text("Organize the music you love", color = Color(0xFF8993A3))
                            }
                            Button(onClick = { playlistName = ""; showCreatePlaylist = true }) { Text("＋  NEW PLAYLIST") }
                        }
                        Spacer(Modifier.height(18.dp))
                        if (playlists.isEmpty()) EmptyPanel("No playlists yet", "Create a playlist, then add tracks from your library.")
                        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(playlists) { index, list ->
                                Surface(
                                    color = if (selectedPlaylist == index) Color(0xFF303946) else Color(0xFF151922),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().clickable { selectedPlaylist = index }.focusable()
                                ) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(list.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                            Text("${list.songs.size} tracks", color = Color(0xFF8993A3), fontSize = 12.sp)
                                        }
                                        TextButton(onClick = {
                                            if (list.songs.isNotEmpty()) {
                                                val all = list.songs.map { MediaItem.fromUri(it.uri) }
                                                player.setMediaItems(all); player.prepare(); player.play()
                                                currentIndex = 0
                                            }
                                        }) { Text("PLAY") }
                                        TextButton(onClick = { playlists = playlists.filterIndexed { i, _ -> i != index }; if (selectedPlaylist == index) selectedPlaylist = -1 }) { Text("DELETE") }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (selectedPlaylist in playlists.indices) {
                            Text("Selected: ${playlists[selectedPlaylist].name}", color = Color(0xFFB7C0CC), fontWeight = FontWeight.Bold)
                            Text("Add the currently selected library track using the ＋ button on its row.", color = Color(0xFF8993A3), fontSize = 12.sp)
                        }
                    }
                    else -> {
                        Text("Equalizer", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("Audio effects depend on support from your TV or Android device.", color = Color(0xFF8993A3))
                        Spacer(Modifier.height(22.dp))
                        Surface(color = Color(0xFF151922), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Equalizer effect", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        Text(if (eq != null) "Device audio effect connected" else "Waiting for playback audio session", color = Color(0xFF8993A3), fontSize = 12.sp)
                                    }
                                    Switch(checked = eqEnabled, onCheckedChange = { eqEnabled = it })
                                }
                                Text("PRESETS", color = Color(0xFF8993A3), fontSize = 11.sp, letterSpacing = 2.sp)
                                LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    itemsIndexed(eqNames) { index, name ->
                                        Surface(
                                            color = if (eqPreset == index) Color(0xFF303946) else Color(0xFF202631),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().clickable { eqPreset = index }.focusable()
                                        ) { Text(name, Modifier.padding(14.dp), color = Color.White) }
                                    }
                                }
                                Text("Preset availability and sound may vary by TV hardware.", color = Color(0xFF8993A3), fontSize = 11.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                PlayerBar(
                    title = songs.getOrNull(currentIndex)?.title ?: "Nothing playing",
                    playing = playing,
                    speed = speed,
                    onPlay = {
                        if (player.isPlaying) player.pause()
                        else if (player.mediaItemCount > 0) player.play()
                        else if (songs.isNotEmpty()) {
                            player.setMediaItems(songs.map { MediaItem.fromUri(it.uri) })
                            player.prepare(); player.play(); currentIndex = 0
                        }
                    },
                    onNext = { if (player.mediaItemCount > 0) player.seekToNextMediaItem() },
                    onPrevious = { if (player.mediaItemCount > 0) player.seekToPreviousMediaItem() },
                    onSpeed = { speed = when (speed) { 0.5f -> 0.75f; 0.75f -> 1f; 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; else -> 0.5f } }
                )
            }
        }
        }
        if (showCreatePlaylist) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylist = false },
                title = { Text("Create playlist") },
                text = { OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text("Playlist name") }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        val clean = playlistName.trim()
                        if (clean.isNotEmpty()) {
                            playlists = playlists + UserPlaylist(clean, emptyList())
                            selectedPlaylist = playlists.lastIndex
                        }
                        showCreatePlaylist = false
                    }) { Text("CREATE") }
                },
                dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("CANCEL") } }
            )
        }
    }
}


@Composable
private fun AuvalysBrand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        AuvalysMark(Modifier.size(42.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("Auvalys", fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp, color = Color(0xFFF0F2F6))
            Text("MUSIC FOR YOUR TV", fontSize = 8.sp, letterSpacing = 1.8.sp, color = Color(0xFF8993A3))
        }
    }
}

@Composable
private fun AuvalysMark(modifier: Modifier = Modifier) {
    Box(
        modifier.background(Color(0xFF202833), RoundedCornerShape(13.dp))
            .border(1.dp, Color(0xFF46515F), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.width(3.dp).height(12.dp).background(Color(0xFF9BA9BA), RoundedCornerShape(4.dp)))
            Box(Modifier.width(3.dp).height(22.dp).background(Color(0xFFE4E9F0), RoundedCornerShape(4.dp)))
            Box(Modifier.width(3.dp).height(16.dp).background(Color(0xFFB7C2D0), RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
private fun AuvalysSplash() {
    val transition = rememberInfiniteTransition(label = "logo-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.94f, targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val glow by transition.animateFloat(
        initialValue = 0.28f, targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "glow"
    )
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    Box(Modifier.fillMaxSize().background(Color(0xFF090B0F)), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(700)) + scaleIn(initialScale = 0.82f, animationSpec = tween(850, easing = FastOutSlowInEasing))
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(
                    Modifier.size(118.dp).graphicsLayer(scaleX = pulse, scaleY = pulse)
                        .background(Color(0xFF18212B).copy(alpha = glow), RoundedCornerShape(32.dp))
                        .border(1.dp, Color(0xFF637184).copy(alpha = glow), RoundedCornerShape(32.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AuvalysMark(Modifier.size(88.dp))
                }
                Text("Auvalys", fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, color = Color(0xFFF0F2F6))
                Text("MUSIC FOR YOUR TV", fontSize = 10.sp, letterSpacing = 3.sp, color = Color(0xFF8993A3))
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, selected: Boolean, onClick: () -> Unit, onFavorite: () -> Unit) {
    Surface(color = if (selected) Color(0xFF303946) else Color(0xFF151922), shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).focusable()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (selected) "♫" else "♪", color = Color(0xFFB9C4D3), fontSize = 23.sp, modifier = Modifier.width(42.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text("LOCAL AUDIO", fontSize = 10.sp, color = Color(0xFF8993A3), letterSpacing = 1.sp)
            }
            TextButton(onClick = onFavorite) { Text("＋") }
            TextButton(onClick = onClick) { Text("PLAY") }
        }
    }
}

@Composable
private fun EmptyPanel(title: String, subtitle: String) {
    Surface(color = Color(0xFF151922), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().height(190.dp)) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("♫", fontSize = 38.sp, color = Color(0xFFB9C4D3))
            Spacer(Modifier.height(8.dp))
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF8993A3), fontSize = 12.sp)
        }
    }
}

@Composable
private fun PlayerBar(
    title: String, playing: Boolean, speed: Float,
    onPlay: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit, onSpeed: () -> Unit
) {
    Surface(color = Color(0xFF1B222D), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NOW PLAYING", fontSize = 9.sp, color = Color(0xFF8993A3), letterSpacing = 1.5.sp)
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onPrevious) { Text("◀|") }
            Button(onClick = onPlay) { Text(if (playing) "PAUSE" else "PLAY") }
            TextButton(onClick = onNext) { Text("|▶") }
            TextButton(onClick = onSpeed) { Text("${speed}x") }
        }
    }
}
