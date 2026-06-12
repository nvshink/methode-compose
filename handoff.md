# Handoff

## Goal

Continue the Kotlin Multiplatform library buildout for the inline-token and document editor plan, starting from the now-completed token/document foundation instead of the old bootstrap skeleton.

## Current State

Project is a root multi-module Gradle build with:

- `library/token-core`
- `library/token-compose`
- `library/document-core`
- `library/document-compose`
- `library/document-markdown`
- `library/collaboration-core`
- `library/collaboration-testkit`
- `samples/androidApp`

Root files:

- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle/libs.versions.toml`
- `gradle/wrapper/gradle-wrapper.properties`
- `gradle.properties`
- `local.properties`

## What Is Done

### Tooling

- Android CLI was installed earlier and used to scaffold the sample app.
- Root Gradle wrapper/catalog were promoted to repo root.
- Gradle wrapper is `9.3.1`.

### Docs

Existing docs:

- `docs/implementation-status.md`
- `docs/architecture.md`
- `docs/adr/ADR-001-module-boundaries.md`

These still describe the overall module split correctly, but `handoff.md` is now the more accurate status document for the implemented phases.

### Token Core

File:

- `library/token-core/src/commonMain/kotlin/dev/methode/token/core/InlineToken.kt`

Implemented:

- `InlineToken`
- `TokenRange`
- `InlineTokenCodec`
- `MarkdownLinkTokenCodec`
- `TokenParser`
- `TokenProjector`
- `TokenNormalizer`
- `TokenEdits`

Current behavior:

- stricter markdown-link token decoding for supported schemes
- token parsing without the original overly loose regex-only approach
- plain-text projection from token source to visible labels
- normalization helpers
- replace/insert/edit helpers for token text

Tests:

- `library/token-core/src/commonTest/kotlin/dev/methode/token/core/MarkdownLinkTokenCodecTest.kt`

Coverage includes:

- valid token parsing
- multiple tokens
- malformed input rejection
- unsupported scheme rejection
- range boundaries
- replacement/insertion helpers

### Token Compose

File:

- `library/token-compose/src/commonMain/kotlin/dev/methode/token/compose/InlineTokenSupport.kt`

Implemented:

- `InlineTokenSupport`
- `rememberInlineTokenSupport`
- `Modifier.inlineTokens`

Current behavior:

- real `InputTransformation`
- real `OutputTransformation`
- source normalization delegated to `token-core`
- projected label display delegated to `token-core`
- atomic delete behavior for partial deletion inside a token
- projected-index/token hit-testing
- pointer tap handling in `Modifier.inlineTokens(...)`
- token click callback support

Tests:

- `library/token-compose/src/commonTest/kotlin/dev/methode/token/compose/InlineTokenPresentationTest.kt`

Coverage includes:

- projected text generation
- normalization pass-through
- projected hit-testing
- atomic delete correction

### Document Core

File:

- `library/document-core/src/commonMain/kotlin/dev/methode/document/core/DocumentModel.kt`

Implemented:

- `DocumentSnapshot`
- `DocumentBlock`
- `ParagraphBlock`
- `DocumentSelection`
- `DocumentChange`
- `DocumentTransaction`
- `DocumentHistory`
- `DocumentEditorState`
- `DocumentReducer`

Current behavior:

- transaction application
- block-level paragraph replace/insert/remove
- explicit editor commands:
  - `select`
  - `updateParagraph`
  - `insertParagraph`
  - `appendParagraph`
  - `removeBlock`
  - `undo`
  - `redo`
- history stacks for undo/redo

Tests:

- `library/document-core/src/commonTest/kotlin/dev/methode/document/core/DocumentEditorStateTest.kt`

Coverage includes:

- direct transaction application
- command methods
- selection updates
- ordering after insert
- undo/redo

### Document Compose

File:

- `library/document-compose/src/commonMain/kotlin/dev/methode/document/compose/DocumentTextField.kt`

Current behavior:

- renders current block count and selection
- renders paragraph blocks
- supports `Raw` editing via `OutlinedTextField`
- supports `Rendered` display mode
- exposes `onStateChange`
- supports `Undo`, `Redo`, `Insert after`, `Remove`
- can create a first paragraph when the document is empty

This is still a lightweight shell, but it now actually works on top of `DocumentEditorState` instead of only showing a snapshot summary.

### Markdown Adapter

File:

- `library/document-markdown/src/commonMain/kotlin/dev/methode/document/markdown/MarkdownDocumentAdapter.kt`

Current behavior:

- line-based markdown import
- paragraph-only markdown export

Still bootstrap-level:

- no source maps
- no richer markdown structure
- no round-trip guarantees beyond simple paragraphs

### Collaboration

Files:

- `library/collaboration-core/src/commonMain/kotlin/dev/methode/collaboration/core/CollaborationContracts.kt`
- `library/collaboration-testkit/src/commonMain/kotlin/dev/methode/collaboration/testkit/InMemoryCollaborationAdapter.kt`

Current status:

- still transport-neutral contract only
- simple in-memory fake remains in place
- no networking
- no CRDT

### Android Demo

Main file:

- `samples/androidApp/app/src/main/java/dev/methode/sample/android/MainActivity.kt`

Current demo behavior:

- editable inline-token source field
- token projection button
- normalized source display
- detected token count
- token tap callback demo via `Last clicked token`
- live `DocumentEditorState` stored in Compose state
- `DocumentTextField` wired in `Raw` mode
- fake collaboration adapter still wired

APK path:

- `samples/androidApp/app/build/outputs/apk/debug/androidApp-debug.apk`

## Verification Done

Successful commands across recent work:

- `.\gradlew.bat :library:token-core:jvmTest --no-daemon --console=plain`
- `.\gradlew.bat :library:token-compose:jvmTest --no-daemon --console=plain`
- `.\gradlew.bat :library:document-core:jvmTest --no-daemon --console=plain`
- `.\gradlew.bat :library:document-compose:compileKotlinJvm --no-daemon --console=plain`
- `.\gradlew.bat :samples:androidApp:assembleDebug --no-daemon --console=plain`

Result:

- tests passed
- sample app assembles

## Known Warnings

### SDK XML warning

Build still prints:

`This version only understands SDK XML versions up to 3 but an SDK XML file of version 4 was encountered.`

Current effect:

- warning only
- build still succeeds

### Deprecated KMP Android DSL

Build still prints deprecation warnings for `androidLibrary` blocks in KMP modules.

Current effect:

- warning only
- build still succeeds

Future cleanup:

- migrate KMP modules from deprecated `androidLibrary {}` to newer `android {}` DSL after behavior stabilizes

## Important Constraints Still Respected

- no CRDT dependency
- no networking
- no custom replacement `TextField` for inline tokens
- markdown parsing not mixed into UI modules
- collaboration kept transport-neutral

## What Is Not Done Yet

Main remaining gaps:

- richer markdown parser integration
- source maps between markdown and document model
- round-trip markdown fidelity
- renderer registry in `document-compose`
- richer block types beyond paragraphs
- better stable block id strategy than simple demo ids
- collaboration session logic
- desktop/wasm samples
- benchmarks
- deeper token overlay rendering beyond tap handling

## Recommended Next Step

Next phase should move into `document-markdown` and the richer editor path, not back into token bootstrap.

Read first:

- `library/document-core/src/commonMain/kotlin/dev/methode/document/core/DocumentModel.kt`
- `library/document-compose/src/commonMain/kotlin/dev/methode/document/compose/DocumentTextField.kt`
- `library/document-markdown/src/commonMain/kotlin/dev/methode/document/markdown/MarkdownDocumentAdapter.kt`

Then implement:

- better markdown import/export behavior
- source-map aware adapter contracts if needed
- document/editor behavior that depends on stable markdown round-tripping

Do not jump into collaboration/networking before the local document and markdown flow is stronger.

## Important Build Notes

- Repo is still not a git repository. `git status` fails.
- Root wrapper is authoritative.
- Android sample app depends on all current modules, including `collaboration-testkit`.

## Fast File Map

- root config: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`
- docs: `docs/implementation-status.md`, `docs/architecture.md`, `docs/adr/ADR-001-module-boundaries.md`
- token core: `library/token-core/src/commonMain/kotlin/dev/methode/token/core/InlineToken.kt`
- token compose: `library/token-compose/src/commonMain/kotlin/dev/methode/token/compose/InlineTokenSupport.kt`
- document core: `library/document-core/src/commonMain/kotlin/dev/methode/document/core/DocumentModel.kt`
- document compose: `library/document-compose/src/commonMain/kotlin/dev/methode/document/compose/DocumentTextField.kt`
- markdown adapter: `library/document-markdown/src/commonMain/kotlin/dev/methode/document/markdown/MarkdownDocumentAdapter.kt`
- collaboration contracts: `library/collaboration-core/src/commonMain/kotlin/dev/methode/collaboration/core/CollaborationContracts.kt`
- collaboration fake: `library/collaboration-testkit/src/commonMain/kotlin/dev/methode/collaboration/testkit/InMemoryCollaborationAdapter.kt`
- Android demo: `samples/androidApp/app/src/main/java/dev/methode/sample/android/MainActivity.kt`
