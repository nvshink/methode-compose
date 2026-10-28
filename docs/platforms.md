# Compose Multiplatform and platforms

## 1. Common principle

Android, iOS, Desktop/JVM and Web/Wasm are first-class targets. The document model, commands, transactions and main Compose behavior are shared. Only actual differences in input, clipboard, accessibility and window integration remain platform-specific.

## 2. Common Compose surface

Core provides document editing and single-host text paths:

- EditorSession owns the canonical document, schema validation and transactions.
- DocumentInputController connects one native input context to the active text block and cross-block EditorSelection.
- Transient IME composition and local UTF-16 selection are published through the document input contract.
- EditorTextController retains a separate API for the basic single-host field.

The Compose module provides stable MethodeEditorState as the document API over the session and document input controller; MethodeBasicTextField over EditorTextController; rememberMethodeEditorState and lifecycle cleanup; a lazy block viewport; one document input backend and transient IME composition; document selection and focus mapping and layout registry; read-only and editable renderer slots; decorations and semantics; and common keyboard and pointer behavior where Compose APIs suffice.

The base module is Foundation-only. Material toolbars, dialogs and menus are demonstrated in the sample and are not mandatory dependencies.

## 3. Editing topology

```text
Document input backend (one per document)
└── Lazy viewport
    ├── paragraph/heading/list item → text layout renderer
    ├── structural container        → common Compose layout
    ├── atomic node                 → composable renderer
    └── custom node                 → renderer + layout/hit-test contract
```

The canonical model is the only persistent source of truth. DocumentTextIndex defines virtual coordinates for text and atomic nodes without a shared string. DocumentInputController maintains a transient composition buffer for the active block; the native backend shows the IME only that context. Synchronization preserves the local buffer while composition is active. If an external document, selection or mark change makes composition stale, the controller cancels the preview and restores current canonical text and selection. Commit applies composition as one document transaction.

Cross-block selection belongs to the editor model. Enter/Backspace, keyboard extension, focus transfer and lazy disposal must preserve selection anchors. MethodeBasicTextField retains its own single-host TextFieldState; MethodeTextField does not create a field per block.

## 4. Platform input backends

- Android: one InputConnection through Compose platform text input.
- iOS: one interop UITextView with the active block's local context.
- Desktop/JVM: one Swing JTextArea input client.
- Web/Wasm: one hidden DOM textarea handling input, selection, keydown and composition events.

All backends translate platform selection and composition into commands for one DocumentInputController; renderers draw the document independently.

### Recorded verification

The adapters exist as prototypes, which does not establish production support. On 2026-10-02 the recorded builds covered Desktop/JVM library and sample, Android library and debug APK, Wasm library/sample compilation, linking and webpack, and Kotlin/Native iOS Arm64 library/sample klib cross-compilation. Apple final linking and simulator/device behavior require macOS and Apple tooling.

The Wasm IAB smoke covered rendering, exactly one native textarea, pointer caret, cross-block Enter, boundary Backspace merge, undo/redo, plain-text and internal JSON clipboard, table TSV/structured copy, grid-preserving delete/undo, row-major Tab, cross-block Shift+Right, and UTF-16 emoji insertion/navigation/backspace. A repeat check confirmed two-paragraph rich paste with one undo/redo and focus retention during quote-to-code drag through a table.

A Pixel 7 Pro with Gboard passed software typing, Enter, boundary Backspace, undo/redo, two-paragraph touch selection and range deletion. Windows Desktop passed native typing, Enter/Backspace, mouse range across three blocks, cut/paste and undo/redo. See [runtime evidence](evidence/README.md).

Android requests autocorrection with TYPE_TEXT_FLAG_AUTO_CORRECT. Gboard candidate replacement and undo/redo passed. The sample accounts for IME insets; caret visibility after keyboard opening, manual scrolling without snap-back, touch edge-autoscroll with an offscreen anchor and hardware cut/paste/undo/redo passed. Shortcuts delivered directly to Compose are handled by the document input KeyInputModifierNode.

Samsung Keyboard, VoiceOver, TalkBack and other screen readers, CJK IME, offscreen drag/autoscroll on other platforms, the full lifecycle matrix, cross-application clipboard interoperability and the browser matrix were not verified. Release support remains gated on sections 5–8.

## 5. Android

Verify Gboard, Samsung Keyboard, CJK composition, emoji, autocorrect, voice input, hardware keyboard, selection handles, TalkBack, clipboard MIME, process/activity recreation and window insets. Android does not use WebView or a separate document model.

## 6. iOS

Verify software/hardware keyboards, marked text, autocorrection, dictation, emoji, selection handles, VoiceOver, clipboard UTTypes and lifecycle restoration. UIKit interop is limited to a narrow adapter for unavailable Compose capabilities.

## 7. Desktop/JVM

Verify Windows/macOS/Linux shortcuts, dead keys, IME, mouse drag selection, context menus, multi-window focus, clipboard flavors and screen readers across the declared support matrix.

## 8. Web/Wasm

Verify browser input/composition, clipboard permission fallback, pointer/touch selection, focus after DOM/canvas lifecycle, browser shortcuts and accessibility tree. Web uses the Compose Multiplatform renderer, not a separate React/DOM editor. Supported browsers are fixed before v0.1 according to the actual Compose/Wasm compatibility matrix.

## 9. Clipboard and drag/drop

The platform adapter converts MIME/flavors to common ClipboardContent. v0.1 must read and write internal JSON fragments and plain text. Markdown and HTML are added with adapters and sanitization. Block drag/drop is outside v0.1; platform hooks arrive with a working v0.3 feature, not in advance.

## 10. Accessibility

Every platform requires keyboard-only editing, visible focus, correct semantics, screen-reader labels and states, error announcements and feedback that does not rely only on color. Atomic and custom renderers must provide fallback semantics; inaccessible behavior blocks release.

## 11. Adaptivity and host UI

The library does not dictate toolbar or navigation layout. A document host uses MethodeEditorState and document commands/capabilities; a basic single-host integration can use EditorTextController. The host chooses toolbar, bottom sheet, context menu or keyboard-only UI. The editor must handle changes in constraints, orientation and window size without changing document state.
