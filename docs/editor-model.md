# Document and editing model

This document describes target contracts; consult the [implementation status](implementation-status.md) for dated evidence.

## 1. Canonical document

The first model family is rich text. A document is an immutable logical tree without selection, history, Compose state or collaboration metadata.

```json
{
  "format": "methode-compose-editor",
  "formatVersion": 1,
  "schema": "methode:rich-text",
  "schemaVersion": 2,
  "documentId": "doc-1",
  "root": {
    "type": "core:doc",
    "content": [
      {
        "type": "core:paragraph",
        "id": "block-1",
        "content": [
          { "type": "core:text", "text": "Hello" }
        ]
      }
    ]
  }
}
```

Document IDs, blocks and atomic nodes have stable IDs. Text leaves have no public IDs. IDs are unique within the document and do not change on move. The environment supplies the ID generator; reducers and normalizers do not use randomness, clocks or platform APIs.

## 2. Nodes and marks

| Class | Built-in types | Behavior |
|---|---|---|
| Root | `core:doc` | Contains blocks |
| Text block | paragraph, heading, code block, todo, toggle, list item | Editable inline content; code block is mark-free |
| Wrappers | quote, table | Quote contains `children`; table contains `rows[].cells[].blocks`; wrappers cannot be nested or empty |
| Divider | divider | Non-text horizontal separator |
| Structural | bullet list, ordered list | Defines nesting |
| Text | `core:text` | Text and marks |
| Atomic inline | `core:chip` | One logical caret position, payload and plain-text fallback |
| Marks | bold, italic, inline code, link | Range formatting/semantics |

Chips and wrappers are planned for v0.2. Images, files and complex custom blocks come later through the same schema and transaction contracts.

## 3. Schema

```kotlin
val schema = richTextSchema(
    id = SchemaId("methode:rich-text"),
    version = 2,
) {
    nodes(document, paragraph, heading, bulletList, orderedList, listItem, quote, table, tableRow, tableCell, text)
    marks(bold, italic, inlineCode, link)
}
```

The schema defines nodes, marks, attributes and grammar. It is compiled once when an EditorSession is created. Unknown references, duplicate type IDs, a missing root or ambiguous extension ownership produce typed configuration errors.

## 4. Constraints, policies and validation

Schema always checks structural validity; constraints check static limits before commit; policy authorizes commands in the current editor/user mode; validation returns document diagnostics; and the server application rechecks permissions.

```kotlin
val session = EditorSession.create(
    document = document,
    schema = schema,
    constraints = EditorConstraints(maxCharacters = 50_000, maxDepth = 8),
    policy = documentPolicy,
)
```

Untrusted imports follow decode/sanitize → schema filter → normalize → validate. The default response to lost user data is rejection, not silent dropping.

## 5. Editor session and snapshot

```kotlin
data class EditorSnapshot(
    val document: RichTextDocument,
    val selection: EditorSelection,
    val activeMarks: Set<MarkType>,
    val revision: Long,
)

class EditorSession {
    val snapshot: EditorSnapshot
    fun dispatch(command: EditorCommand): DispatchResult
    fun subscribe(listener: (EditorChange) -> Unit): Subscription
    fun close()
}
```

EditorSession is pure Kotlin and contains no MutableState, TextFieldState, focus or layout. Snapshots are immutable and close is idempotent.

## 6. Selection

```kotlin
sealed interface EditorSelection {
    data class Range(val anchor: DocumentPoint, val head: DocumentPoint) : EditorSelection
    data class Node(val nodeId: NodeId) : EditorSelection
    data class Blocks(val blockIds: List<NodeId>) : EditorSelection
    data object All : EditorSelection
}

sealed interface DocumentPoint {
    data class Text(val blockId: NodeId, val offset: Int) : DocumentPoint
    data class NodeBoundary(val nodeId: NodeId, val edge: Edge) : DocumentPoint
}
```

Stable node IDs anchor positions; text offsets are measured in UTF-16. DocumentTextIndex orders points and virtual separators without a shared string. Selection supports forward and backward ranges across blocks; a transaction maps it or returns a diagnostic with a safe fallback position. Single-host integrations retain the local TextPosition.

## 7. Commands, transactions and results

The v0.2 target includes text insertion/deletion; text-block split/merge; setting/extending selection; adding, removing and toggling marks; setting heading level and block type; replacing inline text/chips; wrapping and lifting bullet or ordered lists; inserting, removing and moving blocks; and undo/redo.

```kotlin
sealed interface DispatchResult {
    data class Applied(val change: EditorChange) : DispatchResult
    data class Rejected(val reason: Rejection) : DispatchResult
}

data class EditorChange(
    val transaction: EditorTransaction,
    val snapshot: EditorSnapshot,
    val changedNodeIds: Set<NodeId>,
    val selectionChanged: Boolean,
)
```

changedNodeIds is a public integration contract used by the Compose adapter for granular invalidation. A rejected command does not change revision, document, selection or history.

