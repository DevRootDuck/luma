package com.luma.camera.livephoto

/** Uma amostra de mídia já codificada (H.264 ou AAC) mantida no buffer circular. */
class EncodedSample(
    val data: ByteArray,
    val ptsUs: Long,
    val isKey: Boolean,
)
