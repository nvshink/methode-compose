package dev.methode.document.storage.file

import dev.methode.document.core.DocumentStorageAdapter
import dev.methode.document.core.Revision
import dev.methode.document.core.SaveResult
import dev.methode.document.core.StoredDocument
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

class TextFileStorageAdapter(
    private val defaultValue: String = "",
) : DocumentStorageAdapter<Path, String> {
    override suspend fun load(key: Path): StoredDocument<String> {
        if (!Files.exists(key)) {
            return StoredDocument(
                value = defaultValue,
                revision = null,
                metadata = mapOf("exists" to "false"),
            )
        }

        val bytes = Files.readAllBytes(key)
        return StoredDocument(
            value = bytes.toString(StandardCharsets.UTF_8),
            revision = revisionOf(bytes),
            metadata = mapOf(
                "exists" to "true",
                "sizeBytes" to bytes.size.toString(),
            ),
        )
    }

    override suspend fun save(
        key: Path,
        expectedRevision: Revision?,
        value: String,
    ): SaveResult {
        val current = load(key)
        if (current.revision != expectedRevision) {
            return SaveResult.Conflict(actualRevision = current.revision)
        }

        Files.createDirectories(key.toAbsolutePath().parent)
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        val temp = Files.createTempFile(key.toAbsolutePath().parent, key.fileName.toString(), ".tmp")
        return try {
            Files.write(temp, bytes)
            Files.move(
                temp,
                key,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
            SaveResult.Saved(revisionOf(bytes))
        } catch (error: Exception) {
            runCatching { Files.deleteIfExists(temp) }
            SaveResult.Failed(error.message ?: "Failed to save file '${key.fileName}'.")
        }
    }

    private fun revisionOf(bytes: ByteArray): Revision {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return Revision(digest.joinToString(separator = "") { "%02x".format(it) })
    }
}
