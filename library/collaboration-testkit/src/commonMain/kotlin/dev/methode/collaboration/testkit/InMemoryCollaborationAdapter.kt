package dev.methode.collaboration.testkit

import dev.methode.collaboration.core.CollaborationAdapter

class InMemoryCollaborationAdapter<TDocument> : CollaborationAdapter<TDocument> {
    private var connected = false
    private var latest: TDocument? = null

    override suspend fun connect() {
        connected = true
    }

    override suspend fun disconnect() {
        connected = false
    }

    override suspend fun publish(snapshot: TDocument) {
        check(connected) { "Adapter must be connected before publish." }
        latest = snapshot
    }

    fun latestSnapshot(): TDocument? = latest
}
