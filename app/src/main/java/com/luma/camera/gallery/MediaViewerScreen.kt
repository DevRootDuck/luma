package com.luma.camera.gallery

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import coil.request.ImageRequest
import com.luma.camera.core.Formatters
import com.luma.camera.storage.MediaEntity
import com.luma.camera.storage.MediaType
import com.luma.camera.ui.components.SnackbarLike
import com.luma.camera.ui.icons.LiveIcon
import com.luma.camera.ui.theme.LumaColors
import java.io.File

/**
 * Visualização em tela cheia. Live Photo: segure a imagem (ou toque em "Reproduzir") para ver o
 * movimento; um único ExoPlayer é reutilizado e liberado ao sair, para não manter vídeos na memória.
 */
@Composable
fun MediaViewerScreen(
    vm: GalleryViewModel,
    startId: Long,
    shareUri: (File) -> Uri,
    motionPhotoFile: (File, File, Long) -> File?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val items by vm.items.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val list = items ?: return

    if (list.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val startIndex = remember { list.indexOfFirst { it.id == startId }.coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = startIndex.coerceAtMost(list.size - 1)) { list.size }
    val current = list[pagerState.currentPage.coerceIn(0, list.size - 1)]

    val player = remember { ExoPlayer.Builder(context).build() }
    var playingId by remember { mutableStateOf<Long?>(null) }
    DisposableEffect(player) { onDispose { player.release() } }

    DisposableEffect(player, current.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && current.isLive) playingId = null
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    fun stop() {
        player.stop()
        player.clearMediaItems()
        playingId = null
    }

    fun play(e: MediaEntity) {
        val path = e.videoPath ?: return
        player.setSeekParameters(SeekParameters.DEFAULT)
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.prepare()
        player.playWhenReady = true
        playingId = e.id
    }

    LaunchedEffect(pagerState.currentPage) {
        stop()
        // Live Photo: ao abrir, toca uma vez sozinha, como uma foto que ganha vida.
        val e = list.getOrNull(pagerState.currentPage)
        if (e != null && e.isLive) {
            delay(450)
            play(e)
        }
    }

    var showInfo by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showKeyFrame by remember { mutableStateOf(false) }

    fun share(file: File, mime: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, shareUri(file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar"))
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), key = { list[it].id }) { page ->
            val e = list[page]
            ViewerPage(
                entity = e,
                player = player,
                playing = playingId == e.id,
                onPlayRequested = { play(e) },
                onStopRequested = { stop() },
            )
        }

        // Barra superior
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(60.dp)
                .background(Color(0x66000000)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(Formatters.shortDate(current.createdAt), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    "${current.width}×${current.height} · ${Formatters.megapixels(current.width, current.height)}",
                    color = Color(0xFFCCCCD6), fontSize = 12.sp,
                )
            }
            if (current.isLive) {
                Box(Modifier.padding(end = 12.dp).clip(RoundedCornerShape(50)).background(Color(0x55FFFFFF)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveIcon(size = 16.dp)
                        Text("  LIVE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Barra inferior
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color(0x88000000)).navigationBarsPadding().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                if (current.isLive) showShare = true else {
                    val file = File(current.videoPath ?: current.posterPath)
                    share(file, if (current.isVideo) "video/mp4" else "image/jpeg")
                }
            }) { Icon(Icons.Filled.Share, "Compartilhar", tint = Color.White) }

            if (current.isLive || current.isVideo) {
                IconButton(onClick = { if (playingId == current.id) stop() else play(current) }) {
                    if (playingId == current.id) {
                        com.luma.camera.ui.icons.PauseIcon(size = 26.dp)
                    } else {
                        Icon(Icons.Filled.PlayArrow, "Reproduzir", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
            IconButton(onClick = { showDelete = true }) { Icon(Icons.Filled.Delete, "Excluir", tint = Color.White) }
            Box {
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, "Mais", tint = Color.White) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, containerColor = LumaColors.SurfaceHigh) {
                    if (current.isLive || current.isVideo) {
                        DropdownMenuItem(
                            text = { Text("Exportar como vídeo", color = Color.White) },
                            onClick = { showMenu = false; vm.exportVideo(current) },
                        )
                    }
                    if (current.isLive) {
                        DropdownMenuItem(
                            text = { Text("Definir foto principal", color = Color.White) },
                            onClick = { showMenu = false; stop(); showKeyFrame = true },
                        )
                        if (current.originalPosterPath != null) {
                            DropdownMenuItem(
                                text = { Text("Restaurar foto original", color = Color.White) },
                                onClick = { showMenu = false; vm.restoreOriginal(current) },
                            )
                        }
                    }
                    DropdownMenuItem(
                        text = { Text("Informações", color = Color.White) },
                        leadingIcon = { Icon(Icons.Filled.Info, null, tint = Color.White) },
                        onClick = { showMenu = false; showInfo = true },
                    )
                }
            }
        }
        SnackbarLike(message, vm::consumeMessage)
    }

    if (showShare) {
        AlertDialog(
            onDismissRequest = { showShare = false },
            containerColor = LumaColors.SurfaceHigh,
            title = { Text("Compartilhar Live Photo", color = Color.White) },
            text = {
                Text(
                    "Vídeo: funciona em WhatsApp, TikTok e redes sociais.\n" +
                        "Foto com movimento: mantém a Live Photo em apps como Google Fotos e galerias Samsung; " +
                        "em outros apps aparece só a foto.",
                    color = LumaColors.Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showShare = false
                    current.videoPath?.let { share(File(it), "video/mp4") }
                }) { Text("Vídeo") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showShare = false
                    val video = current.videoPath?.let { File(it) }
                    val motion = video?.let { motionPhotoFile(File(current.posterPath), it, current.keyOffsetMs) }
                    share(motion ?: File(current.posterPath), "image/jpeg")
                }) { Text("Foto com movimento") }
            },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Excluir esta captura?") },
            text = { Text("Ela será removida do Luma e da cópia exportada para a galeria do sistema. Não é possível desfazer.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    stop()
                    vm.delete(listOf(current))
                }) { Text("Excluir", color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancelar") } },
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = LumaColors.SurfaceHigh,
            title = { Text("Informações", color = Color.White) },
            text = { InfoLines(current) },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Fechar") } },
        )
    }

    if (showKeyFrame && current.videoPath != null) {
        KeyFramePicker(
            entity = current,
            player = player,
            onCancel = { showKeyFrame = false; stop() },
            onConfirm = { ms ->
                showKeyFrame = false
                stop()
                vm.setKeyFrame(current, ms)
            },
        )
    }
}

@Composable
private fun InfoLines(e: MediaEntity) {
    val type = when (e.mediaType) {
        MediaType.PHOTO -> "Foto"
        MediaType.LIVE -> "Live Photo" + if (e.usedFlash) " com Flash" else ""
        MediaType.VIDEO -> "Vídeo"
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InfoLine("Tipo", type)
        InfoLine("Data", Formatters.date(e.createdAt))
        InfoLine("Resolução", "${e.width}×${e.height} (${Formatters.megapixels(e.width, e.height)})")
        if (e.mediaType != MediaType.PHOTO) InfoLine("Duração", Formatters.duration(e.durationMs) + " (${e.durationMs} ms)")
        if (e.isLive) InfoLine("Foto principal em", "${e.keyOffsetMs} ms do clipe")
        if (e.mediaType != MediaType.PHOTO) InfoLine("Áudio", if (e.hasAudio) "Sim" else "Não")
        if (e.isLive) InfoLine("Flash", if (e.usedFlash) "Usado" else "Não usado")
        InfoLine("Tamanho", Formatters.size(e.sizeBytes))
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(label, color = LumaColors.Muted, fontSize = 14.sp, modifier = Modifier.weight(0.4f))
        Text(value, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(0.6f))
    }
}

@Composable
private fun ViewerPage(
    entity: MediaEntity,
    player: ExoPlayer,
    playing: Boolean,
    onPlayRequested: () -> Unit,
    onStopRequested: () -> Unit,
) {
    val context = LocalContext.current
    var holding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(File(entity.posterPath)).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(entity.id, entity.isLive, entity.isVideo) {
                    detectTapGestures(
                        onLongPress = { if (entity.isLive) { holding = true; onPlayRequested() } },
                        onPress = {
                            tryAwaitRelease()
                            if (holding) { holding = false; onStopRequested() }
                        },
                        onTap = { if (entity.isVideo) onPlayRequested() },
                    )
                },
        )
        if (entity.isLive && !playing) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99000000))
                    .clickable { onPlayRequested() }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveIcon(size = 18.dp)
                Text("  Toque para reproduzir · segure a foto", color = Color.White, fontSize = 13.sp)
            }
        }
        if (playing) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { it.useController = entity.isVideo; it.player = player },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (entity.isVideo) {
            Box(
                Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape).background(Color(0x88000000)).clickable { onPlayRequested() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, "Reproduzir", tint = Color.White, modifier = Modifier.size(40.dp)) }
        }
    }
}

