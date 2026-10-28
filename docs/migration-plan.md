# Full KMP/Compose rewrite plan

## 1. Goal

Replace the prototype with a new Kotlin implementation of the Methode Compose Editor architecture: a pure KMP core, a Compose Multiplatform editor and first-class Android, iOS, Desktop and Web targets.

Runtime and API compatibility with old modules, types and serialized JSON is not retained.

## 2. Fixed rules

1. Preserve legacy code in Git history and tags and use it only as a source of semantic fixtures.
2. Do not copy package names for compatibility.
3. Do not automatically recognize old JSON in the public runtime.
4. Do not create deprecated facades, dual writes or adapters between the two runtime APIs.
5. Cut over only after the functional v0.1 replacement.
6. All target families pass the same core contracts before publication.
7. Convert production documents, if any exist, with a separate offline tool.

## 3. Knowledge to carry forward

- Model, editor, view and collaboration separation.
- Stable IDs and transaction-only changes.
- Schema versions, diagnostics and unknown-data preservation.
- Format capability and loss contracts.
- Existing editor and format tests as behavioral fixtures.
- Identified IME, selection and Compose recomposition failure cases.

Existing classes and implementations are not the foundation of the new version.

## 4. Legacy modules

| Legacy module | Decision | New boundary |
|---|---|---|
| `token-core`, `token-compose` | Remove after v0.1 replacement | Atomic inline feature in v0.2 |
| `document-core` | Fixtures only | `methode-editor-core` |
| `document-compose` | Do not refactor | `methode-editor-compose` |
| `document-json` | Semantic fixtures | `methode-editor-format-json` |
| `document-markdown` | Parser corpus only | New adapter in v0.2 |
| File/SQLite storage | Remove from editor SDK | Host application responsibility |
| Collaboration modules | Convergence ideas only | New selected implementation in v0.4 |
| Android sample | Remove at cutover | Multiplatform `samples/composeApp` |

## 5. Data migration

Determine whether production legacy documents exist before implementation. If none exist, do not create a converter.

If they do exist:

1. Collect a corpus, checksums and backups.
2. Describe the mapping from the legacy model to canonical v1.
3. Build a separate CLI/offline converter.
4. Produce a per-document converted/rejected/loss report.
5. Perform a dry run and verify the output.
6. Keep the converter outside runtime artifacts.

## 6. Rewrite phases

### M0. Freeze and baseline

Accept ADR-004 and the documentation, obtain a green legacy report, preserve fixtures and the data decision, and create the `legacy-kmp-prototype-final` tag.

### M1. Parallel clean modules

Create only the Phase 1 modules in the new implementation plan. Legacy modules remain a read-only reference; new modules do not depend on them.

### M2. Functional replacement

Complete phases 1–4: pure core, JSON/text, Compose rendering and editing, and all-target v0.1 gates.

### M3. Cutover — recorded as complete

Legacy modules and the old Android sample were removed from the working tree and root graph. `settings.gradle.kts` includes only the new KMP modules and multiplatform sample; the legacy implementation remains in Git history and tags. Migration, semantic and regression fixtures were transferred verbatim to `legacy-fixtures/`.

### M4. Cleanup — recorded as complete

The fixture corpus was retained, canonical JSON v1 was fixed by golden contract tests, and release gates and performance baselines were added to the root build. Credentialed remote publication and manual/device evidence remain where required by the release host.

## 7. Rollback

Before M3, rollback means returning to `legacy-kmp-prototype-final`. After M3, use a separate revert or cut release. A compatibility layer is not a rollback mechanism.

## 8. Definition of rewritten

- The active source graph contains no legacy modules or packages.
- Core does not depend on Compose.
- v0.1 basic rich text is published for Android, iOS, Desktop and Web.
- Canonical JSON v1 and fixtures are fixed.
- Compose performance and input gates pass.
- Active documentation does not prescribe TypeScript, React, ProseMirror or WebView.
- The production-data decision is complete.

Recorded completion of M3 or M4 alone does not establish all of these conditions; consult the dated [status](implementation-status.md) and release evidence.
