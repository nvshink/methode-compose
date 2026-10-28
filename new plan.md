# Methode Compose Editor: target vision and plan

This is the original target plan. Later detailed contracts and decisions are indexed in [docs](docs/README.md); dated status and release evidence determine what has actually been verified.

Methode Compose Editor is a Kotlin Multiplatform library for building native Compose Multiplatform editors, from a simple rich-text field to a block document editor, without creating a separate engine for each profile.

The product consists of:

```text
Pure KMP editor core
+ Compose Multiplatform editing surface
+ schemas and extensions
+ format adapters
+ optional collaboration
```

The first public version targets basic rich text with consistent behavior on Android, iOS, Desktop/JVM and Web/Wasm.

## 1. Product definition

```text
Methode Compose Editor
├── plain/inline profiles
├── basic rich-text profile
├── block profile
├── document workflows
├── format adapters
└── optional collaboration
```

The product is not a ready-made Notion equivalent, a web editor in a WebView, or a set of independent TextFields. An application assembles its editor from schemas, commands, extensions, policies, formats and Compose slots.

Profiles are ready-made compositions of capabilities:

- plain: ordinary single- or multiline text.
- inline: chips, mentions and other atomic inline entities.
- rich-text: paragraphs, headings, lists, marks and cross-block selection.
- block: slash commands, block selection, drag and drop and custom blocks.
- document: comments, suggestions, sections, history and collaboration.

Profiles share one core and do not form five incompatible APIs.

## 2. Model and state separation

The following four kinds of state must remain separate:

```text
Document model       persistent, portable, versioned
Editor snapshot      selection, active marks, revision, history cursor
Compose view state   focus, IME composition, viewport, menus, drag state
Collaboration state  peers, pending updates, connection status
```

The document is an immutable logical tree without MutableState, TextFieldState, focus, toolbar state, other users' cursors or CRDT metadata. The pure Kotlin core creates editor snapshots after accepted transactions. The Compose module owns view state; collaboration is a separate layer.

## 3. KMP and Compose architecture

```text
Compose intent / text input
        ↓
MethodeEditorState (@Stable Compose adapter)
        ↓
Command → policy → transaction
        ↓
Pure KMP EditorSession
        ↓
schema validation + deterministic normalization
        ↓
EditorChange(snapshot, changedNodeIds)
        ↓
granular Compose invalidation
```

Core commonMain contains model, schema, commands, transactions, selection, history, validation, normalization and format contracts without depending on Compose.

The Compose module's commonMain contains shared rendering, state adapter, semantics and editing behavior. androidMain, iosMain, jvmMain and wasmJsMain add only capabilities absent from the common Compose API: clipboard MIME, platform shortcuts, IME workarounds, drag and drop, and accessibility bridges.

Use common Compose APIs first. Introduce expect/actual only for a demonstrated platform gap.

## 4. Canonical document model

The first model family is rich text:

```kotlin
data class RichTextDocument(
    val id: DocumentId,
    val schema: SchemaRef,
    val blocks: List<BlockNode>,
)

sealed interface BlockNode { val id: NodeId }
sealed interface InlineNode
sealed interface TextMark
```

Basic node classes are editable text nodes with marks; structural document, paragraph, heading, list and list-item nodes; and atomic chip, mention, image, file and embed nodes.

Stable IDs are mandatory for blocks and atomic nodes. Text leaves have no public IDs; a text position uses a stable parent and offset. Public collections are immutable. Internal structural sharing is allowed without exposing a specific persistent collection library in the API.

## 5. Schema, constraints and policies

The schema defines node/mark types, attributes and permitted nesting. Type IDs are namespaced, for example `core:paragraph` and `acme:approval`.

```kotlin
val schema = richTextSchema {
    nodes(document, paragraph, heading, bulletList, orderedList, listItem, text)
    marks(bold, italic, inlineCode, link)
}
```

Schema checks structure; constraints set static limits; policy authorizes actions in context; validation returns diagnostics; sanitization handles untrusted external input; and the server rechecks permissions. The schema is compiled once when the session is created. Unknown references, duplicate type IDs and ambiguous ownership are configuration errors.

## 6. Commands and transactions

UI never mutates the document tree directly.

```kotlin
val result = editor.dispatch(
    EditorCommand.InsertText("Hello")
)
```

A command describes intent. A transaction contains an atomic set of operations and selection mapping; an event reports acceptance or rejection.

Pipeline:

