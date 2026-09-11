# Compose Multiplatform и платформы

## 1. Общий принцип

Android, iOS, Desktop/JVM и Web/Wasm являются first-class targets. Document model, commands, transactions и основное Compose behavior общие. Платформенными остаются только реальные различия input, clipboard, accessibility и window integration.

## 2. Common Compose surface

`methode-editor-core` предоставляет UI-neutral text bridge:

- `EditorTextController` над одним `EditorSession`;
- text hosts в document order;
- `EditorTextHostState` с text и локальным UTF-16 selection;
- committed input, IME composition и selection reconciliation;
- одинаковый API для Compose, native UI и другого host UI.

`methode-editor-compose` предоставляет:

- `@Stable MethodeEditorState` как Compose adapter над `EditorTextController`;
- `rememberMethodeEditorState` и lifecycle cleanup;
- block-based lazy viewport;
- state-based text input для editable blocks;
- document-level selection/focus mapping;
- read-only и editable block renderer slots;
- decorations и semantics;
- common keyboard/pointer behavior, где Compose API достаточно.

Base module Foundation-only. Material toolbar, dialogs и menus демонстрируются в sample и не входят в обязательный dependency graph.

## 3. Editing topology

```text
Lazy viewport
├── paragraph/heading/list item → TextFieldState
├── structural container        → common Compose layout
├── atomic node                 → composable renderer
└── custom node                 → extension slot
```

Canonical model — единственный persistent source of truth. Controller хранит
нейтральный input/composition buffer, а `TextFieldState` является только его
Compose projection. Reconciliation не заменяет buffer во время composition и
применяет минимальную committed transaction.

Cross-block selection принадлежит editor model, а не одному text field. Enter/Backspace, keyboard extension, focus transfer и lazy disposal обязаны сохранять selection anchors.

## 4. Android

Проверяются Gboard, Samsung Keyboard, CJK composition, emoji, autocorrect, voice input, hardware keyboard, selection handles, TalkBack, clipboard MIME, process/activity recreation и window insets.

Android implementation не использует WebView и не поддерживает отдельную document model.

## 5. iOS

Проверяются software/hardware keyboards, marked text, autocorrection, dictation, emoji, selection handles, VoiceOver, clipboard UTTypes и lifecycle restoration. UIKit interop допускается только внутри узкого adapter для отсутствующей Compose capability.

## 6. Desktop/JVM

Проверяются Windows/macOS/Linux shortcuts, dead keys, IME, mouse drag selection, context menus, multi-window focus, clipboard flavors и screen readers на заявленной support matrix.

## 7. Web/Wasm

Проверяются browser text input/composition, clipboard permission fallback, pointer/touch selection, focus after DOM/canvas lifecycle, browser shortcuts и accessibility tree. Web использует Compose Multiplatform renderer, а не отдельный React/DOM editor.

Поддерживаемые browsers фиксируются перед v0.1 по реальной Compose/Wasm compatibility matrix.

## 8. Clipboard и drag/drop

Platform adapter переводит platform MIME/flavors в общий `ClipboardContent`. v0.1 обязан читать/писать internal JSON fragment и plain text. Markdown/HTML подключаются только вместе с adapters и sanitization.

Drag/drop block behavior не входит в v0.1; platform hooks появляются в v0.3 вместе с рабочим feature, а не заранее.

## 9. Accessibility

Для каждой платформы обязательны keyboard-only editing, visible focus, correct semantics, screen-reader labels/states, announcements ошибок и non-color-only feedback. Atomic/custom renderer обязан предоставить fallback semantics; отсутствие accessible behavior блокирует его выпуск.

## 10. Адаптивность и host UI

Библиотека не диктует toolbar/navigation layout. Host получает
`EditorTextController`, commands, capability state и slots и решает, использовать
ли toolbar, bottom sheet, context menu или keyboard-only UI. Editor корректно
работает при изменении constraints, orientation и window size без изменения
document state.
