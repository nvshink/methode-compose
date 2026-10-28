# Collaboration and synchronization

This document describes a planned capability; source presence or a target version does not establish availability.

## 1. Layer boundary

Collaboration follows a stable local transaction model:

```text
EditorSession
  → local transaction
Collaboration binding
  ↔ mergeable document
Provider
  ↔ transport and durable storage
```

The core, Compose and format packages do not depend on CRDTs or networking.

## 2. Engine decision

No CRDT implementation is selected for v0.1. Before v0.4, a convergence spike evaluates at least two suitable KMP-safe candidates. An ADR selects the first implementation based on portability, transaction mapping, offline persistence, binary size and maintenance.

Generic Yjs, Automerge or Loro adapters are not created in advance. The collaboration-core module is introduced with the chosen binding implementation.

## 3. Public boundary

```kotlin
interface CollaborationBinding {
    suspend fun connect(editor: EditorSession): CollaborationResult
    suspend fun disconnect()
    val status: StateFlow<CollaborationStatus>
    val presence: StateFlow<List<Presence>>
    suspend fun updateLocalPresence(value: Presence)
}
```

Transport methods are outside the editor API. An EditorSession has at most one active binding.

## 4. Local and remote transactions

- Each transaction has a stable ID and origin.
- Local updates are not echoed back to the same origin.
- Remote updates are applied as transactions with remote origin.
- Remote changes do not enter local undo history.
- Selections and decorations are mapped after remote changes.
- A schema-invalid remote state blocks editing and produces a fatal diagnostic.

## 5. Offline and reconnect

The provider retains pending local updates until durable acknowledgement, restores the outbox after restart, deduplicates updates and reports offline, connecting, syncing, synced or error. It must not report synced before the promised durable acknowledgement.

Outbox and storage belong to the provider or application layer, not the editor core.

## 6. Presence and schema negotiation

Presence is ephemeral, size-limited and throttled; it is not a source of permissions. It carries session identity, display data, the active document and mapped selection.

The handshake identifies canonical format, schema and extension versions. An incompatible generation opens read-only or returns an error; schema migration does not run concurrently with peers on an older generation.

## 7. Comments, suggestions and snapshots

Comments use durable anchors and appear as decorations. Suggestions model proposed operations; accepting or rejecting them creates transactions. Both workflows follow basic convergence.

A version snapshot contains the generation, merge state or canonical reference, schema and extensions, checksum and server metadata. Restore creates a new generation or an explicit forward transaction.

## 8. Convergence gates

- Concurrent text insertions and deletions.
- Parent deletion against child editing.
- Block movement against block editing.
- Offline changes by two peers followed by reconnect.
- Local undo after remote changes.
- A peer without an extension preserves an unknown node.
- Schema mismatch and coordinated migration.
- A crash between sending and acknowledgement.

All peers finish each scenario with the same canonical snapshot and preserved unknown payloads.

## 9. Outside the SDK

Authentication, teams, ACL databases, billing, server deployment and attachment object storage are application responsibilities. The SDK provides binding and provider hooks and server-validation requirements.
