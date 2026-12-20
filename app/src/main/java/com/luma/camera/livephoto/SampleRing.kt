package com.luma.camera.livephoto

/**
 * Buffer circular de amostras codificadas, ordenado por tempo.
 *
 * Mantém pelo menos [windowUs] de histórico, sempre começando em um quadro-chave para que o
 * trecho possa ser decodificado de forma independente.
 */
class SampleRing(private val windowUs: Long) {
    private val samples = ArrayDeque<EncodedSample>()

    @Synchronized
    fun add(sample: EncodedSample) {
        samples.addLast(sample)
        trim()
    }

    @Synchronized
    fun clear() = samples.clear()

    @Synchronized
    fun size(): Int = samples.size

    @Synchronized
    fun latestPtsUs(): Long? = samples.lastOrNull()?.ptsUs

    @Synchronized
    fun oldestPtsUs(): Long? = samples.firstOrNull()?.ptsUs

    private fun trim() {
        val cutoff = samples.last().ptsUs - windowUs
        var dropTo = 0
        for (i in samples.indices) {
            val s = samples[i]
            if (s.ptsUs > cutoff) break
            if (s.isKey) dropTo = i
        }
        repeat(dropTo) { samples.removeFirst() }
    }

    /**
     * Trecho de vídeo para [startUs]..[endUs], iniciando em um quadro-chave.
     *
     * - Padrão: último quadro-chave anterior a [startUs] (garante o pré-roll pedido, com até
     *   um GOP a mais).
     * - [startAtOrAfter]: primeiro quadro-chave a partir de [startUs] e não depois de
     *   [anchorUs] (usado no flash para não incluir quadros anteriores à iluminação).
     */
    @Synchronized
    fun snapshot(startUs: Long, endUs: Long, startAtOrAfter: Boolean = false, anchorUs: Long = endUs): List<EncodedSample> {
        if (samples.isEmpty()) return emptyList()
        var firstKey = -1
        var lastKeyBefore = -1
        var firstKeyAfter = -1
        for (i in samples.indices) {
            val s = samples[i]
            if (!s.isKey) continue
            if (firstKey == -1) firstKey = i
            if (s.ptsUs <= startUs) {
                lastKeyBefore = i
            } else {
                if (firstKeyAfter == -1) firstKeyAfter = i
                break
            }
        }
        var startIdx = if (lastKeyBefore >= 0) lastKeyBefore else firstKey
        if (startAtOrAfter && firstKeyAfter >= 0 && samples[firstKeyAfter].ptsUs <= anchorUs) {
            startIdx = firstKeyAfter
        }
        if (startIdx < 0) return emptyList()
        val out = ArrayList<EncodedSample>()
        for (i in startIdx until samples.size) {
            val s = samples[i]
            if (s.ptsUs > endUs) break
            out.add(s)
        }
        return out
    }

    /** Amostras (áudio) com tempo em [startUs]..[endUs]. */
    @Synchronized
    fun between(startUs: Long, endUs: Long): List<EncodedSample> =
        samples.filter { it.ptsUs in startUs..endUs }
}
