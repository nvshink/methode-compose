# Target architecture

## 1. Architectural position

Methode Compose Editor consists of a pure Kotlin rich-text engine and two Compose Multiplatform editing surfaces over one adapter/core pipeline. Generality lives in schemas, commands, transactions, extensions, formats and platform service contracts; there is no separate engine abstraction.

## 2. State boundaries

```text
Canonical document  immutable, portable, versioned
Editor snapshot     selection, active marks, revision
Document address    block IDs, UTF-16 offsets, atomic node edges
Document input      one active IME context and transient composition
Compose view state  layout registry, viewport, menus, selection geometry
Collaboration       presence, pending updates, sync status
```

Compose types do not enter `methode-editor-core`. View state, runtime text buffers and decorations are not serialized to canonical JSON.

## 3. Change flow

```text
UI input/intent
  → DocumentInputController / EditorTextController
  → command
  → capability/constraint/policy check
  → transaction
  → pure reducer
  → deterministic normalization + schema validation
  → EditorChange(snapshot, changedNodeIds)
  → history/collaboration observers
  → granular Compose update
```

`EditorChange` reports the minimum data needed to update the view. UI does not mutate nodes, and format adapters do not produce user-visible side effects.

## 4. Target modules

```text
library/
├── methode-editor-core
├── methode-editor-compose
├── methode-editor-format-json
├── methode-editor-format-text
├── methode-editor-format-markdown      # CommonMark and GFM adapter
├── methode-editor-format-html          # planned v0.2
├── methode-editor-collaboration-core   # planned v0.4
└── methode-editor-testing

samples/
└── composeApp
```

Create a module together with its behavior, test suite and public entry point. Small built-in nodes and marks stay in core until a separate dependency boundary provides measurable benefit.

## 5. Dependency rules

- Core depends only on KMP-safe libraries and does not import Compose, platform UI, formats or CRDT.
- Compose depends on core, Compose Foundation/UI/Runtime and format-json for the versioned internal clipboard payload; Material 3 is excluded from the base graph.
- Format modules depend on core model and codec contracts, not Compose.
- Collaboration core depends on transaction contracts; core does not depend on it.
- Testing provides reusable contract suites without adding a runtime dependency to production artifacts.
- The sample may depend on Material 3 and every demonstrated adapter.
- Deep imports, cycles and optional UI feature dependencies are forbidden in methode-editor-compose. Format-json remains a required implementation dependency only for the internal clipboard MIME.

## 6. Source-set layout

Keep as much implementation as possible in commonMain. The first-version targets are Android through the KMP Android library target, iOS device and simulator, Desktop through JVM, and Web through Wasm browser.

Platform source sets contain only clipboard MIME, shortcuts, IME workarounds, drag and drop, pointer and context menu, and accessibility glue unavailable in common Compose APIs. Do not use expect/actual for classes without differing behavior.

## 7. Public and internal API

The target public API includes:

- Canonical model and schema definitions.
- EditorSession, immutable EditorSnapshot, commands, transactions and typed results.
- Selections and positions, including EditorChange.changedNodeIds.
- Extension, format and collaboration contracts.
- DocumentPoint, DocumentTextIndex and DocumentInputController.
- EditorTextController, EditorTextRange and EditorTextHostState for a single-host surface.
- MethodeEditorState, rememberMethodeEditorState and MethodeEditor.
- MethodeBasicTextField and its state for one logical surface.
- MethodeTextField and its state for heterogeneous documents.
- Renderer and decorator slots and platform capabilities.

Internal details include persistent storage and layout collections, Compose buffer reconciliation, focus and geometry bookkeeping, platform IME workarounds, renderer caches, lazy viewport bookkeeping and future CRDT layout.

## 8. Compose optimization contract

- EditorTextController and DocumentInputController each have one subscription to their EditorSession; each surface subscribes only to its controller.
- MethodeEditorState has stable identity and adapts the controller to Compose.
- MethodeTextField has one input backend per document; block renderers do not own focus, IME or selection.
- Block state holders are keyed by NodeId; unchanged holders retain identity.
- Lazy items use stable keys and content types.
- Composition belongs to one active text node and is not reset by a new snapshot during active IME composition.
- Transaction results list changed node IDs; invalidation does not compare or serialize the entire document.
- Full JSON or plain-text projection is not performed on the input path.
- Decorations and UI state update independently of the canonical model.
- Core may use structural sharing, but its collection implementation is not public API.

## 9. Extensions

Model extensions and Compose renderers are separate. A pure extension declares schema contributions, commands, normalization, validation and codecs. The Compose registry maps a namespaced type ID to renderer and input behavior.

MethodeEditorExtensionSet registers a renderer by TypeId; a missing renderer does not break core and produces an atomic fallback block. Editable renderers must supply text geometry and hit testing. Opaque extension nodes remain atomic. A document has exactly one platform input backend, which survives changes of the active block.

Duplicate IDs or ambiguous ownership fail initialization. Hooks run in deterministic order. Toolbar and visual design are outside behavioral extensions.

## 10. Storage, network and security

The SDK does not mandate a storage backend. The application stores canonical snapshots or collaboration state. Client policy improves UX, but the server rechecks permissions.

Canonical JSON, clipboard content and remote updates are untrusted: apply size and depth limits, schema validation, URL and file host policies, and safe fallback rendering.

## 11. Deferred decisions

- Select a CRDT engine after a separate convergence spike.
- Extract Material components only after reusable product behavior exists.
- Introduce generic workspace or engine abstractions after a second specialized engine.
- Do not design synchronized Markdown source or DOCX before stable import/export adapters.
- Introduce complex virtualization after benchmarking; block keys and incremental change contracts exist from v0.1.

The current decision is [ADR-004](adr/ADR-004-compose-multiplatform-reset.md).
