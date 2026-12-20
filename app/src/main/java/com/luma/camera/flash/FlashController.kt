package com.luma.camera.flash

import com.luma.camera.core.LumaLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Acesso à lanterna (torch) da câmera atual. */
interface TorchControl {
    val hasFlashUnit: Boolean
    suspend fun setTorch(on: Boolean)
}

/**
 * Iluminação contínua durante a janela de captura.
 *
 * - Com LED físico: acende a lanterna (torch) em potência reduzida e constante.
 * - Sem LED (câmera frontal): acende a tela em branco no brilho máximo.
 *
 * Observação: o LED não é mantido aceso o tempo todo para não aquecer o aparelho e não
 * gastar bateria; ele ilumina apenas a janela da captura.
 */
class FlashController(private val torch: TorchControl) {

    private val _screenFlash = MutableStateFlow(false)
    val screenFlash: StateFlow<Boolean> = _screenFlash

    @Volatile
    var isOn: Boolean = false
        private set

    /** Verdadeiro quando a iluminação é feita pela tela (sem LED físico). */
    val usesScreen: Boolean get() = !torch.hasFlashUnit

    suspend fun illuminate(on: Boolean) {
        if (on == isOn) return
        isOn = on
        if (torch.hasFlashUnit) {
            try {
                torch.setTorch(on)
                return
            } catch (t: Throwable) {
                LumaLog.w("Torch indisponível, usando iluminação pela tela", t)
            }
        }
        _screenFlash.value = on
    }

    /** Garante que tudo seja apagado (chamado ao sair da câmera). */
    suspend fun forceOff() {
        isOn = false
        _screenFlash.value = false
        try { torch.setTorch(false) } catch (_: Throwable) { }
    }
}
