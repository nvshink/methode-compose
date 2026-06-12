package dev.methode.collaboration.core

import dev.methode.document.core.DocumentTransaction
import dev.methode.document.core.RichTextDocument
import kotlin.random.Random

@JvmInline
value class WorkspaceId(val value: String)

@JvmInline
value class EntryId(val value: String)

@JvmInline
value class DocumentId(val value: String)

@JvmInline
value class DeviceId(val value: String)

@JvmInline
value class OperationId(val value: String)

@JvmInline
value class ParticipantId(val value: String)

@JvmInline
value class AssetId(val value: String)

enum class WorkspaceEntryType {
    Directory,
    Document,
    Asset,
}

enum class WorkspaceRole {
    Owner,
    Editor,
    Viewer,
}

data class WorkspaceEntryRecord(
    val workspaceId: WorkspaceId,
    val entryId: EntryId,
    val parentEntryId: EntryId?,
    val documentId: DocumentId?,
    val type: WorkspaceEntryType,
    val name: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    val version: Long = 0,
) {
    val isDeleted: Boolean get() = deletedAtEpochMs != null
}

data class DocumentRecord(
    val workspaceId: WorkspaceId,
    val documentId: DocumentId,
    val document: RichTextDocument,
    val version: Long = 0,
)

data class AttachmentRecord(
    val workspaceId: WorkspaceId,
    val assetId: AssetId,
    val entryId: EntryId,
    val name: String,
    val contentType: String,
    val bytes: ByteArray,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    val version: Long = 0,
) {
    val isDeleted: Boolean get() = deletedAtEpochMs != null
}

data class WorkspaceParticipant(
    val workspaceId: WorkspaceId,
    val participantId: ParticipantId,
    val role: WorkspaceRole,
    val grantedAtEpochMs: Long,
    val revokedAtEpochMs: Long? = null,
) {
    val isActive: Boolean get() = revokedAtEpochMs == null
}

sealed interface ManifestMutation {
    val operationId: OperationId
    val workspaceId: WorkspaceId
    val deviceId: DeviceId
    val baseVersion: Long
    val committedAtEpochMs: Long

    data class CreateEntry(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val baseVersion: Long,
        override val committedAtEpochMs: Long,
        val entry: WorkspaceEntryRecord,
    ) : ManifestMutation

    data class RenameEntry(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val baseVersion: Long,
        override val committedAtEpochMs: Long,
        val entryId: EntryId,
        val name: String,
    ) : ManifestMutation

    data class MoveEntry(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val baseVersion: Long,
        override val committedAtEpochMs: Long,
        val entryId: EntryId,
        val parentEntryId: EntryId?,
    ) : ManifestMutation

    data class DeleteEntry(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val baseVersion: Long,
        override val committedAtEpochMs: Long,
        val entryId: EntryId,
    ) : ManifestMutation

    data class RestoreEntry(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val baseVersion: Long,
        override val committedAtEpochMs: Long,
        val entryId: EntryId,
    ) : ManifestMutation
}

data class DocumentDelta(
    val operationId: OperationId,
    val workspaceId: WorkspaceId,
    val documentId: DocumentId,
    val deviceId: DeviceId,
    val baseVersion: Long,
    val committedAtEpochMs: Long,
    val mutation: DocumentMutation,
)

sealed interface DocumentMutation {
    data class ApplyTransaction(
        val transaction: DocumentTransaction,
    ) : DocumentMutation

    data class ReplaceDocument(
        val document: RichTextDocument,
    ) : DocumentMutation
}

data class ManifestSyncState(
    val workspaceId: WorkspaceId,
    val version: Long = 0,
    val appliedOperationIds: Set<OperationId> = emptySet(),
)

data class DocumentSyncState(
    val workspaceId: WorkspaceId,
    val documentId: DocumentId,
    val version: Long = 0,
    val appliedOperationIds: Set<OperationId> = emptySet(),
)

data class DeviceSyncCursor(
    val workspaceId: WorkspaceId,
    val deviceId: DeviceId,
    val manifestVersion: Long = 0,
    val documentVersions: Map<DocumentId, Long> = emptyMap(),
    val attachmentVersion: Long = 0,
)

data class AttachmentSyncState(
    val workspaceId: WorkspaceId,
    val version: Long = 0,
    val appliedOperationIds: Set<OperationId> = emptySet(),
)

sealed interface PermissionMutation {
    val operationId: OperationId
    val workspaceId: WorkspaceId
    val deviceId: DeviceId
    val committedAtEpochMs: Long

    data class GrantRole(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val committedAtEpochMs: Long,
        val participantId: ParticipantId,
        val role: WorkspaceRole,
    ) : PermissionMutation