EditorCommand.Atomic(commands, finalSelection) groups document commands and an optional final directed selection in one revision and history entry. The final selection is validated against the resulting document before publishing the snapshot; an invalid point rejects the entire batch. Nested Atomic, SetSelection, undo and redo are forbidden inside the command list. Rich paste uses finalSelection for the caret after the inserted fragment.

TextHost remains a logical text node. MethodeBasicTextField uses the single-host EditorTextController; MethodeTextField uses DocumentInputController, one document selection and one platform input backend. A block renderer does not become a separate editable field.

In Compose, block-start markers (`# `, `## `, `### `, `1. `, `* `, `- `, `[] `, `> `, `" `, a triple backtick and exact `---`) are not committed as intermediate text. On a match the callback schedules recognition in the editor's coroutine scope; Compose continues showing the prior canonical snapshot until one final operation removes the marker, changes the block type and displays cleaned text. Headless controller recognition remains synchronous by default.

## 8. History

History stores immutable snapshots before and after accepted local transactions, excluding Compose buffers. Consecutive typing is grouped by a documented policy; structural commands, selection discontinuities and timeouts close the group. Undo/redo restores document and selection. Remote transactions, preview operations and rejected commands do not enter the local undo stack.

## 9. Normalization

Normalization restores required invariants: valid root and list structure, no forbidden empty containers, compatible marks and valid positions. It is pure, deterministic, idempotent, bounded, independent of network, clocks, randomness and Compose, and produces identical results across KMP targets. Exceeding the pass limit produces a hard rejection and diagnostic.

## 10. Extensions

A pure model extension can add schema definitions, commands, validation/normalization, plain-text projection and format codecs; it contains no `@Composable`.

```kotlin
val composeExtensions = composeEditorExtensions {
    blockRenderer(CalloutType, ::CalloutBlock)
    inlineRenderer(MentionType, ::MentionChip)
}
```

The same namespaced ID and version connect model, format and view. Missing renderers receive a safe fallback; a missing model codec creates an UnknownNode if the raw envelope is valid.

## 11. Editing modes and decorations

Core modes are editable, readOnly and restricted. commentOnly, suggestion, formFill and source are added with real workflows. Placeholders, search highlights, remote cursors, diagnostics and autocomplete previews are decorations. They map through transactions but are not serialized in the document.

## 12. Compose adapter

Both public editing surfaces use the same session:

```kotlin
MethodeBasicTextField(basicState) // one logical surface, marks/chips/lists
MethodeTextField(documentState)   // heterogeneous document, cross-block editing

val state = rememberMethodeTextFieldState(document)
MethodeTextField(state)
```

MethodeTextFieldState.content provides the current canonical RichTextDocument, including heading levels and inline content. It is a read-only projection, not a separate document copy.

Entering `# ` through `###### ` converts the current text block to h1–h6; a prefix without a space is not recognized. `1. ` creates a numbered list, `* ` and `- ` a bullet list, `[] ` an unchecked todo, `> ` and `" ` a quote, a triple backtick a code block, and exact `---` a divider. Heading shortcuts support H1–H6.

Extend recognized rules with EditorBlockInputRule and EditorTextController.blockInputRules. A rule returns the prefix to remove and an ordinary EditorCommand, giving the structural operation the same undo contract.

### Enter behavior

In MethodeTextField, adding a paragraph from a physical or software keyboard first deletes a selection, if any, then applies the current text-host rule and focuses the caret in the resulting snapshot. An IME-committed single newline is treated as Enter; a literal newline is retained only in a code block.

| Current block | Enter action |
|---|---|
| Paragraph | Next block is a paragraph |
| Heading h1–h6 | Current portion retains its level; next block is a paragraph |
| Empty todo/toggle without children | Current block remains; next block is a paragraph |
| Block inside quote | Next block is adjacent inside the same quote |
| Block inside table cell | Next block is created in the same cell |
| Nonempty todo | Next block has the same type |
| Nonempty toggle | Next block is a toggle; children remain on the current toggle |
| Toggle with empty text and children | Treated as nonempty and continues toggle mode |
| Nonempty ordered list item | Next item in the same list |
| Empty ordered list item | Exits into a paragraph; order and numbering are preserved |
| Nonempty bullet list item | Next row in the same list |
| Empty bullet list item | Exits into a paragraph |
| Code block | Newline inside the current block |

List-item transitions support only a flat item containing one paragraph; nested blocks and lists are outside this contract. A new MethodeTextField block must be an adjacent top-level block or inside a quote/table cell. Splitting a list item creates only the next adjacent item in the same list.

Tab and Shift+Tab move the caret across table cells in row-major order; Tab after the last cell adds a column. Selection within a table follows that order and preserves the grid on deletion. Crossing the outer boundary selects the table as a single atomic node.

EditorTextController is a UI-neutral bridge:

```kotlin
val controller = EditorTextController(session)
val host = controller.host(hostId)
controller.applyTextChange(
    hostId,
    text = widgetText,
    selection = EditorTextRange(selectionStart, selectionEnd),
    composing = isComposing,
)
```

MethodeEditorState has stable identity and adapts the controller to Compose. It stores only view-specific focus, viewport and layout state; document-surface blocks do not each have a TextFieldState. There is no direct canonical-document setter.
