package dev.methode.document.storage.sqlite

import dev.methode.document.core.DocumentStorageAdapter
import dev.methode.document.core.Revision
import dev.methode.document.core.SaveResult
import dev.methode.document.core.StoredDocument
import java.sql.Connection
import java.sql.DriverManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class SqliteJsonStorageAdapter(
    private val jdbcUrl: String,
    private val tableName: String = "documents",
    private val documentIdColumn: String = "document_id",
    private val json: Json = Json { prettyPrint = false },
    private val defaultValue: JsonElement = json.parseToJsonElement("{}"),
) : DocumentStorageAdapter<String, JsonElement> {
    init {
        connection().use { connection ->
            connection.createStatement().use { statement ->
                statement.executeUpdate(
                    """
                    create table if not exists $tableName (
                        $documentIdColumn text primary key,
                        content_json text not null,
                        revision integer not null
                    )
                    """.trimIndent(),
                )
            }
        }
    }

    override suspend fun load(key: String): StoredDocument<JsonElement> =
        connection().use { connection ->
            connection.prepareStatement(
                """
                select content_json, revision
                from $tableName
                where $documentIdColumn = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, key)
                statement.executeQuery().use { rs ->
                    if (!rs.next()) {
                        return StoredDocument(
                            value = defaultValue,
                            revision = null,
                            metadata = mapOf("exists" to "false"),
                        )
                    }
                    StoredDocument(
                        value = json.parseToJsonElement(rs.getString("content_json")),
                        revision = Revision(rs.getLong("revision").toString()),
                        metadata = mapOf("exists" to "true"),
                    )
                }
            }
        }

    override suspend fun save(
        key: String,
        expectedRevision: Revision?,
        value: JsonElement,
    ): SaveResult =
        connection().use { connection ->
            connection.autoCommit = false
            try {
                val current = selectCurrent(connection, key)
                if (current?.first != expectedRevision) {
                    connection.rollback()
                    return SaveResult.Conflict(actualRevision = current?.first)
                }

                val nextRevision = Revision(((current?.first?.value?.toLongOrNull() ?: 0L) + 1L).toString())
                val content = json.encodeToString(JsonElement.serializer(), value)
                if (current == null) {
                    connection.prepareStatement(
                        """
                        insert into $tableName ($documentIdColumn, content_json, revision)
                        values (?, ?, ?)
                        """.trimIndent(),
                    ).use { statement ->
                        statement.setString(1, key)
                        statement.setString(2, content)
                        statement.setLong(3, nextRevision.value.toLong())
                        statement.executeUpdate()
                    }
                } else {
                    connection.prepareStatement(
                        """
                        update $tableName
                        set content_json = ?, revision = ?
                        where $documentIdColumn = ?
                        """.trimIndent(),
                    ).use { statement ->
                        statement.setString(1, content)
                        statement.setLong(2, nextRevision.value.toLong())
                        statement.setString(3, key)
                        statement.executeUpdate()
                    }
                }
                connection.commit()
                SaveResult.Saved(nextRevision)
            } catch (error: Exception) {
                runCatching { connection.rollback() }
                SaveResult.Failed(error.message ?: "Failed to save document '$key'.")
            } finally {
                runCatching { connection.autoCommit = true }
            }
        }

    private fun selectCurrent(connection: Connection, key: String): Pair<Revision, JsonElement>? =
        connection.prepareStatement(
            """
            select content_json, revision
            from $tableName
            where $documentIdColumn = ?
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, key)
            statement.executeQuery().use { rs ->
                if (!rs.next()) return null
                Revision(rs.getLong("revision").toString()) to json.parseToJsonElement(rs.getString("content_json"))
            }
        }

    private fun connection(): Connection = DriverManager.getConnection(jdbcUrl)
}