1. Resolve the command.
2. Check capabilities, constraints and policy.
3. Build the transaction and apply operations.
4. Normalize and validate the schema.
5. Commit the snapshot.
6. Run history/collaboration hooks and publish EditorChange.

Rejected transactions do not change document, selection, revision or history. Transaction-based undo/redo restores selection; remote transactions do not enter local undo.

## 7. Selection and positions

The public selection model supports:

```kotlin
sealed interface EditorSelection {
    data class Text(val anchor: TextPosition, val head: TextPosition) : EditorSelection
    data class Node(val nodeId: NodeId) : EditorSelection
    data class Blocks(val blockIds: List<NodeId>) : EditorSelection
    data object All : EditorSelection
}
```

TextPosition uses a block/parent ID and offset instead of a fragile single offset for the entire document. Every operation maps selection or returns a typed fallback diagnostic. Cross-block selection is part of v0.1 basic rich text and is tested separately on every platform.

## 8. Compose editing surface

### v0.2: two public fields over one core

MethodeBasicTextField is one logical editing surface for short rich-text scenarios. It supports marks, links, chips, bullet/ordered lists, undo/redo, clipboard and IME, while prohibiting code blocks, independent neighboring blocks, block selection and cross-block navigation.

MethodeTextField is a full document surface for paragraphs, headings, code blocks, lists and a custom renderer registry. Text hosts share document-order selection: Enter creates the next block, Backspace/Delete merge compatible neighboring hosts, and arrows/selection transfer focus without losing the caret.

Both APIs use one EditorSession and the pipeline input → input rules → command → transaction → normalization → selection mapping. The basic surface applies BasicSurfacePolicy; the full surface uses MethodeEditorExtensionSet and a fallback renderer. Markdown-like markers format in real time only after a committed edit and are combined with it in one undo group.

The original target used a block-based hybrid approach:

```text
Lazy document viewport
├── editable text block → TextFieldState
├── editable text block → TextFieldState
├── atomic block        → composable slot
└── custom block        → extension renderer
```

Do not model the entire document as one giant BasicTextField. Individual text blocks use state-based Compose input; atomic and custom nodes remain separate composables, connected by document-level selection. TextFieldState is a transient editing buffer, not a second persistent document. During IME composition, the adapter must not reproject the field from the snapshot and destroy composition. A committed edit creates a minimal transaction and synchronizes only the affected block.

Public Compose example:

```kotlin
val editorState = rememberMethodeEditorState(
    initialDocument = document,
    preset = RichTextPreset,
    extensions = extensions,
)

MethodeEditor(
    state = editorState,
    modifier = Modifier.fillMaxSize(),
)
```

Headless example:

```kotlin
val editor = EditorSession.create(
    document = document,
    schema = RichTextPreset.schema,
)

editor.dispatch(EditorCommand.ToggleMark(CoreMarks.Bold))
```

The base Compose module depends on Foundation, Runtime and UI, not Material 3. The application owns toolbars, dialogs and visual design; a Material example lives in the sample, and a separate Material module requires real reusable behavior. These examples are historical design sketches; current APIs are documented in KDoc.

## 9. Compose-first performance contract

Performance is built into the first vertical slice:

- Stable NodeId as lazy item key, and contentType by block renderer type.
- Each edit publishes IDs of actually changed nodes; unchanged visible blocks retain their state holders.
- Do not turn the entire document into AnnotatedString, JSON or plain text on every keystroke.
- Run serialization and search projection explicitly or incrementally.
- Group input transactions for history without delaying visible input.
- Keep decorations separate and invalidate only affected ranges.
- Add virtualization over the block model without changing public document schema.

MethodeEditorState has stable identity and granular observable state without introducing Compose snapshot types into the core API.

Initial v0.1 budgets on recorded reference devices:

- Input to visible result p95 within one 60 Hz frame for up to 1,000 simple blocks.
- Active text-block core transaction p95 ≤ 5 ms.
- One-block editing does not recompose unchanged visible blocks.
- Opening the first viewport of 10,000 simple blocks does not compose or lay out every block.
- Repeated mount/unmount does not cause linearly growing retained subscriptions or text buffers.

## 10. Extensions

An extension may add implemented schema contributions, commands/input rules, validation/normalization, format codecs, plain-text projection, Compose block/inline renderers, clipboard codecs, decorations and lifecycle hooks.

A model extension contains no @Composable. Compose renderers are registered by stable extension/type ID in the Compose module, preserving headless core and server-side reading without UI dependencies. Conflicting IDs fail initialization; hook order is deterministic. Do not introduce an engine abstraction with only one implementation.

