package com.luma.camera.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luma.camera.BuildConfig
import com.luma.camera.R
import com.luma.camera.core.Formatters
import com.luma.camera.flash.FlashMode
import com.luma.camera.ui.components.SnackbarLike
import com.luma.camera.ui.theme.LumaColors

@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val used by vm.usedBytes.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var showLimits by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, "Voltar", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text("Configurações", color = MaterialTheme.colorScheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Section("Câmera")
                ChoiceRow("Resolução das fotografias", s.photoResolution.label, PhotoResolution.entries, { it.label }, s.photoResolution) { v ->
                    vm.update { it.copy(photoResolution = v) }
                }
                SwitchRow("Grade de composição", "Linhas da regra dos terços na câmera", s.gridEnabled) { v -> vm.update { it.copy(gridEnabled = v) } }
                ChoiceRow("Temporizador", s.timer.label, TimerOption.entries, { it.label }, s.timer) { v -> vm.update { it.copy(timer = v) } }
                ChoiceRow("Flash padrão", s.defaultFlash.label, FlashMode.entries, { it.label }, s.defaultFlash) { v -> vm.update { it.copy(defaultFlash = v) } }
                SwitchRow("Som do obturador", null, s.shutterSound) { v -> vm.update { it.copy(shutterSound = v) } }
                SwitchRow("Vibração ao capturar", null, s.haptics) { v -> vm.update { it.copy(haptics = v) } }

                Section("Vídeo e Live Photo")
                ChoiceRow("Qualidade dos vídeos", s.videoQuality.label, VideoQualityPref.entries, { it.label }, s.videoQuality) { v ->
                    vm.update { it.copy(videoQuality = v) }
                }
                ChoiceRow("Duração da Live Photo", "${s.liveDurationSec} segundos", AppSettings.LIVE_DURATIONS, { "$it segundos" }, s.liveDurationSec) { v ->
                    vm.update { it.copy(liveDurationSec = v) }
                }
                SwitchRow("Gravar som na Live Photo", "Requer a permissão do microfone", s.liveAudio) { v -> vm.update { it.copy(liveAudio = v) } }

                Section("Armazenamento")
                SwitchRow(
                    "Salvamento automático",
                    "Desligado: cada captura pede para salvar ou descartar",
                    s.autoSave,
                ) { v -> vm.update { it.copy(autoSave = v) } }
                SwitchRow(
                    "Copiar para a galeria do sistema",
                    "Fotos em Imagens/Luma e vídeos em Filmes/Luma",
                    s.saveToSystemGallery,
                ) { v -> vm.update { it.copy(saveToSystemGallery = v) } }
                InfoRow("Espaço usado pelo Luma", Formatters.size(used))
                ActionRow("Limpar arquivos temporários", "Remove sobras de capturas interrompidas") { vm.cleanTemporaryFiles() }

                Section("Aparência")
                ChoiceRow("Tema do app", s.themeMode.label, ThemeMode.entries, { it.label }, s.themeMode) { v -> vm.update { it.copy(themeMode = v) } }
                Text(
                    "A câmera sempre usa fundo escuro.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )

                Section("Sobre")
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.luma_logo), contentDescription = null, modifier = Modifier.size(56.dp))
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Luma", color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("Versão ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
                Text(
                    "Privacidade: o Luma processa e guarda tudo no seu aparelho. Nenhuma foto, vídeo ou dado pessoal é enviado para servidores.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                ActionRow("Limitações conhecidas", "Depende do hardware de cada aparelho") { showLimits = true }
                Spacer(Modifier.height(24.dp))
                Box(Modifier.navigationBarsPadding())
            }
        }
        SnackbarLike(message, vm::consumeMessage)
    }

    if (showLimits) {
        AlertDialog(
            onDismissRequest = { showLimits = false },
            title = { Text("Limitações conhecidas") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Live Photo depende de o aparelho aceitar Preview + Foto + Análise ao mesmo tempo; se não aceitar, o Luma reduz a resolução ou desativa a Live Photo e avisa.",
                        "O LED não fica aceso o tempo todo. Na Live Photo com Flash, o movimento começa quando a iluminação estabiliza (cerca de 0,3 a 0,8 s antes da foto).",
                        "Na câmera frontal (sem LED), a iluminação é feita pela tela em brilho máximo.",
                        "O vídeo da Live Photo usa no máximo 1440×1080 (proporção 4:3) para funcionar em aparelhos intermediários.",
                        "O som anterior ao disparo tem sincronia aproximada (dezenas de milissegundos).",
                        "Câmera frontal: fotos e clipes são salvos sem espelhamento.",
                    ).forEach { Text("• $it", fontSize = 14.sp) }
                }
            },
            confirmButton = { TextButton(onClick = { showLimits = false }) { Text("Fechar") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(),
        color = LumaColors.Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = LumaColors.Purple, checkedThumbColor = androidx.compose.ui.graphics.Color.White),
        )
    }
}

@Composable
private fun <T> ChoiceRow(
    title: String,
    valueLabel: String,
    options: List<T>,
    label: (T) -> String,
    selected: T,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(valueLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEach { opt ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onSelect(opt); open = false }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = opt == selected, onClick = { onSelect(opt); open = false })
                            Text(label(opt), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Fechar") } },
        )
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
    ) {
        Text(title, color = LumaColors.Blue, fontSize = 16.sp)
        if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}
