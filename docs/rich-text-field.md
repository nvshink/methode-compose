# MethodeRichTextField (experimental)

`MethodeRichTextField` edits one inline stream with real Compose chips. It sits
between the label-based `MethodeBasicTextField` and document-oriented
`MethodeTextField`. A newline stays text; a chip occupies one UTF-16 offset.
The backing paragraph, document and `EditorSession` remain internal.

```kotlin
@OptIn(ExperimentalMethodeRichTextApi::class)
@Composable
fun MessageInput(initialContent: List<RichTextNode>) {
    val state = rememberMethodeRichTextFieldState(initialContent)
    MethodeRichTextField(
        state = state,
        textStyle = MaterialTheme.typography.bodyLarge,
        inlineContent = richTextInlineContent {
            chip(
                size = MethodeInlineElementSize(96.sp, 30.sp),
                chipType = TypeId("app:person"),
            ) { chip, context ->
                UserChip(label = chip.label, selected = context.selected)
            }
        },
        markStyles = MethodeMarkStyles(
            bold = SpanStyle(fontWeight = FontWeight.Bold),
            italic = SpanStyle(fontStyle = FontStyle.Italic),
        ),
    )
}
```

`UserChip` is application content. A runnable icon-and-label example is in the
sample's **MethodeRichTextField** tab:

```powershell
.\gradlew.bat :samples:composeApp:run
```

## Renderer contract

Custom renderers must declare positive, finite `sp` or `em` dimensions and
`PlaceholderVerticalAlign` through `MethodeInlineElementSize`. The same
placeholder reserves space in `BasicText` and constrains the composable. A size
function can vary the reservation per chip. Custom content is not measured
intrinsically: icons must fit the declared space. Unregistered chips use a label
renderer sized with `TextMeasurer`, the actual font, text style and padding.

`chip(size = ...)` registers a fallback; adding `chipType` overrides it for that
type. Initial content supports only `TextNode` and `ChipNode`. The registry does
not introduce arbitrary model node types.

Renderers receive `InlineElementContext(selected, enabled, focused)` and must make
selection visible. Renderers are passive: no buttons, focus targets, pointer
handlers or separate editing semantics. The field owns input and exposes chip
labels for accessibility. Interactive controls require a separate interaction
and accessibility design.

## State and input

State exposes committed `content: List<RichTextNode>` and directed
`selection: TextRange`. Initial content is read once; use a Compose `key` to
reset it. State is not automatically saved across destruction.

- `insertChip` atomically replaces the selection.
- `toggleMark`, `applyMark` and `removeMark` format selected text or subsequent
  input. Applying/removing across mixed runs is idempotent and one undo step.
- `setSelection`, `undo`, `redo`, `canUndo` and `canRedo` provide field operations.
- `copySelection` returns internal JSON, a rich fragment, HTML and plain text.
  Plain text uses chip labels. `paste` prefers structured data, then HTML, then
  plain text; pasted block boundaries become newlines.
- `setClipboardAdapter` overrides the platform clipboard. Failed clipboard
  writes leave cut content intact.

Both compact fields share `SingleHostTextFieldState`, including the existing
controller, clipboard and history. The basic field keeps its public signatures.

IME preedit stays outside the canonical session and undo history until commit.
The display projection moves chips after inserted preedit and hides chips
replaced by preedit. External session revisions invalidate it. Explicit state
operations and focus loss finish composition.

Rendering uses `BasicText`/`InlineTextContent` and the existing platform input
backends. Cursor drawing, selection, pointer hit testing, navigation and IME
anchoring consume one `TextLayoutResult`, exposed through `onTextLayout`.

`singleLine` scrolls horizontally and displays existing newlines as spaces with
identical offsets. Newly typed line breaks become spaces. Multiline mode scrolls
vertically; line limits bound the viewport, never stored content. Placeholder
content appears only when empty. `decorationBox` must invoke its inner field once.

Mouse selection, long-press word selection and semantic selection are implemented.
Navigation/deletion use platform grapheme segmentation, including combining marks
and emoji. Ctrl/Alt word movement uses the visible text layout. Ctrl/Cmd shortcuts
cover selection, clipboard, history and bold/italic.

Keyboard type, capitalization, autocorrection and action hints are forwarded to
Android, iOS and Web; desktop uses its native client. `onKeyboardAction` can
handle actions; defaults handle Done/Next/Previous. Advanced `platformImeOptions`,
`hintLocales` and `showKeyboardOnFocus` are not fully implemented by the custom
backends. This is not a secure password field. Web navigation needs `Intl.Segmenter`.

## Evidence and remaining gates

Verified on the Windows workspace:

| Check | Result |
| --- | --- |
| Compose JVM functional regression suite | Passed |
| Existing document adapter performance gate | Intermittent: one run measured p95 22.6154 ms against 20 ms; isolated rerun with one Gradle worker passed |
| State, mixed marks, clipboard, atomic deletion and undo | Passed |
| Transient CJK composition before/replacing a chip | Passed in state tests |
| Exact sizes, wrapping, caret edges and RTL hit testing | Passed on JVM/Skia |
| Real Compose renderer bounds equal placeholder bounds | Passed; PNG in `library/methode-editor-compose/build/reports/rich-text-field/` |
| Desktop UI: cursor after chip, native typing, wrapping, Ctrl+Z | Verified through UI automation |
| Desktop UI: injected Chinese and emoji beside chip | Verified; not a real candidate-window IME test |
| Android library and JVM/Wasm library/sample compilation | Passed |
| iOS compilation/execution | Pending; requires macOS |

A full 78-test run passed before the final native shortcut adjustment. After that
adjustment, 77 functional tests passed and the existing timing test exceeded its
budget once. Its isolated rerun passed without changing the test or threshold.

The opt-in remains until these release gates are completed:

- Real IME candidate composition on all target platforms, commit/cancel,
  focus loss and external changes while composing.
- Device tests for long lines, resizing, scrolling, mixed bidi movement and
  insertion at wrapped chip boundaries.
- Touch selection handles, selection extension and drag autoscroll. Current
  touch support is tap positioning and long-press word selection with an edit menu.
- Screen-reader verification of editable text, labels, selection and native
  focus/geometry. Windows automation currently sees only the window subtree.
- Keyboard option parity and refinements such as Home/End, PageUp/PageDown and
  preserving preferred horizontal position through vertical movement.

This is an experimental geometry/input prototype and first public surface.
It does not establish completed cross-platform editing or accessibility readiness.
Arbitrary inline types and interactive controls are deferred.

The placeholder contract follows the Compose
[InlineTextContent API](https://developer.android.com/reference/kotlin/androidx/compose/foundation/text/InlineTextContent).
