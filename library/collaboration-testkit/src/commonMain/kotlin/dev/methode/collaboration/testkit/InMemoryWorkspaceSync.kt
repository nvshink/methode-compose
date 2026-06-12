package dev.methode.collaboration.testkit

import dev.methode.collaboration.core.AssetId
import dev.methode.collaboration.core.AttachmentMutation
import dev.methode.collaboration.core.AttachmentRecord
import dev.methode.collaboration.core.DeviceId
import dev.methode.collaboration.core.DeviceSyncCursor
import dev.methode.collaboration.core.DocumentDelta
import dev.methode.collaboration.core.DocumentId
import dev.methode.collaboration.core.DocumentSyncState
import dev.methode.collaboration.core.EntryId
import dev.methode.collaboration.core.LocalSyncStore
import dev.methode.collaboration.core.ManifestMutation
import dev.methode.collaboration.core.ManifestSyncState
import dev.methode.collaboration.core.OutboxOperation
import dev.methode.collaboration.core.ParticipantId
import dev.methode.collaboration.core.PermissionMutation
import dev.methode.collaboration.core.SyncEnvelope
import dev.methode.collaboration.core.SyncIds
import dev.methode.collaboration.core.WorkspaceEntryRecord
import dev.methode.collaboration.core.WorkspaceEntryType
import dev.methode.collaboration.core.WorkspaceId
import dev.methode.collaboration.core.WorkspaceRole
import dev.methode.collaboration.core.WorkspaceSyncReducer
import dev.methode.collaboration.core.WorkspaceSyncState
import dev.methode.document.markdown.MarkdownDocumentAdapter
import dev.methode.document.markdown.MarkdownMaterializer

class InMemoryWorkspaceReplica(
    val workspaceId: WorkspaceId,
) {
    private var state = WorkspaceSyncState(
        workspaceId = workspaceId,
        manifestSyncState = ManifestSyncState(workspaceId = workspaceId),
    )
    private val log = mutableListOf<SyncEnvelope>()

    fun snapshot(): WorkspaceSyncState = state

    fun submit(envelope: SyncEnvelope) {
        state = WorkspaceSyncReducer.apply(state, envelope, markRemoteApplied = false)
        if (log.none { it.operationId == envelope.operationId }) {
            log += envelope
        }
    }

    fun since(indexExclusive: Int): List<SyncEnvelope> = log.drop(indexExclusive)

    fun logSize(): Int = log.size
}

