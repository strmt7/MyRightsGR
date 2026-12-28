package gr.myrights.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantFilesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun storage() = AssistantFiles(folder.newFolder("private"), folder.newFolder("cache"))

    @Test fun removesOnlyOwnedFilesAndCanRunTwice() {
        val files = storage()
        assertFalse(files.hasFiles())
        val original = folder.newFile("selected.litertlm")
        val unrelatedFile = File(files.model.parentFile, "other")
        val unrelatedCache = File(files.cache.parentFile, "assistant-engine-old")
        for (f in listOf(original, unrelatedFile, unrelatedCache)) f.writeText("keep")
        files.partial.writeText("incomplete")
        assertTrue(files.hasFiles())
        files.model.writeText("unknown format")
        val nested = File(files.cache, "prepared/subdir")
        assertTrue(nested.mkdirs())
        File(nested, "weights").writeText("cached")
        assertTrue(files.remove())
        assertFalse(files.hasFiles())
        assertTrue(files.remove())
        for (f in listOf(original, unrelatedFile, unrelatedCache)) assertEquals("keep", f.readText())
    }

    @Test fun aBlockedPartialDoesNotHideTheFailureOrKeepTheModelAndCache() {
        val files = storage()
        assertTrue(files.partial.mkdir())
        val child = File(files.partial, "unexpected")
        child.writeText("do not descend")
        files.model.writeText("private")
        assertTrue(files.cache.mkdir())
        File(files.cache, "data").writeText("weights")
        assertFalse(files.remove())
        assertTrue(files.hasFiles())
        assertFalse(files.model.exists())
        assertFalse(files.cache.exists())
        assertEquals("do not descend", child.readText())
        assertTrue(child.delete())
        assertTrue(files.remove())
        assertFalse(files.hasFiles())
    }

    @Test fun replacingTheCacheKeepsTheInstalledModel() {
        val files = storage()
        files.model.writeText("old")
        assertTrue(files.cache.mkdir())
        File(files.cache, "data").writeText("weights")
        assertTrue(files.discardCache())
        assertTrue(files.discardCache())
        assertEquals("old", files.model.readText())
        assertTrue(files.hasFiles())
    }
}
