package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.memories.Memory
import io.github.drtron1c.cloudphotos.memories.MemorySoundtrack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import kotlinx.coroutines.delay
import kotlin.random.Random
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import io.github.drtron1c.cloudphotos.memories.MemoryMusic

/** Slideshow themes, as iPhone's Options › Themes. */
val SLIDESHOW_THEMES = listOf("classic" to "Classic", "kenburns" to "Ken Burns", "push" to "Push", "origami" to "Origami", "zoom" to "Zoom")

/**
 * Full-screen slideshow of the photos in an album, with optional Ken Burns pan-and-zoom. A
 * [memory] plays once, in order, with its title and a soundtrack.
 */
@OptIn(ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun SlideshowScreen(
    vm: MainViewModel,
    list: MediaList,
    startIndex: Int,
    level: Int = 1,
    memory: Memory? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val s = vm.settings
    val view = LocalView.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val window = view.context.findActivity()?.window
        val c = window?.let { WindowCompat.getInsetsController(it, view) }
        c?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            c?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val order = remember(list.key) {
        val n = list.count.coerceAtLeast(0)
        val start = startIndex.coerceIn(0, (n - 1).coerceAtLeast(0))
        if (n == 0) emptyList()
        else if (memory != null) (0 until n).toList()
        else if (s.slideshowShuffle) listOf(start) + (0 until n).filter { it != start }.shuffled()
        else (start until n).toList() + (0 until start).toList()
    }
    var position by remember { mutableIntStateOf(0) }
    var current by remember { mutableStateOf<Asset?>(null) }
    var paused by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(false) }
    // Bumped by the skip buttons to cut the current wait short.
    var skip by remember { mutableIntStateOf(0) }
    var direction by remember { mutableIntStateOf(1) }
    // Memories: title card first, music throughout, "the end" after the last photo.
    var showTitle by remember { mutableStateOf(memory != null) }
    var finished by remember { mutableStateOf(false) }
    var replay by remember { mutableIntStateOf(0) }
    // Options (iPhone's slideshow Options; a memory's ••• menu).
    var options by remember { mutableStateOf(false) }
    var memoryMenu by remember { mutableStateOf(false) }
    var editingTitle by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val theme = if (memory != null) "kenburns" else s.slideshowTheme
    // Music: a memory's own choice, or the slideshow's.
    val musicChoice = if (memory != null) vm.memoryMusicFor(memory) else s.slideshowMusic
    var musicOn by remember { mutableStateOf(true) }
    val music = remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    LaunchedEffect(musicChoice) {
        music.value?.release()
        music.value = null
        val uri = if (musicChoice == "none") null else MemorySoundtrack.uri(context, s, musicChoice)
        if (uri != null) {
            music.value = androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
                setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
                volume = 0f
                prepare()
                playWhenReady = musicOn
            }
        }
    }
    DisposableEffect(Unit) { onDispose { music.value?.release() } }
    // Fade the music in, follow pause / mute, fade out at the end.
    LaunchedEffect(music.value, paused, musicOn, finished, options) {
        val player = music.value ?: return@LaunchedEffect
        val target = if (musicOn && !paused && !finished) 0.85f else 0f
        if (target > 0f) player.playWhenReady = true
        val from = player.volume
        for (i in 1..15) { player.volume = from + (target - from) * i / 15f; delay(100) }
        if (target == 0f) player.playWhenReady = false
    }
    if (memory != null) {
        LaunchedEffect(replay) { showTitle = true; delay(3200); showTitle = false }
    }
    // Options and the memory menu pause the show while they're open.
    val held = paused || options || memoryMenu || editingTitle || confirmDelete
    KeyShortcuts(vm, level) { e ->
        when (e.keyCode) {
            android.view.KeyEvent.KEYCODE_ESCAPE -> { onClose(); true }
            android.view.KeyEvent.KEYCODE_SPACE -> { paused = !paused; true }
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> { direction = 1; skip++; true }
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> { direction = -1; skip++; true }
            else -> false
        }
    }

    // The photo on screen and the one leaving, with how far the change between them has got.
    var previous by remember { mutableStateOf<Asset?>(null) }
    var movingBy by remember { mutableIntStateOf(1) }
    val transition = remember { Animatable(1f) }
    var launchTransition by remember { mutableIntStateOf(0) }
    LaunchedEffect(launchTransition) {
        if (launchTransition > 0) {
            transition.animateTo(1f, tween(if (theme == "origami") 1100 else 900, easing = if (theme == "push") FastOutSlowInEasing else LinearEasing))
            previous = null
        }
    }
    val heldState = androidx.compose.runtime.rememberUpdatedState(held)
    fun heldNow() = heldState.value

    LaunchedEffect(order, skip, replay) {
        if (order.isEmpty()) {
            vm.toast("No photos to show"); onClose(); return@LaunchedEffect
        }
        // A skip button restarts this effect: move straight away in the chosen direction.
        if (skip > 0) position = Math.floorMod(position + direction, order.size)
        var misses = 0
        while (true) {
            val idx = order[position]
            list.ensure(idx)
            var a = list[idx]
            var tries = 0
            while (a == null && tries < 60) {
                delay(100); tries++; a = list[idx]
            }
            val image = a?.displayImage
            if (a == null || a.isVideo || image == null) {
                // Slideshows show photos only, like iPhone; step over videos.
                misses++
                if (misses >= order.size.coerceAtMost(400)) {
                    if (current == null) {
                        vm.toast("No photos to show"); onClose()
                    }
                    return@LaunchedEffect
                }
                position = Math.floorMod(position + direction, order.size)
                continue
            }
            misses = 0
            // Load before showing so the cross-fade never reveals a blank frame.
            runCatching {
                vm.imageLoader.execute(
                    ImageRequest.Builder(context).data(vm.model(image)).memoryCacheKey(image.checksum).diskCacheKey(image.checksum).build()
                )
            }
            if (current?.id != a.id) {
                previous = current
                current = a
                movingBy = direction
                transition.snapTo(if (previous == null) 1f else 0f)
                if (previous != null) launchTransition++
            }
            direction = 1
            val waitMs = s.slideshowSeconds.coerceIn(2, 20) * 1000L
            var waited = 0L
            while (waited < waitMs || heldNow()) {
                delay(100)
                if (!heldNow()) waited += 100
            }
            if (memory != null && position == order.size - 1) {
                finished = true
                return@LaunchedEffect
            }
            // Repeat off: the slideshow ends after the last photo, as on iPhone.
            if (memory == null && !s.slideshowRepeat && position == order.size - 1) {
                onClose()
                return@LaunchedEffect
            }
            position = Math.floorMod(position + 1, order.size)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onTap = { controls = !controls }) },
    ) {
        val shown = current
        if (shown == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp), color = Color.White, strokeWidth = 2.5.dp)
        } else {
            val t = transition.value
            val leaving = previous
            val density = LocalDensity.current.density
            val kenBurns = theme == "kenburns"
            // One call site for both, keyed by photo, so the leaving photo carries on its drift.
            val slides = if (leaving != null && t < 1f && leaving.id != shown.id) listOf(leaving, shown) else listOf(shown)
            for (a in slides) {
                androidx.compose.runtime.key(a.id) {
                    val outgoing = a.id != shown.id
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val p = if (leaving == null || slides.size == 1) 1f else transition.value
                            themed(theme, outgoing, p, movingBy, size.width, density)
                        },
                    ) {
                        Slide(vm, a, kenBurns = kenBurns, seconds = s.slideshowSeconds)
                    }
                }
            }
        }

        if (memory != null) {
            AnimatedVisibility(visible = showTitle && !finished, enter = fadeIn(tween(900)), exit = fadeOut(tween(900)), modifier = Modifier.align(Alignment.Center)) {
                Column(
                    Modifier.background(Color.Black.copy(alpha = 0.35f), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(horizontal = 30.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(memory.title, color = Color.White, fontSize = 34.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text(memory.subtitle, color = Color.White.copy(alpha = 0.9f), fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            if (finished) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(memory.title, color = Color.White, fontSize = 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            androidx.compose.material3.Button(onClick = { finished = false; position = 0; skip = 0; replay++ }) { Text("Play Again") }
                            androidx.compose.material3.OutlinedButton(onClick = { onClose(); vm.memoryList(memory)?.let { vm.openList(it) } }) { Text("Show Photos", color = Color.White) }
                        }
                        androidx.compose.material3.TextButton(onClick = onClose) { Text("Close", color = Color.White) }
                    }
                }
            }
        }
        AnimatedVisibility(visible = (controls || paused) && !finished && !options, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.TopStart).padding(top = top + 8.dp, start = 12.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                ) { Icon(Icons.Filled.Close, "Close slideshow", tint = Color.White) }
                Row(Modifier.align(Alignment.TopEnd).padding(top = top + 8.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconButton(onClick = { options = true }, modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)) {
                        Icon(Icons.Outlined.Tune, "Options", tint = Color.White)
                    }
                    if (memory != null) {
                        Box {
                            IconButton(onClick = { memoryMenu = true }, modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)) {
                                Icon(Icons.Filled.MoreHoriz, "More", tint = Color.White)
                            }
                            IosMenu(expanded = memoryMenu, onDismiss = { memoryMenu = false }) {
                                val fav = vm.isFavouriteMemory(memory.id)
                                IosMenuItem(if (fav) "Unfavourite" else "Favourite", if (fav) Icons.Outlined.FavoriteBorder else Icons.Filled.Favorite) {
                                    memoryMenu = false; vm.setMemoryFavourite(memory, !fav)
                                }
                                IosMenuItem("Edit Title", Icons.Outlined.Edit) { memoryMenu = false; editingTitle = true }
                                IosMenuItem("Save Video", Icons.Outlined.Movie) {
                                    memoryMenu = false
                                    vm.saveSlideshowVideo(list, order, musicChoice, s.slideshowSeconds, kenBurns = true, memory.title)
                                }
                                if (shown != null) {
                                    IosMenuGap()
                                    IosMenuItem("Remove from Memory", Icons.Outlined.RemoveCircleOutline) {
                                        memoryMenu = false; vm.removeFromMemory(memory, shown.id); direction = 1; skip++
                                    }
                                }
                                IosMenuGap()
                                IosMenuItem("Delete Memory", Icons.Outlined.Delete, destructive = true) { memoryMenu = false; confirmDelete = true }
                            }
                            IosConfirm(
                                expanded = confirmDelete, onDismiss = { confirmDelete = false },
                                message = "Deleting this memory doesn't delete its photos — they stay in your library.",
                                action = "Delete Memory",
                            ) { vm.deleteMemory(memory); onClose() }
                        }
                    }
                }
                if (shown != null) {
                    Column(
                        Modifier.align(Alignment.TopCenter).padding(top = top + 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(formatDay(shown.date), color = Color.White, fontSize = 15.sp)
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 28.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { direction = -1; skip++ }) { Icon(Icons.Filled.SkipPrevious, "Previous", tint = Color.White) }
                    IconButton(onClick = { paused = !paused }) {
                        Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (paused) "Play" else "Pause", tint = Color.White)
                    }
                    IconButton(onClick = { direction = 1; skip++ }) { Icon(Icons.Filled.SkipNext, "Next", tint = Color.White) }
                    if (music.value != null) {
                        IconButton(onClick = { musicOn = !musicOn }) {
                            Icon(
                                if (musicOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                if (musicOn) "Music off" else "Music on", tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
        if (options) {
            SlideshowOptions(
                vm, memory, musicChoice,
                onMusic = { m -> if (memory != null) vm.setMemoryMusic(memory, m) else s.slideshowMusic = m; musicOn = true },
                onSaveVideo = {
                    options = false
                    vm.saveSlideshowVideo(list, order, musicChoice, s.slideshowSeconds, kenBurns = theme == "kenburns", memory?.title ?: list.spec.title)
                },
                // The "Photos" shortcut doesn't sign in to iCloud, where saved videos go.
                saveAllowed = list.spec.kind != io.github.drtron1c.cloudphotos.photos.AlbumKind.Hidden && list.spec.kind != io.github.drtron1c.cloudphotos.photos.AlbumKind.Deleted && !vm.deviceOnly,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 16.dp, start = 16.dp, end = 16.dp),
            ) { options = false }
        }
    }
    if (editingTitle && memory != null) {
        var title by remember { mutableStateOf(memory.title) }
        var subtitle by remember { mutableStateOf(memory.subtitle) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingTitle = false },
            title = { Text("Edit Title") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("Title") })
                    OutlinedTextField(subtitle, { subtitle = it }, singleLine = true, label = { Text("Subtitle") })
                }
            },
            confirmButton = {
                TextButton(onClick = { editingTitle = false; vm.renameMemory(memory, title, subtitle) }, enabled = title.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingTitle = false }) { Text("Cancel") } },
        )
    }
}

