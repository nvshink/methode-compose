package dev.methode.document.storage.file

import dev.methode.document.core.SaveResult
import java.nio.file.Files
import kotlin.io.path.deleteIfExists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class TextFileStorageAdapterTest {
    @Test
    fun `load missing file returns default without revision`() = runTest {
        val file = Files.createTempDirectory("doc-file-test").resolve("missing.txt")
        val adapter = TextFileStorageAdapter(defaultValue = "seed")

        val loaded = adapter.load(file)

        assertEquals("seed", loaded.value)
        assertNull(loaded.revision)
    }

    @Test
    fun `save and load round trip with optimistic revision`() = runTest {
        val dir = Files.createTempDirectory("doc-file-test")
        val file = dir.resolve("note.txt")
        val adapter = TextFileStorageAdapter()

        val firstSave = adapter.save(file, expectedRevision = null, value = "Hello")
        val firstRevision = (firstSave as SaveResult.Saved).revision
        val loaded = adapter.load(file)
        val secondSave = adapter.save(file, expectedRevision = loaded.revision, value = "Updated")

        assertEquals("Hello", loaded.value)
        assertEquals(firstRevision, loaded.revision)
        assertIs<SaveResult.Saved>(secondSave)

        file.deleteIfExists()
        dir.deleteIfExists()
    }

    @Test
    fun `save returns conflict when expected revision is stale`() = runTest {
        val dir = Files.createTempDirectory("doc-file-test")
        val file = dir.resolve("note.txt")
        val adapter = TextFileStorageAdapter()

        adapter.save(file, expectedRevision = null, value = "Hello")
        val stale = adapter.load(file).revision
        adapter.save(file, expectedRevision = stale, value = "Updated once")
        val conflict = adapter.save(file, expectedRevision = stale, value = "Updated twice")

        assertIs<SaveResult.Conflict>(conflict)

        file.deleteIfExists()
        dir.deleteIfExists()
    }
}
