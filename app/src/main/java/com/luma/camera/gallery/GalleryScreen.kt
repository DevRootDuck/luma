package com.luma.camera.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.luma.camera.core.Formatters
import com.luma.camera.storage.MediaEntity
import com.luma.camera.ui.icons.LiveIcon
import com.luma.camera.ui.theme.LumaColors
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onOpen: (MediaEntity) -> Unit,
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val selecting = selected.isNotEmpty()
    val context = LocalContext.current

    BackHandler(enabled = selecting) { selected = emptySet() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Barra superior
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (selecting) selected = emptySet() else onBack() }) {
                Icon(
                    if (selecting) Icons.Filled.Close else Icons.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                if (selecting) "${selected.size} selecionada(s)" else "Galeria",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (selecting) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Excluir", tint = MaterialTheme.colorScheme.onBackground)
                }
            } else if (!items.isNullOrEmpty()) {
                Text("${items!!.size}", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp))
            }
        }

        val list = items
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LumaColors.Purple)
            }
            list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiveIcon(size = 56.dp, tint = LumaColors.Purple)
                    Text(
                        "Nenhuma captura ainda",
                        color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Text(
                        "As fotos, Live Photos e vídeos feitos no Luma aparecem aqui.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
                        modifier = Modifier.padding(top = 6.dp, start = 32.dp, end = 32.dp),
                    )
                }
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
            ) {
                items(list, key = { it.id }) { entity ->
                    val isSelected = entity.id in selected
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .background(LumaColors.SurfaceHigh)
                            .combinedClickable(
                                onClick = {
                                    if (selecting) {
                                        selected = if (isSelected) selected - entity.id else selected + entity.id
                                    } else onOpen(entity)
                                },
                                onLongClick = { selected = selected + entity.id },
                            ),
                    ) {
                        // Miniaturas pequenas: o Coil reduz a imagem ao tamanho pedido, sem carregar vídeos.
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(File(entity.posterPath)).size(360).crossfade(true).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (entity.isLive) {
                            Box(
                                Modifier.align(Alignment.TopStart).padding(6.dp)
                                    .clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(5.dp),
                            ) { LiveIcon(size = 16.dp) }
                        }
                        if (entity.isVideo) {
                            Row(
                                Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                    .clip(RoundedCornerShape(50)).background(Color(0x99000000))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(Formatters.duration(entity.durationMs), color = Color.White, fontSize = 12.sp)
                            }
                        }
                        if (selecting) {
                            Box(
                                Modifier.fillMaxSize().background(if (isSelected) LumaColors.Purple.copy(alpha = 0.35f) else Color.Transparent),
                            )
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape)
                                    .background(if (isSelected) LumaColors.Purple else Color(0x66000000))
                                    .border(1.5.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.navigationBarsPadding())
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Excluir capturas?") },
            text = { Text("Isso remove ${selected.size} item(ns) do Luma e as cópias exportadas para a galeria do sistema. Não é possível desfazer.") },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = items.orEmpty().filter { it.id in selected }
                    vm.delete(toDelete)
                    selected = emptySet()
                    confirmDelete = false
                }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }

    com.luma.camera.ui.components.SnackbarLike(message, vm::consumeMessage)
}
