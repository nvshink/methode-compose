package dev.methode.collaboration.core

import dev.methode.document.core.DocumentId as CoreDocumentId
import dev.methode.document.core.DocumentReducer
import dev.methode.document.core.RichTextDocument

object WorkspaceSyncReducer {
    fun apply(state: WorkspaceSyncState, envelope: SyncEnvelope, markRemoteApplied: Boolean): WorkspaceSyncState =
        when (envelope) {
            is SyncEnvelope.Manifest -> applyManifest(state, envelope.mutation, markRemoteApplied)
            is SyncEnvelope.Document -> applyDocument(state, envelope.delta, markRemoteApplied)
            is SyncEnvelope.Permission -> applyPermission(state, envelope.mutation, markRemoteApplied)
            is SyncEnvelope.Attachment -> applyAttachment(state, envelope.mutation, markRemoteApplied)
        }

    fun replaceDocumentDelta(
        workspaceId: WorkspaceId,
        documentId: DocumentId,
        deviceId: DeviceId,
        baseVersion: Long,
        committedAtEpochMs: Long,
        document: RichTextDocument,
        operationId: OperationId = SyncIds.operationId(),
    ): DocumentDelta =
        DocumentDelta(
            operationId = operationId,
            workspaceId = workspaceId,
            documentId = documentId,
            deviceId = deviceId,
            baseVersion = baseVersion,
            committedAtEpochMs = committedAtEpochMs,
            mutation = DocumentMutation.ReplaceDocument(document),
        )

    private fun applyManifest(
        state: WorkspaceSyncState,
        mutation: ManifestMutation,
        markRemoteApplied: Boolean,
    ): WorkspaceSyncState {
        requireCanWrite(state, mutation.deviceId)
        if (mutation.operationId in state.manifestSyncState.appliedOperationIds) return state

        val entries = state.entries.toMutableMap()
        when (mutation) {
            is ManifestMutation.CreateEntry -> entries[mutation.entry.entryId] = mutation.entry.copy(version = state.manifestSyncState.version + 1)
            is ManifestMutation.RenameEntry -> updateEntry(entries, mutation.entryId) { entry ->
                entry.copy(name = mutation.name, updatedAtEpochMs = mutation.committedAtEpochMs, version = state.manifestSyncState.version + 1)
            }

            is ManifestMutation.MoveEntry -> updateEntry(entries, mutation.entryId) { entry ->
                entry.copy(parentEntryId = mutation.parentEntryId, updatedAtEpochMs = mutation.committedAtEpochMs, version = state.manifestSyncState.version + 1)
            }

            is ManifestMutation.DeleteEntry -> updateEntry(entries, mutation.entryId) { entry ->
                entry.copy(deletedAtEpochMs = mutation.committedAtEpochMs, updatedAtEpochMs = mutation.committedAtEpochMs, version = state.manifestSyncState.version + 1)
            }

            is ManifestMutation.RestoreEntry -> updateEntry(entries, mutation.entryId) { entry ->
                entry.copy(deletedAtEpochMs = null, updatedAtEpochMs = mutation.committedAtEpochMs, version = state.manifestSyncState.version + 1)
            }
        }

        return state.copy(
            entries = entries,
            manifestSyncState = state.manifestSyncState.copy(
                version = state.manifestSyncState.version + 1,
                appliedOperationIds = state.manifestSyncState.appliedOperationIds + mutation.operationId,
            ),
            appliedRemoteOperations = if (markRemoteApplied) state.appliedRemoteOperations + mutation.operationId else state.appliedRemoteOperations,
        )
    }

    private fun applyDocument(
        state: WorkspaceSyncState,
        delta: DocumentDelta,
        markRemoteApplied: Boolean,
    ): WorkspaceSyncState {
        requireCanWrite(state, delta.deviceId)
        val currentSyncState = state.documentSyncStates[delta.documentId]
            ?: DocumentSyncState(workspaceId = delta.workspaceId, documentId = delta.documentId)
        if (delta.operationId in currentSyncState.appliedOperationIds) return state

        val currentDocument = state.documents[delta.documentId]
            ?: DocumentRecord(
                workspaceId = delta.workspaceId,
                documentId = delta.documentId,
                document = RichTextDocument.empty(CoreDocumentId(delta.documentId.value)),
                version = 0,
            )

        val nextDocument = when (val mutation = delta.mutation) {
            is DocumentMutation.ApplyTransaction -> DocumentReducer.apply(
                currentDocument.document,
                mutation.transaction,
            )
            is DocumentMutation.ReplaceDocument -> mutation.document
        }

        return state.copy(
            documents = state.documents + (
                delta.documentId to currentDocument.copy(
                    document = nextDocument,
                    version = currentDocument.version + 1,
                )
            ),
            documentSyncStates = state.documentSyncStates + (
                delta.documentId to currentSyncState.copy(
                    version = currentSyncState.version + 1,
                    appliedOperationIds = currentSyncState.appliedOperationIds + delta.operationId,
                )
            ),
            appliedRemoteOperations = if (markRemoteApplied) state.appliedRemoteOperations + delta.operationId else state.appliedRemoteOperations,
        )
    }

