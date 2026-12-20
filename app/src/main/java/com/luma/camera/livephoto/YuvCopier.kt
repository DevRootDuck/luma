package com.luma.camera.livephoto

import android.media.Image
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer

/**
 * Copia um quadro YUV_420_888 da câmera para a imagem de entrada do codificador, respeitando
 * os "strides" de cada plano (os dois lados podem ser planares ou intercalados).
 * Usar sempre na mesma thread.
 */
internal class YuvCopier {
    private var rowBuf = ByteArray(0)

    fun copy(src: ImageProxy, dst: Image) {
        val w = src.width
        val h = src.height
        val srcPlanes = src.planes
        val dstPlanes = dst.planes
        for (p in 0 until 3) {
            val pw = if (p == 0) w else (w + 1) / 2
            val ph = if (p == 0) h else (h + 1) / 2
            copyPlane(
                srcPlanes[p].buffer, srcPlanes[p].rowStride, srcPlanes[p].pixelStride,
                dstPlanes[p].buffer, dstPlanes[p].rowStride, dstPlanes[p].pixelStride,
                pw, ph,
            )
        }
    }

    private fun copyPlane(
        s: ByteBuffer, sRow: Int, sPix: Int,
        d: ByteBuffer, dRow: Int, dPix: Int,
        w: Int, h: Int,
    ) {
        val srcLen = (w - 1) * sPix + 1
        if (rowBuf.size < srcLen) rowBuf = ByteArray(srcLen)
        val tmp = rowBuf
        for (row in 0 until h) {
            s.position(row * sRow)
            s.get(tmp, 0, minOf(srcLen, s.remaining()))
            val dStart = row * dRow
            if (sPix == 1 && dPix == 1) {
                d.position(dStart)
                d.put(tmp, 0, w)
            } else {
                for (x in 0 until w) {
                    d.put(dStart + x * dPix, tmp[x * sPix])
                }
            }
        }
    }
}
