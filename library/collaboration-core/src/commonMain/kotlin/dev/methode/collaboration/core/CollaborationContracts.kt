package dev.methode.collaboration.core

interface CollaborationAdapter<TDocument> {
    suspend fun connect()
    suspend fun disconnect()
    suspend fun publish(snapshot: TDocument)
}

data class PresenceSnapshot(
    val participantId: String,
    val selectionDescription: String,
)