/** How a slide moves during the change to the next, for each theme. */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.themed(theme: String, outgoing: Boolean, t: Float, dir: Int, width: Float, density: Float) {
    when (theme) {
        "push" -> translationX = if (outgoing) -dir * width * t else dir * width * (1f - t)
        "origami" -> {
            // The old photo folds away to the edge, then the new one unfolds from it.
            cameraDistance = 14f * density
            if (outgoing) {
                val k = (t / 0.5f).coerceIn(0f, 1f)
                alpha = if (t < 0.5f) 1f else 0f
                transformOrigin = TransformOrigin(if (dir > 0) 0f else 1f, 0.5f)
                rotationY = dir * 90f * k
            } else {
                val k = ((t - 0.5f) / 0.5f).coerceIn(0f, 1f)
                alpha = if (t >= 0.5f) 1f else 0f
                transformOrigin = TransformOrigin(if (dir > 0) 1f else 0f, 0.5f)
                rotationY = -dir * 90f * (1f - k)
            }
        }
        "zoom" -> {
            val sc = if (outgoing) 1f + 0.25f * t else 0.85f + 0.15f * t
            scaleX = sc; scaleY = sc
            alpha = if (outgoing) 1f - t else t
        }
        else -> alpha = if (outgoing) 1f - t else t
    }
}

