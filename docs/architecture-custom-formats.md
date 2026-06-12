# Custom Document Formats Architecture

## Goal

The editor owns a canonical structured document. Markdown, DTOs, JSON trees, files, databases, and collaboration transports are integration concerns outside `document-core`.

```text
UI
  -> EditorDocument / RichTextDocument
  -> DocumentFormatAdapter<Source>
  -> serialized source
  -> DocumentStorageAdapter<Key, Source>
  -> file / database / API
```

## Canonical Model

`document-core` defines:

- `EditorDocument`: document identity, `schemaId`, `schemaVersion`, fields, and metadata.
- `DocumentField`: rich text, plain text, scalar, collection, and custom fields.
- `RichTextDocument`: stable document identity and ordered block nodes.
- `BlockNode`: paragraph, heading, code, custom, and unknown blocks.
- `InlineNode`: text runs, tokens, embeds, and unknown inline nodes.
- `DocumentValue`: parser-independent JSON-compatible value tree.
- `DocumentTransaction`: canonical changes used by local editing and collaboration.

Every document, block, and inline node has a stable typed ID. Format adapters should reuse IDs from `previousDocument` when a source edit leaves a semantic node intact.

`DocumentValue` deliberately avoids a dependency on `kotlinx.serialization.json` or another parser implementation. JSON adapters may convert their native JSON tree at the module boundary.

## Format Adapters

`DocumentFormatAdapter<Source>` owns conversion between an external representation and `EditorDocument`.

Decode returns:

- a canonical document when available;
- diagnostics;
- an optional source map;
- success, partial, or invalid status.

Encode returns:

- an external source when successful;
- diagnostics;
- success, unsupported-content, or invalid-document status.

Capabilities describe raw-source availability, source maps, round-trip guarantees, incremental decode, structured editing, and supported node types. UI commands must be restricted using these capabilities together with the active schema.

`document-core` now includes an in-memory schema registry and a reusable rich-text schema implementation. Schemas own validation, normalization, allow-lists for nodes, and the editor command set. Format capabilities are applied as a second filter so unsupported commands do not surface in raw-only or lossy formats.

The current Markdown adapter is intentionally small. It supports paragraphs, ATX headings, code-block encoding, source ranges, and partial stable-ID reuse. It is not a complete CommonMark parser and does not claim byte-perfect round trips.

The JSON adapter is the primary structured interchange format. It uses explicit block and inline codec registries, stores schema and node versions in the payload, preserves unknown nodes through raw payload fallback, and keeps JSON-parser dependencies outside `document-core`.

## Storage Adapters

`DocumentStorageAdapter<Key, Stored>` loads and saves serialized values. It does not parse or render documents. Saves accept an expected `Revision` and return success, conflict, or failure.

No concrete file or SQL adapter is part of this architectural stage. Android's Storage Access Framework demo remains sample-specific and must not leak into `document-core`.

The current host-side storage adapters are:

- text file storage for UTF-8 raw source with content-hash revisions;
- SQLite JSON-blob storage with integer revision counters.

Both adapters implement optimistic save semantics through `Revision` and keep persistence details outside format adapters.

## UI Boundary

`document-compose` renders and edits canonical nodes. Unknown and custom blocks receive an explicit unsupported placeholder instead of being silently removed.

Raw source editing is allowed only for textual formats. The Markdown sample owns a raw `String`; the structured editor owns `DocumentEditorState` and `RichTextDocument`.

## Collaboration Boundary

`collaboration-core` depends only on `document-core`. Document sync envelopes carry canonical `DocumentMutation` values:

- apply a `DocumentTransaction`;
- replace a canonical `RichTextDocument`.

Markdown conversion used by legacy workspace fixtures lives in `collaboration-testkit`, not collaboration core.

## Round Trips

Two guarantees are distinct:

- semantic round trip: decode/encode preserves document meaning;
- byte-perfect round trip: source bytes, trivia, and formatting remain identical.

The current Markdown adapter targets semantic round trips after line-ending normalization. Unknown nodes are preserved by the canonical model, but Markdown encode currently rejects unsupported nodes rather than inventing a lossy representation.

## Dependency Rules

1. `document-core` does not depend on Compose, Markdown, a JSON parser, SQL, file APIs, networking, or CRDT libraries.
2. `document-compose` depends on `document-core`.
3. `document-markdown` depends on `document-core`.
4. `collaboration-core` depends on `document-core`, not format modules.
5. Storage implementations depend on core contracts and their physical backend.
6. Format and storage adapters remain separate even when one feature uses both.