/** Escolha de um quadro do clipe como nova foto principal. */
@Composable
private fun KeyFramePicker(
    entity: MediaEntity,
    player: ExoPlayer,
    onCancel: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val duration = entity.durationMs.coerceAtLeast(1L)
    var position by remember { mutableFloatStateOf(entity.keyOffsetMs.coerceIn(0L, duration).toFloat()) }

    DisposableEffect(entity.id) {
        player.setSeekParameters(SeekParameters.EXACT)
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(entity.videoPath!!))))
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.prepare()
        player.playWhenReady = false
        player.seekTo(position.toLong())
        onDispose { player.setSeekParameters(SeekParameters.DEFAULT) }
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Text("Definir foto principal", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Arraste para escolher o quadro desejado.", color = LumaColors.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            Slider(
                value = position,
                onValueChange = { position = it; player.seekTo(it.toLong()) },
                valueRange = 0f..duration.toFloat(),
                colors = SliderDefaults.colors(thumbColor = LumaColors.Purple, activeTrackColor = LumaColors.Purple),
            )
            Text("${Formatters.duration(position.toLong())} / ${Formatters.duration(duration)}", color = LumaColors.Muted, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) { Text("Cancelar", color = LumaColors.Muted) }
                TextButton(onClick = { onConfirm(position.toLong()) }) { Text("Usar este quadro") }
            }
        }
    }
}