/** iPhone's slideshow Options: Theme, Music, Repeat and Speed — and Save Video. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlideshowOptions(
    vm: MainViewModel, memory: Memory?, music: String, onMusic: (String) -> Unit, onSaveVideo: () -> Unit,
    saveAllowed: Boolean, modifier: Modifier, onDone: () -> Unit,
) {
    val s = vm.settings
    Column(
        modifier.widthIn(max = 520.dp).fillMaxWidth().background(Color(0xF01C1C1E), RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Options", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("Done", color = Color(0xFF0A84FF), fontWeight = FontWeight.SemiBold) }
        }
        if (memory == null) {
            Text("Theme", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, t) in SLIDESHOW_THEMES) OptionChip(t, s.slideshowTheme == k) { s.slideshowTheme = k; s.slideshowKenBurns = k == "kenburns" }
            }
        }
        Text("Music", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip("None", music == "none") { onMusic("none") }
            for ((k, t) in MemoryMusic.STYLES) OptionChip(t, music == k) { onMusic(k) }
            if (s.memoryMusicUri.isNotEmpty()) OptionChip(s.memoryMusicName.ifBlank { "Your Song" }, music == "custom") { onMusic("custom") }
        }
        if (memory == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Repeat", color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Switch(checked = s.slideshowRepeat, onCheckedChange = { s.slideshowRepeat = it })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Speed", color = Color.White, fontSize = 17.sp)
            Spacer(Modifier.width(12.dp))
            // Faster to the right, as on iPhone.
            Slider(
                value = (17 - s.slideshowSeconds.coerceIn(2, 15)).toFloat(),
                onValueChange = { s.slideshowSeconds = 17 - it.toInt().coerceIn(2, 15) },
                valueRange = 2f..15f, modifier = Modifier.weight(1f),
            )
        }
        if (saveAllowed) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onSaveVideo).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Movie, null, tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Save Video", color = Color.White, fontSize = 17.sp)
                    Text("Made on this device and added to your library", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun OptionChip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text, color = if (on) Color.Black else Color.White, fontSize = 15.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun Slide(vm: MainViewModel, asset: Asset, kenBurns: Boolean, seconds: Int) {
    val context = LocalContext.current
    val image = asset.displayImage ?: return
    val progress = remember(asset.id) { Animatable(0f) }
    // Each slide drifts in a different direction.
    val dir = remember(asset.id) { Random.nextInt(4) }
    LaunchedEffect(asset.id, kenBurns) {
        if (kenBurns) progress.animateTo(1f, tween((seconds.coerceIn(2, 20) * 1000) + 1800, easing = LinearEasing))
    }
    AsyncImage(
        model = remember(image.checksum) {
            ImageRequest.Builder(context).data(vm.model(image)).memoryCacheKey(image.checksum).diskCacheKey(image.checksum).build()
        },
        contentDescription = asset.filename,
        imageLoader = vm.imageLoader,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxSize()
            .graphicsLayer {
                if (kenBurns) {
                    val t = progress.value
                    val scale = if (dir % 2 == 0) 1.0f + 0.14f * t else 1.14f - 0.14f * t
                    scaleX = scale
                    scaleY = scale
                    val dx = size.width * 0.035f * (if (dir < 2) t else -t)
                    val dy = size.height * 0.025f * (if (dir == 1 || dir == 2) t else -t)
                    translationX = dx
                    translationY = dy
                }
            },
    )
}
