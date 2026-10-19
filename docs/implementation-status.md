# Текущий статус

Дата актуализации: 2026-10-02.

Проект находится в активной миграции от single-host rich text к document editor
с блоками. Код и sample остаются прототипом; production-ready support и выпуск
на все KMP targets пока не подтверждены.

## Реализовано в исходниках

- `methode-editor-core` содержит document model, schema validation, editor
  session, text-host controller и текущий document input controller.
- `methode-editor-compose` содержит common document surface и platform input
  adapters для Android, iOS, JVM Desktop и Wasm.
- `methode-editor-format-json` содержит версионированный canonical JSON codec,
  включая schema-declared editable extension blocks.
- `methode-editor-format-text` содержит явную plain-text projection.
- `samples/composeApp` показывает document и basic editing surfaces, toolbar,
  clipboard adapter и JSON/plain-text preview.

Эти пункты описывают наличие кода, а не прохождение platform acceptance gates.

## Platform evidence

| Target | Adapter | Текущее подтверждение |
| --- | --- | --- |
| Android | Compose platform text input + `InputConnection` | APK установлен на Pixel 7 Pro. Gboard typing/Enter/Backspace/Undo, touch range/delete/autoscroll, IME candidate replacement и native hardware cut/paste/undo/redo прошли. |
| iOS | UIKit `UITextView` interop | Library и sample прошли Kotlin/Native iOS Arm64 klib cross-compilation. Apple final linking, simulator/device, marked text, shortcuts, clipboard и VoiceOver не проверены. |
| Desktop/JVM | Swing `JTextArea` input client | Windows sample: нативный ввод `DESKTOP`, Enter, Backspace merge, Undo/Redo, mouse range через три блока, cut/paste с восстановлением структуры и один undo после paste прошли. |
| Web/Wasm | DOM `textarea` input client | IAB smoke подтвердил одно textarea, ввод/Enter/Backspace, Shift selection, emoji, таблицы и clipboard. Повторная проверка rich paste и focus restoration после drag прошла. |

Проверены физический Android с Gboard, Windows keyboard/mouse/clipboard и Wasm
в IAB. Полная IME/accessibility матрица остаётся открытой. Пользователь подтвердил,
что среды iOS сейчас нет; Windows не может запустить iOS simulator или собрать
native iOS binary с Apple toolchain. Подробные шаги и снимки — в
[runtime evidence](evidence/README.md).

## Последние проверки

На 2026-10-02 core JVM suite прошёл 93/93, включая оба performance-budget
проверки с порогом p95 5 ms и проверку атомарного итогового выделения. Compose
JVM suite прошёл 48/48, включая stale Enter callback, cross-range echo,
rich paste с сохранением marks и toggle children, один undo и вставку после atom;
JSON format —
12/12; plain-text format — 5/5. Desktop/JVM library и sample, Android library
и debug APK скомпилировались. Wasm library/sample compile/link и webpack прошли.

Тест lazy buffer lifecycle для документа из 10 000 блоков ускорился с 98.394 s
до 0.372 s после линейной реализации `EditorTextController.hosts` и holder
projection. Assertions теста не менялись: он проверяет ноль retained buffers до
запроса и один buffer после запроса активного host; он не измеряет общий editing
workload на 10 000 блоках.

iOS library и sample прошли Kotlin/Native iOS Arm64 cross-compilation после
исправления конструктора `UITextView`; Apple final linking и runtime не проверены.
Android и Windows разблокированы пользователем; перечисленные runtime smoke
прошли. Wasm rich paste теперь восстанавливает два исходных абзаца, undo/redo
работает одним шагом. Повторный quote→code drag через table сохраняет focus;
copy даёт TSV и JSON с полной таблицей. Android input теперь запрашивает
`TYPE_TEXT_FLAG_AUTO_CORRECT`; Gboard candidate replacement `teh`→`the ` и
undo/redo прошли. Автоматическая коррекция по пробелу пока не подтверждена.
CJK IME, screen readers, offscreen drag/autoscroll на остальных платформах и полная lifecycle матрица
остаются непроверенными. Результаты не закрывают полную KMP/runtime матрицу.

## Дальше

Android smoke также подтвердил caret visibility после открытия IME, ручную
прокрутку без snap-back и touch edge-autoscroll с anchor вне viewport.

Нужно получить Apple final-link/simulator evidence на macOS и пройти оставшуюся
IME, offscreen selection, lifecycle и accessibility матрицу. См. [platform
requirements](platforms.md) и [quality plan](quality-plan.md).
