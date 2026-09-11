# Collaboration и синхронизация

## 1. Граница слоя

Collaboration подключается после стабильной локальной transaction model:

```text
EditorSession
  → local transaction
Collaboration binding
  ↔ mergeable document
Provider
  ↔ transport and durable storage
```

`methode-editor-core`, Compose и format packages не зависят от CRDT или network.

## 2. Решение по engine

CRDT implementation не выбирается в v0.1. До v0.4 выполняется convergence spike минимум для двух подходящих KMP-safe вариантов; ADR выбирает одну первую implementation по portability, transaction mapping, offline persistence, binary size и maintenance.

Generic adapters для Yjs/Automerge/Loro не создаются заранее. `collaboration-core` выделяется только вместе с выбранной binding implementation.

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

Transport methods не входят в Editor API. Один `EditorSession` имеет не более одного active binding.

## 4. Local и remote transactions

- transaction имеет stable ID и origin;
- local update не отражается обратно тому же origin;
- remote update применяется как `origin = Remote` transaction;
- remote change не попадает в local undo;
- selection/decorations map после remote changes;
- schema-invalid remote state блокирует editing и выдаёт fatal diagnostic.

## 5. Offline и reconnect

Provider хранит pending local updates до durable acknowledgement, восстанавливает outbox после restart, дедуплицирует updates и сообщает `offline/connecting/syncing/synced/error`. Нельзя сообщать `synced` до обещанного durable ACK.

Outbox/storage принадлежат provider/application layer, не editor core.

## 6. Presence и schema negotiation

Presence эфемерна, size-limited, throttled и не является permissions source. Она хранит session identity, display data, active document и mapped selection.

Handshake сообщает canonical format, schema и extension versions. Incompatible generation открывается read-only/error; schema migration не выполняется параллельно с peers старой generation.

## 7. Comments, suggestions и snapshots

Comments используют durable anchors и отображаются decorations. Suggestions моделируют proposed operations; accept/reject создают transactions. Оба workflow идут после базовой convergence.

Version snapshot содержит generation, merge state or canonical reference, schema/extensions, checksum и server metadata. Restore создаёт новую generation либо явную forward transaction.

## 8. Convergence gates

- concurrent text insert/delete;
- delete parent против edit child;
- block move против block edit;
- offline changes двух peers и reconnect;
- local undo после remote changes;
- peer без extension сохраняет unknown node;
- schema mismatch и coordinated migration;
- crash между send и ACK.

Все peers завершают scenario одинаковым canonical snapshot и сохранёнными unknown payloads.

## 9. Не входит в SDK

Auth, teams, ACL database, billing, server deployment и attachment object storage остаются ответственностью приложения. SDK предоставляет binding/provider hooks и требования server validation.