class WorkspaceSyncClient(
    val deviceId: DeviceId,
    private val replica: InMemoryWorkspaceReplica,
    initialState: WorkspaceSyncState = WorkspaceSyncState(
        workspaceId = replica.workspaceId,
        manifestSyncState = ManifestSyncState(workspaceId = replica.workspaceId),
        deviceCursors = mapOf(deviceId to DeviceSyncCursor(workspaceId = replica.workspaceId, deviceId = deviceId)),
    ),
) {
    private val store = LocalSyncStore(initialState)
    private var remoteLogCursor: Int = 0
    private var connected: Boolean = true
    val participantId: ParticipantId = ParticipantId(deviceId.value.removePrefix("dev_").let { "user_$it" })

    fun state(): WorkspaceSyncState = store.snapshot()

    fun bootstrapRoot(name: String = "workspace", nowEpochMs: Long = 0): EntryId {
        if (state().participants.isEmpty()) {
            grantRole(participantId = participantId, role = WorkspaceRole.Owner, nowEpochMs = nowEpochMs)
        }
        val rootId = SyncIds.entryId("root")
        createDirectory(parentEntryId = null, entryId = rootId, name = name, nowEpochMs = nowEpochMs)
        flush()
        sync()
        return rootId
    }

    fun createDirectory(
        parentEntryId: EntryId?,
        name: String,
        nowEpochMs: Long = 0,
        entryId: EntryId = SyncIds.entryId(),
    ): EntryId {
        val directory = WorkspaceEntryRecord(
            workspaceId = replica.workspaceId,
            entryId = entryId,
            parentEntryId = parentEntryId,
            documentId = null,
            type = WorkspaceEntryType.Directory,
            name = name,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            version = 0,
        )
        stageManifest(
            ManifestMutation.CreateEntry(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                baseVersion = state().manifestSyncState.version,
                committedAtEpochMs = nowEpochMs,
                entry = directory,
            ),
        )
        return entryId
    }

    fun createMarkdownEntry(parentEntryId: EntryId, name: String, markdown: String, nowEpochMs: Long = 0): Pair<EntryId, DocumentId> {
        val entryId = SyncIds.entryId()
        val documentId = SyncIds.documentId()
        val document = MarkdownDocumentAdapter.fromMarkdown(markdown)
        val entry = WorkspaceEntryRecord(
            workspaceId = replica.workspaceId,
            entryId = entryId,
            parentEntryId = parentEntryId,
            documentId = documentId,
            type = WorkspaceEntryType.Document,
            name = name,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
        )
        replaceDocument(documentId, MarkdownMaterializer.materialize(document), nowEpochMs)
        stageManifest(
            ManifestMutation.CreateEntry(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                baseVersion = state().manifestSyncState.version,
                committedAtEpochMs = nowEpochMs,
                entry = entry,
            ),
        )
        return entryId to documentId
    }

    fun renameEntry(entryId: EntryId, name: String, nowEpochMs: Long = 0) {
        stageManifest(
            ManifestMutation.RenameEntry(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                baseVersion = state().manifestSyncState.version,
                committedAtEpochMs = nowEpochMs,
                entryId = entryId,
                name = name,
            ),
        )
    }

    fun moveEntry(entryId: EntryId, parentEntryId: EntryId?, nowEpochMs: Long = 0) {
        stageManifest(
            ManifestMutation.MoveEntry(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                baseVersion = state().manifestSyncState.version,
                committedAtEpochMs = nowEpochMs,
                entryId = entryId,
                parentEntryId = parentEntryId,
            ),
        )
    }

    fun deleteEntry(entryId: EntryId, nowEpochMs: Long = 0) {
        stageManifest(
            ManifestMutation.DeleteEntry(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                baseVersion = state().manifestSyncState.version,
                committedAtEpochMs = nowEpochMs,
                entryId = entryId,
            ),
        )
    }

    fun restoreEntry(entryId: EntryId, nowEpochMs: Long = 0) {
        stageManifest(
            ManifestMutation.RestoreEntry(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                baseVersion = state().manifestSyncState.version,
                committedAtEpochMs = nowEpochMs,
                entryId = entryId,
            ),
        )
    }

    fun replaceDocument(documentId: DocumentId, markdown: String, nowEpochMs: Long = 0) {
        val syncState = state().documentSyncStates[documentId]
            ?: DocumentSyncState(workspaceId = replica.workspaceId, documentId = documentId)
        val previous = state().documents[documentId]?.document
        val document = MarkdownDocumentAdapter.fromMarkdown(markdown, previousDocument = previous)
        val delta = WorkspaceSyncReducer.replaceDocumentDelta(
            workspaceId = replica.workspaceId,
            documentId = documentId,
            deviceId = deviceId,
            baseVersion = syncState.version,
            committedAtEpochMs = nowEpochMs,
            document = document,
        )
        stageDocument(delta)
    }

    fun grantRole(participantId: ParticipantId, role: WorkspaceRole, nowEpochMs: Long = 0) {
        val mutation = PermissionMutation.GrantRole(
            operationId = SyncIds.operationId(),
            workspaceId = replica.workspaceId,
            deviceId = deviceId,
            committedAtEpochMs = nowEpochMs,
            participantId = participantId,
            role = role,
        )
        stagePermission(mutation)
    }

    fun revokeRole(participantId: ParticipantId, nowEpochMs: Long = 0) {
        val mutation = PermissionMutation.RevokeRole(
            operationId = SyncIds.operationId(),
            workspaceId = replica.workspaceId,
            deviceId = deviceId,
            committedAtEpochMs = nowEpochMs,
            participantId = participantId,
        )
        stagePermission(mutation)
    }

    fun putAttachment(entryId: EntryId, name: String, bytes: ByteArray, contentType: String, nowEpochMs: Long = 0): AssetId {
        val assetId = SyncIds.assetId()
        val attachment = AttachmentRecord(
            workspaceId = replica.workspaceId,
            assetId = assetId,
            entryId = entryId,
            name = name,
            contentType = contentType,
            bytes = bytes,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
        )
        stageAttachment(
            AttachmentMutation.PutAsset(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                committedAtEpochMs = nowEpochMs,
                attachment = attachment,
            ),
        )
        return assetId
    }

    fun deleteAttachment(assetId: AssetId, nowEpochMs: Long = 0) {
        stageAttachment(
            AttachmentMutation.DeleteAsset(
                operationId = SyncIds.operationId(),
                workspaceId = replica.workspaceId,
                deviceId = deviceId,
                committedAtEpochMs = nowEpochMs,
                assetId = assetId,
            ),
        )
    }

    fun disconnect() {
        connected = false
    }

    fun reconnect() {
        connected = true
        flush()
        sync()
    }

    fun flush() {
        if (!connected) return
        state().outbox
            .filterNot(OutboxOperation::acknowledged)
            .forEach { operation ->
                replica.submit(operation.envelope)
                store.acknowledge(operation.envelope.operationId)
            }
        store.drainAcknowledged()
        refreshCursor()
    }

    fun sync() {
        if (!connected) return
        val remote = replica.since(remoteLogCursor)
        if (remote.isEmpty()) return

        var nextState = state()
        remote.forEach { envelope ->
            if (envelope.deviceId != deviceId) {
                nextState = WorkspaceSyncReducer.apply(nextState, envelope, markRemoteApplied = true)
            }
        }
        remoteLogCursor = replica.logSize()
        store.replace(nextState)
        refreshCursor()
    }

    fun importReplicaSnapshot() {
        val snapshot = replica.snapshot()
        store.replace(
            snapshot.copy(
                outbox = state().outbox,
                deviceCursors = snapshot.deviceCursors + (
                    deviceId to DeviceSyncCursor(
                        workspaceId = replica.workspaceId,
                        deviceId = deviceId,
                        manifestVersion = snapshot.manifestSyncState.version,
                        documentVersions = snapshot.documentSyncStates.mapValues { it.value.version },
                        attachmentVersion = snapshot.attachmentSyncState.version,
                    )
                ),
            ),
        )
        remoteLogCursor = replica.logSize()
    }

    private fun stageManifest(mutation: ManifestMutation) {
        val envelope = SyncEnvelope.Manifest(mutation)
        store.replace(WorkspaceSyncReducer.apply(state(), envelope, markRemoteApplied = false))
        store.enqueue(envelope)
    }

    private fun stageDocument(delta: DocumentDelta) {
        val envelope = SyncEnvelope.Document(delta)
        store.replace(WorkspaceSyncReducer.apply(state(), envelope, markRemoteApplied = false))
        store.enqueue(envelope)
    }

    private fun stagePermission(mutation: PermissionMutation) {
        val envelope = SyncEnvelope.Permission(mutation)
        store.replace(WorkspaceSyncReducer.apply(state(), envelope, markRemoteApplied = false))
        store.enqueue(envelope)
    }

    private fun stageAttachment(mutation: AttachmentMutation) {
        val envelope = SyncEnvelope.Attachment(mutation)
        store.replace(WorkspaceSyncReducer.apply(state(), envelope, markRemoteApplied = false))
        store.enqueue(envelope)
    }

    private fun refreshCursor() {
        val current = state()
        store.replace(
            current.copy(
                deviceCursors = current.deviceCursors + (
                    deviceId to DeviceSyncCursor(
                        workspaceId = replica.workspaceId,
                        deviceId = deviceId,
                        manifestVersion = current.manifestSyncState.version,
                        documentVersions = current.documentSyncStates.mapValues { it.value.version },
                        attachmentVersion = current.attachmentSyncState.version,
                    )
                ),
            ),
        )
    }
}
