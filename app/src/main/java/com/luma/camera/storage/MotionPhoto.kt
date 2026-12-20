package com.luma.camera.storage

import com.luma.camera.core.LumaLog
import java.io.File
import java.io.FileOutputStream

/**
 * Monta uma "Motion Photo" no formato do Google: um JPEG com metadados XMP seguido do vídeo MP4
 * no fim do mesmo arquivo. Galeria do Google Fotos, Samsung e outras reconhecem esse formato e
 * mostram a foto com movimento. Apps que não entendem o formato (WhatsApp, TikTok) mostram só a foto.
 */
object MotionPhoto {

    fun build(jpeg: File, mp4: File, out: File, presentationUs: Long): Boolean {
        return try {
            val img = jpeg.readBytes()
            if (img.size < 4 || img[0] != 0xFF.toByte() || img[1] != 0xD8.toByte()) return false
            val videoLen = mp4.length()
            if (videoLen <= 0L) return false

            val header = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)
            val xmp = xmp(videoLen, presentationUs).toByteArray(Charsets.UTF_8)
            val segmentLength = 2 + header.size + xmp.size
            if (segmentLength > 0xFFFF) return false

            val insertAt = afterLeadingMetadata(img)
            out.parentFile?.mkdirs()
            FileOutputStream(out).use { o ->
                o.write(img, 0, insertAt)
                o.write(0xFF)
                o.write(0xE1)
                o.write((segmentLength shr 8) and 0xFF)
                o.write(segmentLength and 0xFF)
                o.write(header)
                o.write(xmp)
                o.write(img, insertAt, img.size - insertAt)
                mp4.inputStream().use { it.copyTo(o) }
            }
            true
        } catch (t: Throwable) {
            LumaLog.e("Falha ao montar a Motion Photo", t)
            false
        }
    }

    /** Posição logo depois do SOI e dos segmentos APP0/Exif iniciais (o XMP entra depois deles). */
    private fun afterLeadingMetadata(img: ByteArray): Int {
        var pos = 2
        while (pos + 4 < img.size && img[pos] == 0xFF.toByte()) {
            val marker = img[pos + 1].toInt() and 0xFF
            val len = ((img[pos + 2].toInt() and 0xFF) shl 8) or (img[pos + 3].toInt() and 0xFF)
            val isExif = marker == 0xE1 && pos + 8 < img.size &&
                img[pos + 4] == 'E'.code.toByte() && img[pos + 5] == 'x'.code.toByte() &&
                img[pos + 6] == 'i'.code.toByte() && img[pos + 7] == 'f'.code.toByte()
            if (marker == 0xE0 || isExif) pos += 2 + len else break
        }
        return pos
    }

    /** Mesma estrutura de uma Motion Photo que a galeria da Xiaomi reconhece (MicroVideo + MotionPhoto + Container). */
    private fun xmp(videoLen: Long, presentationUs: Long): String = """<x:xmpmeta xmlns:x="adobe:ns:meta/">
  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
    <rdf:Description rdf:about=""
        xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
        xmlns:Container="http://ns.google.com/photos/1.0/container/"
        xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
      GCamera:MicroVideo="1"
      GCamera:MicroVideoVersion="1"
      GCamera:MicroVideoOffset="$videoLen"
      GCamera:MicroVideoPresentationTimestampUs="$presentationUs"
      GCamera:MotionPhoto="1"
      GCamera:MotionPhotoVersion="1"
      GCamera:MotionPhotoPresentationTimestampUs="$presentationUs">
      <Container:Directory>
        <rdf:Seq>
          <rdf:li rdf:parseType="Resource">
            <Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary"/>
          </rdf:li>
          <rdf:li rdf:parseType="Resource">
            <Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto"
                Item:Length="$videoLen" Item:Padding="0"/>
          </rdf:li>
        </rdf:Seq>
      </Container:Directory>
    </rdf:Description>
  </rdf:RDF>
</x:xmpmeta>"""
}
