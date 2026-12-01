# Formats, versions and data preservation

## 1. Representations

1. **Canonical JSON**: a versioned portable snapshot.
2. **Runtime editor snapshot**: selection, revision and history state; not a storage format.
3. **Compose view state**: buffers, focus, composition and layout; not serialized.
4. **Collaboration state**: mergeable updates; not a replacement for canonical export.

The operation log and UI event stream are not document formats either.

## 2. Format adapter

```kotlin
interface DocumentFormatAdapter<Source> {
    val id: FormatId
    val capabilities: FormatCapabilities
    fun decode(source: Source, context: DecodeContext): DecodeResult
    fun encode(document: RichTextDocument, context: EncodeContext): EncodeResult<Source>
}
```

Capabilities specify import and export, source maps, unknown-data preservation, incremental updates and the demonstrated round-trip level. The existence of a method alone does not imply lossless conversion.

## 3. Conversion results

Decode and encode results contain a value, success/partial/failed status, diagnostics, losses, an optional source map and preserved raw data. Each loss has a code, severity, node or source location, reason and fallback.

The default policy for unsupported user data is error. Flatten, fallback, preserve or drop must be selected explicitly; silent dropping is forbidden.

## 4. Canonical JSON v1

The envelope contains:

- `format: "methode-compose-editor"`;
- `formatVersion`;
- `schema` and `schemaVersion`;
- `documentId`;
- canonical `root`;
- schema-defined JSON-safe metadata.

The parser checks the envelope, applies deterministic migrations and extension codecs, then validates the schema. JSON Schema and golden fixtures are published with the adapter.

For `0.1.0-preview`, the current version is `formatVersion: 1`: the encoder writes only v1 and the decoder rejects unsupported versions.

## 5. Unknown nodes

A valid namespaced node without an installed extension decodes as an opaque `UnknownNode` retaining its raw JSON. It:

- is read-only or supports limited editing;
- renders as a safe placeholder;
- can be copied through the internal clipboard and reserialized without changing the raw payload;
- is not damaged by parent operations;
- causes a loss or error when exported to a format that cannot preserve it.

A malformed core node is an invalid document, not an unknown extension.

Schema-declared `ExtensionTextNode` values use an explicit `editorRole: "text-block"` marker in canonical JSON. The envelope retains the extension type and ID, editable inline `content`, string `attributes`, and split and merge policy names. Omitted policies default to `REJECT`, matching the core model. Decoding requires the caller's compiled schema to declare the extension block and its allowed children; unknown types are not silently promoted to editable blocks.

Extension marks use their namespaced type and a nested string-valued `attributes` object. Attribute keys are emitted in sorted order for deterministic output. Plain-text projection includes an editable extension block's inline text and drops its formatting and attributes.

## 6. Migrations

A migration registry builds a continuous path to the current version. Migrations are pure, deterministic, bounded and KMP-safe, with an old-to-new fixture. A new version reads supported older versions and writes only the current version.

The public runtime does not read the prototype's legacy JSON. If production documents exist, a separate offline converter is created under the [migration plan](migration-plan.md).

## 7. Built-in adapters and planned delivery order

### v0.1

- `format-json`: canonical parsing and serialization, migrations and unknown-data preservation.
- `format-text`: plain-text import/export and atomic fallback contract.
- `format-markdown`: schema-validated CommonMark/GFM conversion with explicit loss diagnostics.
- The internal clipboard fragment uses a versioned canonical subset.

Plain-text projection is explicit: blocks are separated by one LF without a trailing newline; headings receive `#` according to level; bullet lists use `- `, ordered lists use `${start}. `; nested content is indented by two spaces; marks are not serialized. Quotes use `> ` for each block and tables use pipe-separated rows; a `|` inside cell content is escaped as `\\|`. Schema-declared editable extension blocks contribute inline text, but their attributes and custom marks are omitted.

A full Markdown parser or exporter is outside this contract. Legacy JSON quotes with a `content` field are deliberately rejected; no migration is added for them.

### v0.2

- AST-based Markdown with a documented compatible subset.
- Sanitized HTML import and export.
- Source ranges and explicit losses.

### Later stages

- Synchronized Markdown source only after bidirectional mapping fixtures.
- DOCX as a lossy adapter with granular capabilities.
- PDF as a render/import target, not an editable model.

These are target contracts and do not assert that each adapter is implemented.

## 8. Clipboard pipeline

Read in order:

1. Internal Methode JSON fragment.
2. Installed rich-format adapter.
3. Plain text.
4. Files or images through host policy.

The v0.1 write path provides an internal fragment and plain-text fallback. Every input passes size and depth limits, parsing, schema filtering, normalization and transaction insertion. Platform MIME or flavor access is implemented by the Compose platform adapter.

## 9. Source maps

A source map addresses a node or field to a format-specific range. It supports diagnostics, source highlighting and future synchronized source, but is outside the v0.1 JSON and text scope.

## 10. Native model mode

Do not disguise JSON AST, Markdown source, spreadsheet or canvas data as rich-text paragraphs. A separate model family gets its own operations, selection and view. Extract a shared workspace layer only after a second working family exists.
