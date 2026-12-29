package gr.myrights.app.ui

import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class PlayPart(val pack: String, val bytes: Long, val sha256: String)

@Serializable
internal data class PlayItem(
    val id: String, val bytes: Long, val sha256: String, val parts: List<PlayPart>
) {
    val model: ModelPack? get() = when (id) {
        "e2b" -> ModelPack.Gemma
        "e4b" -> ModelPack.GemmaLarge
        "laws" -> null
        else -> throw IllegalArgumentException("Unknown data type")
    }
    val names get() = parts.map { it.pack }

    // Play holds its unpacked copy while the app verifies an independent model.
    // Keep room for prepacking and Android, even during a model replacement.
    fun roomNeeded(): Long = if (model == null) bytes * 2 + 16 * 1024 * 1024
        else bytes * 2 + bytes * 3 / 2 + 768L * 1024 * 1024

    fun checkLayout() {
        val max = 1_250_000_000L
        val hash = Regex("[a-f0-9]{64}")
        val tier = model
        require(hash.matches(sha256))
        if (tier == null) {
            require(bytes in 94..917_570 && (bytes - 80) % 14L == 0L && parts.singleOrNull()?.sha256 == sha256)
        } else {
            require(bytes == tier.size && sha256 == tier.sha)
        }
        require(parts.size.toLong() == (bytes + max - 1) / max)
        parts.forEachIndexed { index, part ->
            require(part.pack == "mr_${id}_${index + 1}")
            require(part.bytes == minOf(max, bytes - max * index) && hash.matches(part.sha256))
        }
    }
}

@Serializable
internal data class PlayIndex(val version: Int, val content: List<PlayItem>) {
    companion object {
        fun read(input: InputStream): PlayIndex {
            val raw = ByteArray(8192)
            var size = 0
            while (size < raw.size) {
                val n = input.read(raw, size, raw.size - size)
                if (n < 0) break
                require(n > 0)
                size += n
            }
            require(size > 0 && input.read() == -1)
            val index = Json.decodeFromString<PlayIndex>(raw.decodeToString(0, size, throwOnInvalidSequence = true))
            require(index.version == 1 && index.content.size in 1..3)
            require(index.content.distinctBy { it.id }.size == index.content.size)
            index.content.forEach { it.checkLayout() }
            return index
        }
    }
}

/** Open one freshly resolved asset at a time. Never retain Play paths between launches.
 * checkPack also checks the complete model against the digest compiled into the base app.
 */
internal class PlayParts(
    private val parts: List<PlayPart>,
    private val open: (PlayPart) -> InputStream
) : InputStream() {
    private val digest = MessageDigest.getInstance("SHA-256")
    private val single = ByteArray(1)
    private var current: InputStream? = null
    private var index = 0
    private var position = 0L
    private var closed = false

    override fun read(): Int =
        if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 255

    override fun read(buffer: ByteArray, off: Int, len: Int): Int {
        if (closed) throw IOException("Stream closed")
        if (off < 0 || len < 0 || off > buffer.size - len) throw IndexOutOfBoundsException()
        if (len == 0) return 0
        while (index < parts.size) {
            val part = parts[index]
            val stream = current ?: open(part).also { current = it }
            val left = part.bytes - position
            if (left > 0) {
                val count = stream.read(buffer, off, minOf(len.toLong(), left).toInt())
                if (count <= 0) throw IOException("Incomplete Play pack")
                digest.update(buffer, off, count)
                position += count
                return count
            }
            if (stream.read() != -1 || digest.digest().toHexString() != part.sha256) {
                throw IOException("Play pack failed verification")
            }
            stream.close()
            current = null
            index++
            position = 0
        }
        return -1
    }

    override fun close() {
        closed = true
        current?.close()
        current = null
    }
}
