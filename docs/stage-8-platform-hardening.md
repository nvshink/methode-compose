# Stage 8: multiplatform sample and platform hardening

## Shared scenario

`samples/composeApp` exposes one common Compose flow:

1. Open the sample document.
2. Edit text, including CJK and emoji.
3. Toggle bold/italic marks.
4. Create a bullet or ordered list and change its kind.
5. Select text across several blocks.
6. Copy and paste the internal fragment/plain-text fallback.
7. Undo and redo.
8. Export canonical JSON or plain text.

The sample uses `MethodeEditorState` and `MethodeEditorClipboardAdapter`; no
second document model or platform-specific editing path is introduced. The
toolbar uses `FlowRow` so it remains usable on narrow Android windows.

## Build gate

Verified on Windows:

```text
.\gradlew.bat :samples:composeApp:compileDebugKotlinAndroid
.\gradlew.bat :samples:composeApp:compileKotlinDesktop
.\gradlew.bat :samples:composeApp:compileKotlinWasmJs
.\gradlew.bat :samples:composeApp:compileKotlinIosArm64
```

All four compilation targets pass. The iOS entry point is the only host glue:
`iosMain/Main.kt` returns a `ComposeUIViewController`.

## Device/browser gate

These checks remain manual because they require the named runtime/input stack:

| Target | Required checks | Status in this Windows workspace |
|---|---|---|
| Android | Gboard, Samsung Keyboard, CJK, emoji, hardware keyboard, selection handles, IME recreation | Build verified; device run pending |
| iOS | marked text, autocorrection, dictation, emoji, software/hardware keyboard | Arm64 compile verified; Simulator/device run pending on macOS |
| Desktop | shortcuts, dead keys, pointer selection, clipboard | Build verified; runtime matrix pending |
| Web/Wasm | Chromium, Firefox, Safari baseline, focus, clipboard permission fallback | Wasm compile verified; browser matrix pending |

Platform-specific code should be added only when one of these checks exposes a
real host difference. Until then, the common state-based input and clipboard
payload contract remains the source of truth.
