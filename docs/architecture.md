# Architecture

`methode-compose` split into thin layers. Goal: keep inline-token support light, keep document editor heavy parts isolated.

## Modules

- `token-core`: token model, codec, parser, text projection, edit helpers. No Compose dependency.
- `token-compose`: integration layer for state-based Compose text fields. Must extend standard fields, not replace them.
- `document-core`: canonical document model, format/storage contracts, schemas, diagnostics, transactions, selection, undo/redo.
- `document-compose`: rendered editor/viewer shell and renderer registry.
- `document-markdown`: markdown parser/serializer adapter. No UI.
- `document-json`: JSON adapter, explicit node codec registry, and unknown-node preservation.
- `document-storage-file`: host-side UTF-8 file adapter with optimistic revisions.
- `document-storage-sqlite`: host-side SQLite JSON-blob adapter with optimistic revisions.
- `collaboration-core`: transport-neutral collaboration contracts and canonical document mutations.
- `collaboration-testkit`: fake adapters and deterministic fixtures for later convergence tests.
- `samples/androidApp`: Android entry point and demo surface.

## Boundaries

- `token-core` may be used alone.
- `token-compose` depends on `token-core`.
- `document-compose` depends on `document-core`.
- `document-markdown` depends on `document-core`.
- `document-json` depends on `document-core`.
- `collaboration-core` depends on `document-core` and must not depend on format modules.
- `collaboration-testkit` depends on `collaboration-core` and `document-core`.
- Android app depends on library modules, never opposite.

## MVP Rules

- No custom replacement `TextField` for inline tokens.
- No markdown parser dependency in UI modules.
- No JSON parser, storage backend, or CRDT dependency in `document-core`.
- No networking in document model.
- No mandatory CRDT dependency.
- Shared code stays in `commonMain` where practical; Android entry point stays separate.