    data class RevokeRole(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val committedAtEpochMs: Long,
        val participantId: ParticipantId,
    ) : PermissionMutation
}

sealed interface AttachmentMutation {
    val operationId: OperationId
    val workspaceId: WorkspaceId
    val deviceId: DeviceId
    val committedAtEpochMs: Long

    data class PutAsset(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val committedAtEpochMs: Long,
        val attachment: AttachmentRecord,
    ) : AttachmentMutation

    data class DeleteAsset(
        override val operationId: OperationId,
        override val workspaceId: WorkspaceId,
        override val deviceId: DeviceId,
        override val committedAtEpochMs: Long,
        val assetId: AssetId,
    ) : AttachmentMutation
}

sealed interface SyncEnvelope {
    val operationId: OperationId
    val workspaceId: WorkspaceId
    val deviceId: DeviceId

    data class Manifest(
        val mutation: ManifestMutation,
    ) : SyncEnvelope {
        override val operationId: OperationId get() = mutation.operationId
        override val workspaceId: WorkspaceId get() = mutation.workspaceId
        override val deviceId: DeviceId get() = mutation.deviceId
    }

    data class Document(
        val delta: DocumentDelta,
    ) : SyncEnvelope {
        override val operationId: OperationId get() = delta.operationId
        override val workspaceId: WorkspaceId get() = delta.workspaceId
        override val deviceId: DeviceId get() = delta.deviceId
    }

    data class Permission(
        val mutation: PermissionMutation,
    ) : SyncEnvelope {
        override val operationId: OperationId get() = mutation.operationId
        override val workspaceId: WorkspaceId get() = mutation.workspaceId
        override val deviceId: DeviceId get() = mutation.deviceId
    }

    data class Attachment(
        val mutation: AttachmentMutation,
    ) : SyncEnvelope {
        override val operationId: OperationId get() = mutation.operationId
        override val workspaceId: WorkspaceId get() = mutation.workspaceId
        override val deviceId: DeviceId get() = mutation.deviceId
    }
}

data class OutboxOperation(
    val sequence: Long,
    val envelope: SyncEnvelope,
    val durable: Boolean = true,
    val acknowledged: Boolean = false,
)

data class WorkspaceSyncState(
    val workspaceId: WorkspaceId,
    val entries: Map<EntryId, WorkspaceEntryRecord> = emptyMap(),
    val documents: Map<DocumentId, DocumentRecord> = emptyMap(),
    val attachments: Map<AssetId, AttachmentRecord> = emptyMap(),
    val participants: Map<ParticipantId, WorkspaceParticipant> = emptyMap(),
    val manifestSyncState: ManifestSyncState = ManifestSyncState(workspaceId),
    val documentSyncStates: Map<DocumentId, DocumentSyncState> = emptyMap(),
    val attachmentSyncState: AttachmentSyncState = AttachmentSyncState(workspaceId),
    val outbox: List<OutboxOperation> = emptyList(),
    val appliedRemoteOperations: Set<OperationId> = emptySet(),
    val deviceCursors: Map<DeviceId, DeviceSyncCursor> = emptyMap(),
) {
    fun liveEntries(): List<WorkspaceEntryRecord> =
        entries.values.filterNot(WorkspaceEntryRecord::isDeleted).sortedBy { it.name }

    fun activeRole(participantId: ParticipantId): WorkspaceRole? =
        participants[participantId]?.takeIf(WorkspaceParticipant::isActive)?.role
}

object SyncIds {
    fun workspaceId(seed: String = randomHex()): WorkspaceId = WorkspaceId("ws_$seed")
    fun entryId(seed: String = randomHex()): EntryId = EntryId("entry_$seed")
    fun documentId(seed: String = randomHex()): DocumentId = DocumentId("doc_$seed")
    fun deviceId(seed: String = randomHex()): DeviceId = DeviceId("dev_$seed")
    fun operationId(seed: String = randomHex()): OperationId = OperationId("op_$seed")
    fun participantId(seed: String = randomHex()): ParticipantId = ParticipantId("user_$seed")
    fun assetId(seed: String = randomHex()): AssetId = AssetId("asset_$seed")

    private fun randomHex(length: Int = 12): String =
        buildString(length) {
            repeat(length) {
                append("0123456789abcdef"[Random.nextInt(16)])
            }
        }
}

object WorkspacePaths {
    fun relativePath(entries: Map<EntryId, WorkspaceEntryRecord>, entryId: EntryId): String {
        val segments = mutableListOf<String>()
        var current = entries[entryId]
        while (current != null) {
            segments += current.name
            current = current.parentEntryId?.let(entries::get)
        }
        return segments.asReversed().joinToString("/")
    }
}
