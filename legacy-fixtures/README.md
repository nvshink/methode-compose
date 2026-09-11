# Legacy fixture corpus

This directory freezes the legacy prototype's behavioral corpus without copying
its implementation into the rewrite. At M3 cutover the fixture test sources
were moved here verbatim; the manifest below records their legacy ownership and
the SHA-256 of each source file.

The files are reference-only after `legacy-kmp-prototype-final`. New behavior
belongs in the `methode-editor-*` modules created by Phase 1. Update this corpus
only when a legacy regression is discovered and the expected behavior is
explicitly accepted.

## Semantic fixtures

- `legacy-fixtures/semantic/document-core/DocumentEditorStateTest.kt`
- `legacy-fixtures/semantic/document-core/SchemaSupportTest.kt`
- `legacy-fixtures/semantic/document-compose/UnifiedEditorBehaviorTest.kt`
- `legacy-fixtures/semantic/token-core/MarkdownLinkTokenCodecTest.kt`
- `legacy-fixtures/semantic/token-compose/InlineTokenPresentationTest.kt`

## JSON fixtures

- `legacy-fixtures/json/document-json/JsonDocumentAdapterTest.kt`

These cover canonical legacy JSON round-trip, unknown-node preservation and
invalid-document diagnostics. They are not the canonical JSON contract for the
new editor.

## Regression fixtures

- `legacy-fixtures/regression/document-markdown/MarkdownMaterializerTest.kt`
- `legacy-fixtures/regression/collaboration-core/WorkspaceSyncReducerTest.kt`
- `legacy-fixtures/regression/collaboration-testkit/WorkspaceSyncClientTest.kt`
- `legacy-fixtures/regression/document-storage-file/TextFileStorageAdapterTest.kt`
- `legacy-fixtures/regression/document-storage-sqlite/SqliteJsonStorageAdapterTest.kt`

The source hashes and the M0 test result are recorded in
`docs/legacy-baseline.md`.
