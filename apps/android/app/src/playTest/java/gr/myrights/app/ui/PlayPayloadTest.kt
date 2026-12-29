package gr.myrights.app.ui

import com.google.android.play.core.assetpacks.model.AssetPackStatus as Pack
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus as Split
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PlayPayloadTest {
    private val raw = "abcdefghijklmnopqrstuvwxyz".encodeToByteArray()
    private val data = raw.toList().chunked(9).map { it.toByteArray() }
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
    private val parts = data.mapIndexed { i, bytes -> PlayPart("test_$i", bytes.size.toLong(), hash(bytes)) }

    @Test fun lazyReadsCloseOnePartBeforeOpeningTheNext() {
        var opened = 0
        var live = false
        val stream = PlayParts(parts) { part ->
            check(!live)
            live = true
            assertEquals(parts[opened], part)
            object : ByteArrayInputStream(data[opened++]) {
                override fun close() { live = false }
            }
        }
        assertEquals(0, opened)
        stream.use {
            assertEquals(0, it.read(ByteArray(1), 0, 0))
            assertEquals(raw[0].toInt(), it.read())
            assertEquals(1, opened)
            assertArrayEquals(raw.drop(1).toByteArray(), it.readBytes())
            assertEquals(-1, it.read())
            assertFalse(live)
        }
        assertThrows(IOException::class.java) { stream.read() }
        assertEquals(3, opened)
    }

    @Test fun earlyCancellationClosesTheStreamWithoutOpeningMorePacks() {
        var opened = 0
        var closed = 0
        PlayParts(parts) {
            object : ByteArrayInputStream(data[opened++]) {
                override fun close() { closed++ }
            }
        }.use { it.read() }
        assertEquals(1, opened)
        assertEquals(1, closed)
    }

    @Test fun missingExtraSwappedAndChangedBytesFailBeforeUse() {
        for (replacement in listOf(data[1].drop(1).toByteArray(), data[1] + byteArrayOf(1), data[0],
            data[1].reversedArray())) {
            assertThrows(IOException::class.java) {
                PlayParts(parts) { part ->
                    (if (part == parts[1]) replacement else data[parts.indexOf(part)]).inputStream()
                }.use { assertTrue(it.readBytes().isNotEmpty()) }
            }
        }
    }

    @Test fun oneCompletedPackNeverCompletesTheModelAndConsentHasPriority() {
        val state = PackProgress(listOf("first", "second", "third"))
        fun part(id: String, status: Int, bytes: Long, total: Long = 100L) =
            state.record(id, PartProgress(status, bytes, total))
        part("other", Pack.COMPLETED, 100)
        part("first", Pack.COMPLETED, 100)
        part("first", Pack.PENDING, 0)
        part("second", Pack.WAITING_FOR_WIFI, 20)
        assertFalse(state.complete)
        assertEquals(0L, state.current().total)
        assertEquals(DeliveryPhase.WaitingForWifi, state.current().phase)
        part("third", Pack.REQUIRES_USER_CONFIRMATION, 0)
        assertEquals(DeliveryPhase.NeedsConsent, state.current().phase)
        assertTrue(state.current().canConfirm)
        part("third", Pack.DOWNLOADING, 10)
        assertEquals(DeliveryPhase.WaitingForWifi, state.current().phase)
        part("second", Pack.DOWNLOADING, 200)
        assertEquals(DownloadProgress(DeliveryPhase.Fetching, 210, 300), state.current())
        part("second", Pack.COMPLETED, 100)
        part("third", Pack.TRANSFERRING, 100)
        assertFalse(state.complete)
        assertEquals(DeliveryPhase.Transferring, state.current().phase)
        part("third", Pack.COMPLETED, 100)
        assertTrue(state.complete)
    }

    @Test fun playConsentRequiresAnExplicitActionAndDoesNotMeanInstalled() {
        val consent = DownloadProgress(splitPhase(Split.REQUIRES_USER_CONFIRMATION))
        assertTrue(consent.canConfirm && consent.canCancel)
        for (status in listOf(Split.INSTALLING, Split.DOWNLOADED)) {
            val state = DownloadProgress(splitPhase(status))
            assertEquals(DeliveryPhase.Transferring, state.phase)
            assertFalse(state.canConfirm || state.canCancel)
        }
    }

    private fun model(tier: ModelPack, id: String): PlayItem {
        val count = if (tier == ModelPack.GemmaLarge) 3 else 2
        return PlayItem(id, tier.size, tier.sha, List(count) {
            PlayPart("mr_${id}_${it + 1}", minOf(1_250_000_000L, tier.size - it * 1_250_000_000L), "a".repeat(64))
        })
    }

    @Test fun aPartialOrInterruptedPackIsRemovableButCannotBeInstalled() {
        val small = model(ModelPack.Gemma, "e2b")
        val large = model(ModelPack.GemmaLarge, "e4b")
        val items = listOf(small, large)
        assertEquals(StoredPacks(emptySet(), emptySet()), storedPacks(items) { false })
        for (i in 0..large.names.size) {
            val present = (small.names + large.names.take(i) + "other").toSet()
            val found = storedPacks(items, present::contains)
            assertTrue(small.id in found.complete && small.id in found.removable)
            assertEquals(i > 0, large.id in found.removable)
            assertEquals(i == large.names.size, large.id in found.complete)
        }
    }

    @Test fun manifestMustMatchTheCompiledRegistryAndStayInBounds() {
        val small = model(ModelPack.Gemma, "e2b")
        val large = model(ModelPack.GemmaLarge, "e4b")
        val laws = PlayItem("laws", 94, "c".repeat(64), listOf(PlayPart("mr_laws_1", 94, "c".repeat(64))))
        val valid = PlayIndex(1, listOf(small, large, laws))
        assertEquals(valid, PlayIndex.read(Json.encodeToString(valid).byteInputStream()))
        assertTrue(large.roomNeeded() > large.bytes * 3)
        for (bad in listOf(
            valid.copy(version = 0), valid.copy(content = emptyList()), valid.copy(content = listOf(laws, laws)),
            valid.copy(content = listOf(small.copy(id = "e4b"))),
            valid.copy(content = listOf(laws.copy(id = "unknown"))),
            valid.copy(content = listOf(laws.copy(parts = emptyList()))),
            valid.copy(content = listOf(laws.copy(bytes = 104, parts = listOf(laws.parts.single().copy(bytes = 104))))),
            valid.copy(content = listOf(large.copy(parts = large.parts.reversed()))),
            valid.copy(content = listOf(large.copy(parts = large.parts.dropLast(1)))),
            valid.copy(content = listOf(small.copy(sha256 = "d".repeat(64)))),
            valid.copy(content = listOf(laws.copy(sha256 = "e".repeat(64)))),
            valid.copy(content = listOf(laws.copy(parts = listOf(laws.parts.single().copy(pack = "../data"))))),
            valid.copy(content = listOf(laws.copy(bytes = Long.MAX_VALUE)))
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                PlayIndex.read(Json.encodeToString(bad).byteInputStream())
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlayIndex.read((Json.encodeToString(valid) + " ".repeat(8192)).byteInputStream())
        }
    }
}
