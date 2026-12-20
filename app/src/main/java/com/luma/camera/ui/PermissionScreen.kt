package com.luma.camera.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.camera.R
import com.luma.camera.ui.theme.LumaColors
import com.luma.camera.ui.theme.LumaDarkTheme

/** Explica o motivo de cada permissão antes de pedi-la. */
@Composable
fun PermissionScreen(
    permanentlyDenied: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    LumaDarkTheme {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Image(painterResource(R.drawable.luma_logo), contentDescription = "Luma", modifier = Modifier.size(112.dp))
            Spacer(Modifier.height(20.dp))
            Text("Bem-vindo ao Luma", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Fotos que ganham vida. Para começar, precisamos de duas permissões.",
                color = LumaColors.Muted, fontSize = 15.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            PermissionCard(
                title = "Câmera",
                badge = "Necessária",
                text = "Para mostrar a imagem em tempo real e capturar fotos, Live Photos e vídeos.",
            )
            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "Microfone",
                badge = "Opcional",
                text = "Para gravar o som das Live Photos e dos vídeos. Sem ele, as capturas ficam silenciosas.",
            )
            Spacer(Modifier.height(20.dp))
            Text(
                "Tudo é processado e salvo no seu aparelho. O Luma não envia fotos, vídeos nem dados pessoais para a internet.",
                color = LumaColors.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = if (permanentlyDenied) onOpenSettings else onRequest,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LumaColors.Purple),
            ) {
                Text(if (permanentlyDenied) "Abrir configurações do app" else "Continuar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            if (permanentlyDenied) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "A permissão da câmera foi negada. Ative-a nas configurações do app para usar o Luma.",
                    color = LumaColors.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, badge: String, text: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(LumaColors.SurfaceHigh, RoundedCornerShape(18.dp))
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Box(
                Modifier
                    .background(
                        if (badge == "Necessária") LumaColors.Purple.copy(alpha = 0.25f) else LumaColors.SurfaceHighest,
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) { Text(badge, color = Color.White, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(6.dp))
        Text(text, color = LumaColors.Muted, fontSize = 14.sp)
    }
}
