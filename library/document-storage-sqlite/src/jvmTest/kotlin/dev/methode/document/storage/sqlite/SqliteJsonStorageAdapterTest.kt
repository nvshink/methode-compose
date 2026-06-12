package dev.methode.document.storage.sqlite

import dev.methode.document.core.SaveResult
import java.nio.file.Files
import kotlin.io.path.absolutePathString
import kotlin.io.path.deleteIfExists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SqliteJsonStorageAdapterTest {
    private val json = Json { prettyPrint = false }

    @Test
    fun `load missing row returns default json and null revision`() = runTest {
        val db = Files.createTempFile("doc-sqlite-test", ".db")
        val adapter = SqliteJsonStorageAdapter(jdbcUrl = "jdbc:sqlite:${db.absolutePathString()}")

        val loaded = adapter.load("missing")

        assertEquals(json.parseToJsonElement("{}"), loaded.value)
        assertNull(loaded.revision)

        db.deleteIfExists()
    }

    @Test
    fun `save increments revision and round trips json`() = runTest {
        val db = Files.createTempFile("doc-sqlite-test", ".db")
        val adapter = SqliteJsonStorageAdapter(jdbcUrl = "jdbc:sqlite:${db.absolutePathString()}")
        val first = buildJsonObject { put("title", "Hello") }
        val second = buildJsonObject { put("title", "Updated") }

        val firstSave = adapter.save("doc-1", null, first)
        val firstRevision = (firstSave as SaveResult.Saved).revision
        val loaded = adapter.load("doc-1")
        val secondSave = adapter.save("doc-1", loaded.revision, second)

        assertEquals(first, loaded.value)
        assertEquals(firstRevision, loaded.revision)
        assertEquals("2", (secondSave as SaveResult.Saved).revision?.value)

        db.deleteIfExists()
    }

    @Test
    fun `save returns conflict on stale revision`() = runTest {
        val db = Files.createTempFile("doc-sqlite-test", ".db")
        val adapter = SqliteJsonStorageAdapter(jdbcUrl = "jdbc:sqlite:${db.absolutePathString()}")
        val first = buildJsonObject { put("title", "Hello") }
        val second = buildJsonObject { put("title", "Updated") }

        adapter.save("doc-1", null, first)
        val stale = adapter.load("doc-1").revision
        adapter.save("doc-1", stale, second)
        val conflict = adapter.save("doc-1", stale, first)

        assertIs<SaveResult.Conflict>(conflict)
        assertEquals("2", conflict.actualRevision?.value)

        db.deleteIfExists()
    }
}
