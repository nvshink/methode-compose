package dev.methode.sample.android.feature.editor

import dev.methode.document.core.DocumentId
import dev.methode.document.core.DocumentStorageAdapter
import dev.methode.document.core.EditorDocument
import dev.methode.document.core.FieldKey
import dev.methode.document.core.Revision
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.RichTextField
import dev.methode.document.core.SaveResult
import dev.methode.document.core.StoredDocument
import dev.methode.document.json.JsonDocumentAdapter
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private val SampleBodyFieldKey = FieldKey("body")
private const val SampleSchemaId = "sample-rich-text"
private const val SampleSchemaVersion = 1

internal data class StoredJsonDocument(
    val json: String,
    val revision: Revision,
)

internal abstract class InMemoryJsonStorageAdapter(
    private val missingValue: String,
) : DocumentStorageAdapter<String, String> {
    protected abstract suspend fun readRecord(key: String): StoredJsonDocument?

    protected abstract suspend fun writeRecord(key: String, record: StoredJsonDocument)

    override suspend fun load(key: String): StoredDocument<String> {
        val record = readRecord(key)
        return if (record == null) {
            StoredDocument(
                value = missingValue,
                revision = null,
                metadata = mapOf("exists" to "false"),
            )
        } else {
            StoredDocument(
                value = record.json,
                revision = record.revision,
                metadata = mapOf("exists" to "true"),
            )
        }
    }

    override suspend fun save(
        key: String,
        expectedRevision: Revision?,
        value: String,
    ): SaveResult {
        val current = readRecord(key)
        if (current?.revision != expectedRevision) {
            return SaveResult.Conflict(actualRevision = current?.revision)
        }

        val nextRevision = Revision(((current?.revision?.value?.toLongOrNull() ?: 0L) + 1L).toString())
        writeRecord(key, StoredJsonDocument(json = value, revision = nextRevision))
        return SaveResult.Saved(nextRevision)
    }
}

/**
 * Sample-only local adapter that represents a Room-backed table.
 * The sample keeps the persistence mechanics in-app so the editor can focus on adapter boundaries.
 */
internal class RoomJsonStorageAdapter(
    missingValue: String,
) : InMemoryJsonStorageAdapter(missingValue) {
    override suspend fun readRecord(key: String): StoredJsonDocument? = records[key]

    override suspend fun writeRecord(key: String, record: StoredJsonDocument) {
        records[key] = record
    }

    private companion object {
        val records = linkedMapOf<String, StoredJsonDocument>()
    }
}

/**
 * Sample-only remote adapter that stands in for a MySQL-backed service boundary.
 */
internal class MySqlJsonStorageAdapter(
    missingValue: String,
    private val networkDelayMs: Long = 180,
) : InMemoryJsonStorageAdapter(missingValue) {
    override suspend fun readRecord(key: String): StoredJsonDocument? {
        delay(networkDelayMs)
        return records[key]
    }

    override suspend fun writeRecord(key: String, record: StoredJsonDocument) {
        delay(networkDelayMs)
        records[key] = record
    }

    private companion object {
        val records = linkedMapOf<String, StoredJsonDocument>()
    }
}

object SampleRichTextJsonCodec {
    private val adapter = JsonDocumentAdapter()
    private val json = Json { prettyPrint = true }

    fun emptySerializedValue(): String = json.encodeToString(
        JsonElement.serializer(),
        encode(RichTextDocument.empty(DocumentId("sample-document"))),
    )

    fun serialize(document: RichTextDocument): String =
        json.encodeToString(JsonElement.serializer(), encode(document))

    fun deserialize(source: String): RichTextDocument =
        requireNotNull(adapter.decode(json.parseToJsonElement(source)).document).sampleBody()

    private fun encode(document: RichTextDocument): JsonElement =
        requireNotNull(adapter.encode(document.asEditorDocument()).source)
}

private fun RichTextDocument.asEditorDocument(): EditorDocument =
    EditorDocument(
        id = DocumentId("${id.value}:editor"),
        schemaId = SampleSchemaId,
        schemaVersion = SampleSchemaVersion,
        fields = mapOf(SampleBodyFieldKey to RichTextField(SampleBodyFieldKey, this)),
    )

private fun EditorDocument.sampleBody(): RichTextDocument =
    requireNotNull((fields[SampleBodyFieldKey] as? RichTextField)?.document) {
        "Sample rich-text payload requires a '${SampleBodyFieldKey.value}' field."
    }
