# Implementation Status

## Custom Formats Architectural Stage

Completed:

- canonical `EditorDocument`, `DocumentField`, and `RichTextDocument`;
- paragraph, heading, code, custom, and unknown block nodes;
- text, token, embed, and unknown inline nodes;
- typed stable `DocumentId`, `NodeId`, and `FieldKey`;
- parser-neutral `DocumentValue` payloads and metadata;
- schema, diagnostics, source-map, encode/decode result contracts;
- in-memory schema registry and reusable rich-text schema implementation;
- capability-aware editor command filtering through schema + format capabilities;
- `DocumentFormatAdapter<Source>` and capability declaration;
- `DocumentStorageAdapter<Key, Stored>` with optimistic revision results;
- host-side UTF-8 file storage adapter with conflict detection;
- host-side SQLite JSON-blob storage adapter with conflict detection;
- canonical transactions, selection, undo, and redo;
- Markdown adapter implemented through `DocumentFormatAdapter<String>`;
- JSON adapter implemented through `DocumentFormatAdapter<JsonElement>`;
- explicit JSON block/inline codec registry with unknown-node fallback;
- semantic JSON round-trip tests and unknown-payload preservation tests;
- source ranges and limited stable-ID reuse during Markdown decode;
- collaboration core detached from Markdown and switched to canonical mutations;
- structured Android editor sample switched from a Markdown-like string to `DocumentEditorState`;
- unknown/custom block placeholder in Compose;
- architecture guide and ADR-002.

Verified:

- `document-core`, `document-markdown`, `collaboration-core`, and `collaboration-testkit` JVM tests;
- `document-compose` JVM compilation;
- Android sample `assembleDebug`.

## Current Limitations

- Markdown parsing is intentionally minimal: paragraphs and ATX headings are decoded; it is not CommonMark-complete.
- Markdown encode rejects unsupported custom/unknown blocks. A future extension syntax is required for lossless format-specific preservation.
- Stable-ID reuse currently matches blocks by position and semantic text. A source-range and neighbor-aware matcher is still needed.
- No production node migrations exist yet beyond codec hooks.
- No PostgreSQL or REST storage adapters exist yet.
- Undo/redo snapshots are in-memory and unbounded.
- Collection fields do not yet carry item identity independently of nested field keys.
- Compose editing currently flattens supported block inline content to plain text when edited.
- Collaboration replacement mutations are coarse-grained; convergence and remote transaction rebasing are not implemented.

## Next Stages

1. Expand transaction operations for inline edits, split/merge, tokens, marks, and attributes.
2. Replace the Markdown characterization parser with a complete parser and controlled raw/rendered mode switching.
3. Add migration packs and compatibility fixtures for versioned JSON documents.
4. Add richer schema packs for concrete DTO/document families and field-level normalization rules.
5. Add PostgreSQL and REST storage adapters.
