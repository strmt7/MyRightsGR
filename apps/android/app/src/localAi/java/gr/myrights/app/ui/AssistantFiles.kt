package gr.myrights.app.ui

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

// Only these three app-private names belong to the assistant. The document
// selected in Android's picker is the user's original and never enters here.
internal class AssistantFiles(privateDir: File, cacheDir: File) {
    val model = File(privateDir, "assistant.litertlm")
    val partial = File(privateDir, "assistant.partial")
    val cache = File(cacheDir, "assistant-engine")

    // A cancelled import or an unrecognised copy must still be removable.
    fun hasFiles() = listOf(model, partial, cache).any {
        !Files.notExists(it.toPath(), LinkOption.NOFOLLOW_LINKS)
    }

    private fun delete(path: Path): Boolean = try {
        Files.deleteIfExists(path)
        true
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    fun discardCache(): Boolean {
        var complete = true
        // Walk only the engine cache. Do not follow links to other directories.
        val visitor = object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!delete(file)) complete = false
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                // Android may have evicted a file while we were walking the cache.
                if (exc !is NoSuchFileException) complete = false
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (!delete(dir) || (exc != null && exc !is NoSuchFileException)) complete = false
                return FileVisitResult.CONTINUE
            }
        }
        try {
            Files.walkFileTree(cache.toPath(), visitor)
        } catch (_: IOException) {
            return false
        } catch (_: SecurityException) {
            return false
        }
        return complete
    }

    fun remove(): Boolean {
        // Do not short-circuit. A failed deletion must not spare other files.
        val modelGone = delete(model.toPath())
        val partialGone = delete(partial.toPath())
        val cacheGone = discardCache()
        return modelGone && partialGone && cacheGone && !hasFiles()
    }
}
