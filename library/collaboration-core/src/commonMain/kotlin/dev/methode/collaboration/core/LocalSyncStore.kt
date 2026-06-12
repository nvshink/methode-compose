package dev.methode.collaboration.core

class LocalSyncStore(
    initialState: WorkspaceSyncState,
) {
    private var state: WorkspaceSyncState = initialState
    private var nextSequence: Long = initialState.outbox.maxOfOrNull(OutboxOperation::sequence)?.plus(1) ?: 1

    fun snapshot(): WorkspaceSyncState = state

    fun enqueue(envelope: SyncEnvelope): OutboxOperation {
        val operation = OutboxOperation(sequence = nextSequence++, envelope = envelope)
        state = state.copy(outbox = state.outbox + operation)
        return operation
    }

    fun acknowledge(operationId: OperationId) {
        state = state.copy(
            outbox = state.outbox.map { op ->
                if (op.envelope.operationId == operationId) op.copy(acknowledged = true) else op
            },
        )
    }

    fun drainAcknowledged() {
        state = state.copy(outbox = state.outbox.filterNot(OutboxOperation::acknowledged))
    }

    fun replace(next: WorkspaceSyncState) {
        state = next
    }
}