## 11. Formats

Canonical JSON is a stable portable snapshot. Runtime editor snapshots, Compose view state and collaboration updates are not document formats. Each adapter declares verified capabilities and returns diagnostics and losses:

```kotlin
interface DocumentFormatAdapter<Source> {
    val id: FormatId
    val capabilities: FormatCapabilities
    fun decode(source: Source, context: DecodeContext): DecodeResult
    fun encode(document: RichTextDocument, context: EncodeContext): EncodeResult<Source>
}
```

v0.1 includes canonical JSON and plain text. Markdown and sanitized HTML follow a stable editing pipeline; DOCX is a later lossy adapter. Unknown extension nodes retain raw JSON and render as safe placeholders. A malformed core node is not disguised as unknown.

## 12. Clipboard and platform services

Clipboard uses the same format pipeline. Read priority:

1. Internal Methode fragment.
2. Safe supported rich format.
3. Plain text.
4. Files/images through host policy.

Internal JSON and plain-text fallback are required for v0.1. Markdown/HTML MIME support arrives with corresponding adapters. Do not create a universal platform-services module in advance. Contracts live near the Compose consumer; actual implementations are added only for real Android/iOS/Desktop/Web differences.

## 13. Collaboration

Collaboration is an optional layer after a stable local transaction model:

```text
EditorSession
  → local transaction
Collaboration binding
  ↔ CRDT document
Provider
  ↔ transport/persistence
```

Core and Compose do not depend on CRDTs. Select the first CRDT technology in a separate ADR after a convergence spike; do not create speculative Yjs/Automerge/Loro abstractions. Stable IDs, transaction origins, deterministic normalization and schema negotiation are established in core before collaboration.

## 14. Modules

The target structure grows with behavior:

```text
library/
├── methode-editor-core
├── methode-editor-compose
├── methode-editor-format-json
├── methode-editor-format-text
├── methode-editor-format-markdown      # after v0.1
├── methode-editor-format-html          # after v0.1
├── methode-editor-collaboration-core   # after local pipeline
└── methode-editor-testing

samples/
└── composeApp                          # Android/iOS/Desktop/Web
```

Do not create empty modules, compatibility facades or separate packages for every small node type. Extract a feature module only when it reduces the dependency graph or has an independent lifecycle.

## 15. First release: basic rich text v0.1

The target includes document, paragraph, heading, bullet/ordered list, list item and text nodes; bold, italic, inline code and link marks; stable block IDs; text and cross-block selection; insert/delete/split/merge/wrap/lift commands; transaction pipeline, validation, normalization and history; canonical JSON and plain-text projection; block-based Compose editing and read-only rendering; keyboard, focus, clipboard fallback and IME behavior; Android, iOS, Desktop/JVM and Web/Wasm samples/tests; and Foundation-only theming and renderer slots.

Chips and code blocks are planned for v0.2. Mentions/autocomplete, tables, images/files, drag and drop, slash menus, comments, suggestions, Markdown/HTML adapters, collaboration and a Material UI kit are outside the original v0.1 scope.

## 16. Later release train

```text
Foundation
  → v0.1 basic rich text
  → v0.2 two editing surfaces, chips, code block and realtime formatting
  → v0.3 advanced entities, Markdown/HTML and custom blocks
  → v0.4 collaboration
  → v0.5 document workflows + format platform
  → 1.0 stabilization
```

Every package appears with behavior, a test and a public entry point. A phase does not start while the preceding exit gate is red.

## 17. Main risks

- IME/composition on Gboard, Samsung Keyboard, iOS keyboards, CJK, Web/Wasm and Desktop.
- Cross-block selection across multiple text surfaces.
- Focus handoff during Enter/Backspace and lazy item disposal.
- Platform clipboard differences.
- Recomposition storms and full copying of large documents.
- Schema mismatch and unknown nodes.
- History grouping and remote origins.
- Accessibility of custom/atomic nodes.
- Lossy format conversion.

Data corruption, lost input/selection, schema-invalid transactions and an inaccessible primary keyboard/screen-reader workflow block release.

## 18. Main recommendation

Build Methode Compose Editor as a pure Kotlin transaction engine and one shared Compose Multiplatform adapter with narrow platform actuals. Start with a complete but limited basic-rich-text vertical slice across four target families. Verify Compose optimization through granular recomposition and input benchmarks from the first version; add extensions, formats and collaboration only after the local editing pipeline is stable.
