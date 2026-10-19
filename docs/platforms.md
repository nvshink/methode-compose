# Compose Multiplatform и платформы

## 1. Общий принцип

Android, iOS, Desktop/JVM и Web/Wasm являются first-class targets. Document model, commands, transactions и основное Compose behavior общие. Платформенными остаются только реальные различия input, clipboard, accessibility и window integration.

## 2. Common Compose surface

`methode-editor-core` предоставляет document editing path и single-host text path:

- `EditorSession` хранит canonical document, schema validation и транзакции;
- `DocumentInputController` связывает один native input context с активным text block и cross-block `EditorSelection`;
- transient IME composition и локальное UTF-16 selection публикуются через document input contract;
- `EditorTextController` сохраняет отдельный API для basic single-host field.

`methode-editor-compose` предоставляет:

- `@Stable MethodeEditorState` как Compose document API над `EditorSession` и `DocumentInputController`;
- `MethodeBasicTextField` как Compose adapter над `EditorTextController`;
- `rememberMethodeEditorState` и lifecycle cleanup;
- block-based lazy viewport;
- один document-level input backend и transient IME composition;
- document-level selection/focus mapping и layout registry;
- read-only и editable block renderer slots;
- decorations и semantics;
- common keyboard/pointer behavior, где Compose API достаточно.

Base module Foundation-only. Material toolbar, dialogs и menus демонстрируются в sample и не входят в обязательный dependency graph.

## 3. Editing topology

```text
Document input backend (один на документ)
└── Lazy viewport
    ├── paragraph/heading/list item → text layout renderer
    ├── structural container        → common Compose layout
    ├── atomic node                 → composable renderer
    └── custom node                 → renderer + layout/hit-test contract
```

Canonical model — единственный persistent source of truth. `DocumentTextIndex`
задаёт виртуальные координаты для текста и атомарных узлов без общей строки.
`DocumentInputController` хранит transient composition buffer для активного
блока; native backend показывает IME только этот контекст. Пока composition
активна, синхронизация сохраняет её локальный buffer. Если canonical document,
selection или mark меняются извне и делают composition устаревшей, controller
отменяет preview и восстанавливает актуальный canonical text/selection. Commit
применяет composition как одну document transaction.

Cross-block selection принадлежит editor model. Enter/Backspace, keyboard
extension, focus transfer и lazy disposal обязаны сохранять selection anchors.
`MethodeBasicTextField` сохраняет собственный single-host `TextFieldState`;
`MethodeTextField` не создаёт поле для каждого блока.

## 4. Platform input backends

- Android: один `InputConnection` через Compose platform text input.
- iOS: один interop `UITextView` с локальным контекстом активного блока.
- Desktop/JVM: один Swing `JTextArea` input client.
- Web/Wasm: один скрытый DOM `textarea`, обрабатывающий `input`, selection, keydown и composition events.

Все backend-ы переводят platform selection и composition в команды одного
`DocumentInputController`; renderer-ы рисуют документ независимо от них.

### Текущая проверка

Эти четыре adapter-а существуют как прототипы, но их наличие не означает
production-ready support. Проверки 2026-10-02 подтвердили compile для Desktop/JVM
library/sample, Android library/debug APK, Wasm library/sample/link/webpack и Kotlin/Native
iOS Arm64 library/sample klib cross-compilation. iOS final Apple linking,
simulator и device behavior требуют macOS и Apple tooling.
Wasm IAB smoke подтвердил render, ровно одно native textarea, pointer caret,
cross-block Enter с вводом в новый suffix block, boundary Backspace merge,
undo/redo и clipboard copy/cut с plain text и `application/x-methode+json`.
Table smoke подтвердил TSV/structured copy полной grid, сохранение 2×2 при
удалении selected text, undo, row-major Tab и cross-block Shift+Right selection.
UTF-16 emoji insertion/navigation/backspace также прошли. Повторная browser
проверка подтвердила исправления: rich paste восстанавливает два абзаца, один
undo/redo отменяет/возвращает вставку, quote→code drag через table сохраняет focus.
Pixel 7 Pro с Gboard прошёл real software typing, Enter, boundary Backspace,
Undo/Redo, touch long press/drag через два абзаца с ручками и удаление диапазона.
Windows Desktop прошёл native typing, Enter/Backspace, mouse range через три
блока, cut/paste и undo/redo. Шаги и снимки: [runtime evidence](evidence/README.md).
Android запрашивает автокоррекцию через `TYPE_TEXT_FLAG_AUTO_CORRECT`.
Gboard candidate replacement и undo/redo прошли. Android sample учитывает IME
insets; caret после открытия клавиатуры остаётся видимым. Проверены ручная
прокрутка без snap-back и touch edge-autoscroll с anchor вне viewport.
Android hardware cut/paste/undo/redo прошли; shortcuts, пришедшие напрямую в
Compose, обрабатывает `KeyInputModifierNode` document input node.
Samsung Keyboard, VoiceOver, TalkBack, screen readers, CJK IME, offscreen
drag/autoscroll на остальных платформах, полная lifecycle матрица, clipboard interoperability across
applications и browser matrix не проверены. Release support remains gated on the platform checks in
sections 5–8.

## 5. Android

Проверяются Gboard, Samsung Keyboard, CJK composition, emoji, autocorrect, voice input, hardware keyboard, selection handles, TalkBack, clipboard MIME, process/activity recreation и window insets.

Android implementation не использует WebView и не поддерживает отдельную document model.

## 6. iOS

Проверяются software/hardware keyboards, marked text, autocorrection, dictation, emoji, selection handles, VoiceOver, clipboard UTTypes и lifecycle restoration. UIKit interop допускается только внутри узкого adapter для отсутствующей Compose capability.

## 7. Desktop/JVM

Проверяются Windows/macOS/Linux shortcuts, dead keys, IME, mouse drag selection, context menus, multi-window focus, clipboard flavors и screen readers на заявленной support matrix.

## 8. Web/Wasm

Проверяются browser text input/composition, clipboard permission fallback, pointer/touch selection, focus after DOM/canvas lifecycle, browser shortcuts и accessibility tree. Web использует Compose Multiplatform renderer, а не отдельный React/DOM editor.

Поддерживаемые browsers фиксируются перед v0.1 по реальной Compose/Wasm compatibility matrix.

## 9. Clipboard и drag/drop

Platform adapter переводит platform MIME/flavors в общий `ClipboardContent`. v0.1 обязан читать/писать internal JSON fragment и plain text. Markdown/HTML подключаются только вместе с adapters и sanitization.

Drag/drop block behavior не входит в v0.1; platform hooks появляются в v0.3 вместе с рабочим feature, а не заранее.

## 10. Accessibility

Для каждой платформы обязательны keyboard-only editing, visible focus, correct semantics, screen-reader labels/states, announcements ошибок и non-color-only feedback. Atomic/custom renderer обязан предоставить fallback semantics; отсутствие accessible behavior блокирует его выпуск.

## 11. Адаптивность и host UI

Библиотека не диктует toolbar/navigation layout. Document host использует
`MethodeEditorState` и document commands/capabilities; basic single-host host
может использовать `EditorTextController`. Host решает, использовать ли
toolbar, bottom sheet, context menu или keyboard-only UI. Editor корректно
работает при изменении constraints, orientation и window size без изменения
document state.
