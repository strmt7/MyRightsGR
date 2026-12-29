package gr.myrights.app.ui

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class GazetteTest {
    private fun sample(
        day: Int = 20000103, issue: Int = 1, page: Int = 4, pages: Int = 8, cutoff: Int = 20001231,
        last: Int = 2005, version: Int = 2
    ): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use {
            it.writeBytes("MRGFEK$version\n")
            it.writeInt(cutoff)
            it.writeInt(3)
            fun row(law: Int, date: Int, number: Int, start: Int, total: Int) {
                it.writeInt(law)
                it.writeInt(date)
                it.writeShort(number)
                it.writeShort(start)
                it.writeShort(total)
            }
            row(1999, 20000103, 1, 1, 8)
            row(2000, day, issue, page, pages)
            row(last, 20000102, 2, 1, 6)
            it.write(ByteArray(32))
        }
        val payload = out.toByteArray()
        return payload + MessageDigest.getInstance("SHA-256").digest(payload)
    }

    @Test fun lookupPreservesIssuePagesAndAllowsPublicationOrderToDifferFromNumberOrder() {
        val index = Gazette.read(sample().inputStream())
        assertEquals(3, index.size)
        assertEquals(LocalDate.of(2000, 12, 31), index.cutoff)
        assertEquals(listOf(2000, 1999, 2005), index.search("").map { it.number })
        assertNull(index.find("2001/2000"))
        assertTrue(index.search("Ν. 2001").isEmpty())
        assertEquals("2005/2000", index.find("2005/2000")?.citation)
        val law = checkNotNull(index.find("2000 / 2000"))
        assertEquals("https://api.et.gr/apiFEK/1/2000/1/pdf#page=4", law.link)
        assertEquals(1, index.find("1999/2000")?.page)
        assertEquals(law, index.search("Ν. 2000").single())
        assertEquals(law, index.search("Law 2000/2000").single())
        assertEquals(3, index.search("2000").size)
        for (day in listOf("03/01/2000", "3.1.2000", "2000-01-03")) {
            assertEquals(listOf(2000, 1999), index.search(day).map { it.number })
        }
        for (query in listOf("1999/1999", "Ν. 2000/2001", "3/13/2000", "32.1.2000", "1999/2000/1",
            "Law 3/1/2000", "2000/20", "Π.Δ. 1999/2000", "0", "9999999999999999999")) {
            assertTrue(query, index.search(query).isEmpty())
        }
    }

    @Test fun rejectDamageEvenWhenOnlyTheLastBytesDiffer() {
        val data = sample()
        for (bad in listOf(data.copyOf(0), data.copyOf(data.size - 1), data + 0.toByte(),
            data.clone().apply { this[23]++ }, data.clone().apply { this[lastIndex]++ },
            sample(version = 1), sample(last = 2000), sample(last = 1998), sample(last = 100000),
            sample(page = 1), sample(page = 0), sample(page = 9), sample(issue = 0),
            sample(day = 20000102), sample(day = 20000230), sample(pages = 9), sample(cutoff = 20000102))) {
            assertThrows(Exception::class.java) { Gazette.read(bad.inputStream()) }
        }
    }

    @Test fun distinguishStatutesFromOtherReferencesInTheSameRequest() {
        val index = CitationIndex(emptyList())
        for (prefix in listOf("", "Ν. ", "Νόμος ", "nomos ", "Law ", "Ligji nr. ", "Legea nr. ", "Закон № ", "Закон бр. ", "Kanun ")) {
            assertEquals(listOf("3000/2001"), index.lookup(prefix + "3000 / 2001")?.laws)
        }
        assertEquals(listOf("3000/2001"), index.lookup("3000/2001 sayılı Kanun")?.laws)
        val reply = index.lookup("Δες τον ν. 3000/2001, το π.δ. 3020/2001 και τον Ν. 3001/2001.")
        assertEquals(listOf("3000/2001", "3001/2001"), reply?.laws)
        for (text in listOf("ΦΕΚ Β΄ 3000/2001", "Regulation 3000/2001", "Π.Δ. 3000/2001",
            "12/04/2001", "ref: 3000/2001", "αρ. πρωτ. 3000/2001", "Ν. 3000/2001/2", "Ν. 3000/2001B",
            "Regulation n. 3000/2001", "Ν. 3000/2001/ΕΕ")) {
            assertTrue(text, index.lookup(text)?.laws.isNullOrEmpty())
        }
    }
}
