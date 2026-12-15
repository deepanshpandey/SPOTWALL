package app.spotwall.canvas

import java.io.ByteArrayOutputStream

/**
 * Hand-rolled protobuf for Spotify's canvaz-cache endpoint, so no protobuf library is needed.
 *
 *   CanvasRequest  { repeated Track tracks = 1 }   Track  { string track_uri = 1 }
 *   CanvasResponse { repeated Canvas canvases = 1 }  Canvas { string id = 1; string canvas_url = 2; ... }
 */
object CanvasProto {
    fun request(trackUri: String): ByteArray {
        val track = field(1, trackUri.toByteArray(Charsets.UTF_8))
        return field(1, track)
    }

    /** URLs of every canvas in the response, in order. Malformed input yields whatever parsed cleanly. */
    fun canvasUrls(response: ByteArray): List<String> {
        val urls = ArrayList<String>()
        forEachField(response) { number, bytes ->
            if (number == 1 && bytes != null) {
                forEachField(bytes) { n, inner -> if (n == 2 && inner != null) urls += String(inner, Charsets.UTF_8) }
            }
        }
        return urls
    }

    private fun field(number: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, (number shl 3 or 2).toLong())
        writeVarint(out, payload.size.toLong())
        out.write(payload)
        return out.toByteArray()
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    /** Calls [block] with (fieldNumber, bytes) for length-delimited fields and (fieldNumber, null) for the rest. */
    private fun forEachField(data: ByteArray, block: (Int, ByteArray?) -> Unit) {
        var i = 0
        fun varint(): Long? {
            var result = 0L
            var shift = 0
            while (i < data.size && shift < 64) {
                val b = data[i++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
            return null
        }
        while (i < data.size) {
            val tag = varint() ?: return
            val number = (tag ushr 3).toInt()
            when ((tag and 7).toInt()) {
                0 -> { varint() ?: return; block(number, null) }
                1 -> { i += 8; block(number, null) }
                5 -> { i += 4; block(number, null) }
                2 -> {
                    val len = varint() ?: return
                    if (len < 0 || len > data.size - i) return
                    block(number, data.copyOfRange(i, i + len.toInt()))
                    i += len.toInt()
                }
                else -> return
            }
        }
    }
}