    private fun applyPermission(
        state: WorkspaceSyncState,
        mutation: PermissionMutation,
        markRemoteApplied: Boolean,
    ): WorkspaceSyncState {
        val participantId = participantForDevice(mutation.deviceId)
        val currentRole = state.activeRole(participantId)
        val bootstrapAllowed = state.participants.isEmpty()
        require(bootstrapAllowed || currentRole == WorkspaceRole.Owner) { "Only owner may change workspace permissions" }

        val participants = state.participants.toMutableMap()
        when (mutation) {
            is PermissionMutation.GrantRole -> participants[mutation.participantId] = WorkspaceParticipant(
                workspaceId = mutation.workspaceId,
                participantId = mutation.participantId,
                role = mutation.role,
                grantedAtEpochMs = mutation.committedAtEpochMs,
                revokedAtEpochMs = null,
            )

            is PermissionMutation.RevokeRole -> {
                val current = requireNotNull(participants[mutation.participantId]) { "Unknown participant: ${mutation.participantId.value}" }
                participants[mutation.participantId] = current.copy(revokedAtEpochMs = mutation.committedAtEpochMs)
            }
        }

        return state.copy(
            participants = participants,
            appliedRemoteOperations = if (markRemoteApplied) state.appliedRemoteOperations + mutation.operationId else state.appliedRemoteOperations,
        )
    }

    private fun applyAttachment(
        state: WorkspaceSyncState,
        mutation: AttachmentMutation,
        markRemoteApplied: Boolean,
    ): WorkspaceSyncState {
        requireCanWrite(state, mutation.deviceId)
        if (mutation.operationId in state.attachmentSyncState.appliedOperationIds) return state

        val attachments = state.attachments.toMutableMap()
        when (mutation) {
            is AttachmentMutation.PutAsset -> {
                attachments[mutation.attachment.assetId] = mutation.attachment.copy(version = state.attachmentSyncState.version + 1)
            }

            is AttachmentMutation.DeleteAsset -> {
                val current = requireNotNull(attachments[mutation.assetId]) { "Unknown asset: ${mutation.assetId.value}" }
                attachments[mutation.assetId] = current.copy(
                    deletedAtEpochMs = mutation.committedAtEpochMs,
                    updatedAtEpochMs = mutation.committedAtEpochMs,
                    version = state.attachmentSyncState.version + 1,
                )
            }
        }

        return state.copy(
            attachments = attachments,
            attachmentSyncState = state.attachmentSyncState.copy(
                version = state.attachmentSyncState.version + 1,
                appliedOperationIds = state.attachmentSyncState.appliedOperationIds + mutation.operationId,
            ),
            appliedRemoteOperations = if (markRemoteApplied) state.appliedRemoteOperations + mutation.operationId else state.appliedRemoteOperations,
        )
    }

    private fun updateEntry(
        entries: MutableMap<EntryId, WorkspaceEntryRecord>,
        entryId: EntryId,
        transform: (WorkspaceEntryRecord) -> WorkspaceEntryRecord,
    ) {
        val current = requireNotNull(entries[entryId]) { "Unknown entry: ${entryId.value}" }
        entries[entryId] = transform(current)
    }

    private fun participantForDevice(deviceId: DeviceId): ParticipantId = ParticipantId(deviceId.value.removePrefix("dev_").let { "user_$it" })

    private fun requireCanWrite(state: WorkspaceSyncState, deviceId: DeviceId) {
        val role = state.activeRole(participantForDevice(deviceId))
        val bootstrapAllowed = state.participants.isEmpty()
        require(
            bootstrapAllowed || role == WorkspaceRole.Owner || role == WorkspaceRole.Editor,
        ) { "Participant may not write workspace state" }
    }
}
