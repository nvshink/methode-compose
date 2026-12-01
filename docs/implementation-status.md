# Implementation status

Last updated: 2026-10-02. This is a dated record, not a claim that the same checks have been rerun after later changes.

The project is actively migrating from single-host rich text to a block-based document editor. The code and sample remain prototypes; production readiness and release across all KMP targets have not been established.

## Present in the source

- `methode-editor-core` contains the document model, schema validation, editor session, text-host controller and current document input controller.
- `methode-editor-compose` contains a common document surface and platform input adapters for Android, iOS, JVM Desktop and Wasm.
- `methode-editor-format-json` contains a versioned canonical JSON codec, including schema-declared editable extension blocks.
- `methode-editor-format-text` contains an explicit plain-text projection.
- `methode-editor-format-markdown` contains the CommonMark/GFM adapter backed by JetBrains Markdown AST.
- `samples/composeApp` demonstrates document and basic editing surfaces, a toolbar, clipboard adapter and JSON/plain-text preview.

These statements describe source presence, not passing platform acceptance gates.

## Platform evidence

| Target | Adapter | Evidence recorded on 2026-10-02 |
| --- | --- | --- |
| Android | Compose platform text input and `InputConnection` | APK installed on Pixel 7 Pro. Gboard typing, Enter, Backspace, undo, touch range/delete/autoscroll, IME candidate replacement, and native hardware cut/paste/undo/redo passed. |
| iOS | UIKit `UITextView` interop | Library and sample passed Kotlin/Native iOS Arm64 klib cross-compilation. Apple final linking, simulator/device behavior, marked text, shortcuts, clipboard and VoiceOver were not verified. |
| Desktop/JVM | Swing `JTextArea` input client | Windows sample passed native `DESKTOP` input, Enter, Backspace merge, undo/redo, mouse range across three blocks, cut/paste with structure restored and one undo after paste. |
| Web/Wasm | DOM `textarea` input client | IAB smoke confirmed one textarea, input/Enter/Backspace, Shift selection, emoji, tables and clipboard. A repeated check of rich paste and focus restoration after drag passed. |

Physical Android with Gboard, Windows keyboard/mouse/clipboard and Wasm in IAB were checked. The full IME and accessibility matrix remains open. An iOS environment was unavailable; Windows cannot run the iOS simulator or build a native iOS binary with Apple tooling. Steps and captures are in [runtime evidence](evidence/README.md).

## Latest recorded checks

On 2026-10-02, the core JVM suite passed 93/93 tests, including both p95 5 ms performance-budget checks and atomic final selection. The Compose JVM suite passed 48/48, including stale Enter callbacks, cross-range echo, rich paste preserving marks and toggle children, a single undo and insertion after an atom. JSON passed 12/12 and plain text 5/5. Desktop/JVM library and sample, Android library and debug APK compiled. Wasm library/sample compilation, linking and webpack passed.

The lazy-buffer lifecycle test for 10,000 blocks improved from 98.394 s to 0.372 s after linearizing `EditorTextController.hosts` and holder projection. Assertions were unchanged: no retained buffers before requesting a host and one buffer after requesting the active host. This is not a measurement of the full 10,000-block editing workload.

The iOS library and sample passed Kotlin/Native iOS Arm64 cross-compilation after a `UITextView` constructor fix; Apple final linking and runtime remain unverified. Android and Windows runtime smokes passed. Wasm rich paste restored two original paragraphs and undo/redo worked in one step. A repeated quote-to-code drag through a table retained focus; copy produced TSV and JSON containing the full table. Android requests `TYPE_TEXT_FLAG_AUTO_CORRECT`; Gboard candidate replacement `teh` → `the ` and undo/redo passed. Automatic correction on space was not confirmed.

CJK IME, screen readers, offscreen drag/autoscroll on other platforms and the full lifecycle matrix remain unverified. These results do not close the full KMP/runtime matrix.

## Next work

Android smoke also confirmed caret visibility when the IME opens, manual scrolling without snap-back and touch edge-autoscroll with the anchor outside the viewport.

Obtain Apple final-link and simulator evidence on macOS and complete the remaining IME, offscreen selection, lifecycle and accessibility matrix. See [platform requirements](platforms.md) and the [quality plan](quality-plan.md).
