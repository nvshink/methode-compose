# Runtime evidence — 2026-10-02

Checks were performed on the dirty checkout at the time. They supplement core 93/93, Compose 48/48, JSON 12/12 and plain text 5/5; the full migration was not yet accepted.

## Android

Pixel 7 Pro, Android 17, debug sample APK, Gboard English (UK).

1. Tapping a text paragraph opened the real on-screen Gboard.
2. Software Return split the paragraph; `t`, `e`, `s`, `t` added `test` in the new block while preserving caret and focus.
3. Four software Backspaces deleted `test`; the fifth merged the paragraphs.
4. Toolbar Undo/Redo restored the split/merge.
5. Touch DOWN and hold, MOVE into the next paragraph and UP selected a range across two blocks; two handles were visible and the keyboard remained open.
6. Software Backspace deleted the range and merged the retained edges; Undo restored the original document.

![Gboard input after Enter](android-soft-input.png)

![Touch range across two blocks](android-touch-range.png)

The available Gboard switcher contained English (UK) and Russian; no CJK keyboard was configured. Unicode in the sample is not a CJK composition test.

After adding `TYPE_TEXT_FLAG_AUTO_CORRECT` and installing the new APK, Gboard showed candidates for `teh`. Selecting `the` replaced the word and added a space; one Undo restored `teh`, and Redo restored `the `. Automatic correction on space did not work with the current keyboard settings. This confirms replacement using a real IME candidate, not the full autocorrect matrix.

![Gboard correction result](android-autocorrect.png)

After the IME inset and caret visibility fix:

- Tapping the final paragraph opened Gboard and scrolled the paragraph above the keyboard.
- A slow swipe returned to earlier blocks, retaining focus without snap-back.
- Long-pressing an earlier paragraph, moving to the viewport's bottom edge and holding triggered autoscroll; the original anchor moved offscreen and the range continued across the full table, divider and code to the last paragraph.
- After UP, the range and focused input at its head remained.

Android hardware shortcuts were tested with native key events after adding KeyInputModifierNode to the document input node: Ctrl+X deleted the touch range across two paragraphs, Ctrl+V restored both, one Ctrl+Z undid paste and Ctrl+Y restored it. Events of 300 ms duration held the modifiers.

![Caret above the keyboard](android-ime-viewport.png)

![Touch selection with edge autoscroll](android-autoscroll-range.png)

## Desktop

Windows, JVM sample, AWT/Swing input backend. Input was sent through native Windows input to the `Methode Editor` window.

1. Clicking a paragraph and typing `DESKTOP` changed the text.
2. Return split the paragraph; boundary Backspace merged it; Ctrl+Z restored the split.
3. Mouse drag selected a range across three paragraphs.
4. Ctrl+X deleted the range and merged the retained edges.
5. Ctrl+V restored three paragraphs; one Ctrl+Z undid paste, and Ctrl+Shift+Z restored it.
6. A repeat drag after these operations retained working selection.

![Desktop cross-block selection](desktop-cross-block-selection.jpg)

After the caret visibility fix, a fresh Desktop sample again passed click, Return and native `NEXT` input into the new block with the caret after the text.

![Desktop native input after Enter](desktop-native-input.jpg)

Windows UI Automation exposed only the window and system buttons in this run; this smoke does not establish screen-reader acceptance.

## Web/Wasm

Compose sample, webpack development bundle, Codex IAB, viewport 1280×720.

- Exactly one DOM textarea (`Document editor`).
- Pointer caret, normal `WEB` input, Return and `NEXT` input in the new block.
- Boundary Backspace, Ctrl+Z/Ctrl+Shift+Z and Shift+Right across a block boundary.
- Emoji insertion, navigation over the UTF-16 boundary and deletion of a whole surrogate pair.
- Table TSV/JSON copy, text deletion preserving a 2×2 grid, undo and row-major Tab.
- Cross-block cut/paste restored two original paragraphs; one undo/redo reversed/restored paste.
- Repeated quote-to-code drag through a table retained textarea focus; copy included the complete table, divider and code language in internal JSON and TSV in plain text.
- After the caret visibility fix, a fresh bundle again passed `WEB` → Enter → `NEXT` with focus in the new block at the actual 574×668 IAB viewport.
- On that bundle, repeated cross-block cut/paste restored three paragraphs with the textarea focused, caret offset 11 and textarea count 1.

## Outstanding mandatory checks

- iOS: the user confirmed no environment was available. Arm64 klib cross-compilation passed, but Apple final linking and actual UIKit input were not tested.
- CJK composition, screen readers, offscreen drag/autoscroll on other platforms, the full lifecycle, additional keyboard/OS/browser combinations and cross-application clipboard.
- Automatic correction on space and the remaining autocorrect matrix require separate checks; Gboard candidate replacement and undo/redo passed.

Compilation and the listed smokes do not establish completion of the four-platform migration.
