# ADR-002: Canonical Documents and Adapter Boundaries

## Status

Historical. Its prototype API is not retained; current canonical/adapter boundaries are restated by [ADR-004](ADR-004-compose-multiplatform-reset.md) and [formats.md](../formats.md).

## Context

The bootstrap implementation used `DocumentSnapshot` with paragraph strings. Markdown conversion was exposed as ad-hoc object functions, collaboration core depended directly on the Markdown module, and the visual sample edited a Markdown-like string.

That design could not support JSON, DTOs, databases, unknown node preservation, schema versions, or collaboration without spreading format-specific behavior into the editor.

## Decision

Use `RichTextDocument` as the canonical model in `methode-editor-core`; text input
state is exposed separately through `EditorTextController`.

- External formats implement `DocumentFormatAdapter<Source>`.
- Physical stores implement `DocumentStorageAdapter<Key, Stored>`.
- JSON-compatible custom payloads use the parser-neutral `DocumentValue`.
- Every node uses `NodeId`.
- Serialized document adapters expose `schemaId` and `schemaVersion`.
- Unknown block and inline nodes retain their raw object payload.
- Collaboration core transports canonical mutations and has no Markdown dependency.
- Raw source state is permitted only in a format-specific textual editor.

The old `DocumentSnapshot` name remains temporarily as a deprecated type alias for source compatibility.

## Consequences

- New formats can be added without changing Compose or collaboration core.
- UI command availability can be derived from schema and format capabilities.
- Unknown content has an explicit preservation path.
- Storage concurrency has a common revision contract.
- Existing consumers must migrate from string block IDs and paragraph strings to typed IDs and inline nodes.
- Concrete JSON and storage adapters, migrations, and a complete Markdown parser remain separate implementation stages.
