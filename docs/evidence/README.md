# Runtime evidence — 2026-10-02

Проверки выполнены на текущем dirty checkout. Они дополняют core 93/93,
Compose 48/48, JSON 12/12 и plain text 5/5; полная миграция ещё не принята.

## Android

Pixel 7 Pro, Android 17, debug sample APK, Gboard English (UK).

1. Tap в текстовом абзаце открыл реальную экранную Gboard.
2. Software Return разделил абзац; нажатия `t`, `e`, `s`, `t` добавили `test`
   в новый блок, сохранив caret и focus.
3. Четыре software Backspace удалили `test`; пятый объединил два абзаца.
4. Toolbar Undo/Redo восстановили split/merge.
5. Touch DOWN с удержанием, MOVE в следующий абзац, UP выделили диапазон
   через два блока; видны две selection handles, клавиатура осталась открытой.
6. Software Backspace удалил весь диапазон и объединил сохранённые края;
   Undo восстановил исходный документ.

![Gboard input after Enter](android-soft-input.png)

![Touch range across two blocks](android-touch-range.png)

В доступном переключателе Gboard есть English (UK) и русский; CJK keyboard
не настроена. Наличие Unicode в sample не считается CJK composition test.

После добавления `TYPE_TEXT_FLAG_AUTO_CORRECT` и установки нового APK Gboard
показала candidates для `teh`. Выбор `the` заменил слово и добавил пробел;
один Undo вернул `teh`, Redo восстановил `the `. Автоматическое исправление
по пробелу не сработало при текущих настройках клавиатуры; подтверждена замена
через реальный IME candidate, а не вся autocorrect матрица.

![Gboard correction result](android-autocorrect.png)

После исправления IME insets и caret visibility:

- tap в последнем абзаце открыл Gboard и прокрутил этот абзац над клавиатурой;
- медленный swipe вернул предыдущие блоки, сохранив focus без snap-back;
- long press в предыдущем абзаце, MOVE к нижнему краю viewport и удержание
  включили autoscroll; исходный anchor ушёл за viewport, диапазон продолжился
  через всю таблицу, divider и code до последнего абзаца;
- после UP сохранились диапазон и focused input у его head.

Аппаратные Android shortcuts проверены через native key events после добавления
`KeyInputModifierNode` на document input node: Ctrl+X удалил touch range через
два абзаца, Ctrl+V восстановил оба абзаца, один Ctrl+Z отменил paste, Ctrl+Y
вернул его. События с duration 300 ms использовались для удержания modifiers.

![Caret above the keyboard](android-ime-viewport.png)

![Touch selection with edge autoscroll](android-autoscroll-range.png)

## Desktop

Windows, JVM sample, AWT/Swing input backend. Ввод отправлялся через нативный
Windows input в окно `Methode Editor`.

1. Click в абзаце и ввод `DESKTOP` изменили текст.
2. Return разделил абзац; boundary Backspace объединил его; Ctrl+Z восстановил split.
3. Mouse drag выделил диапазон через три абзаца.
4. Ctrl+X удалил диапазон с объединением сохранённых краёв.
5. Ctrl+V восстановил три абзаца; один Ctrl+Z отменил paste,
   Ctrl+Shift+Z вернул его.
6. Повторный drag после этих операций сохранил рабочее выделение.

![Desktop cross-block selection](desktop-cross-block-selection.jpg)

На свежем Desktop sample после caret visibility fix повторно прошли click,
Return и нативный ввод `NEXT` в новый блок с caret после текста.

![Desktop native input after Enter](desktop-native-input.jpg)

Windows UI Automation в этом запуске показывала только окно и системные
кнопки; screen-reader acceptance этим smoke не подтверждён.

## Web/Wasm

Compose sample, webpack development bundle, Codex IAB, viewport 1280×720.

- Ровно один DOM textarea (`Document editor`).
- Pointer caret, обычный ввод `WEB`, Return, ввод `NEXT` в новый блок.
- Boundary Backspace, Ctrl+Z/Ctrl+Shift+Z; Shift+Right через границу блока.
- Emoji: вставка, перемещение по UTF-16 границе, удаление целой surrogate pair.
- Table: TSV/JSON copy, удаление текста с сохранением grid 2×2, undo,
  row-major Tab между ячейками.
- Cross-block cut/paste восстановили два исходных абзаца; один undo/redo
  отменил/вернул paste.
- Повторный quote→code drag через table сохранил focus textarea; copy дал
  полную таблицу, divider и code с language в internal JSON, TSV в plain text.
- После caret visibility fix свежий bundle снова прошёл `WEB`→Enter→`NEXT`
  с focus в новом блоке при фактическом IAB viewport 574×668.
- На этом bundle повторный cross-block cut/paste восстановил три абзаца,
  сохранив focused textarea, caret offset 11 и textarea count 1.

## Незакрытые обязательные проверки

- iOS: пользователь подтвердил отсутствие среды. Arm64 klib cross-compilation
  прошла, но final Apple linking и реального UIKit ввода не было.
- CJK composition, screen readers, offscreen drag/autoscroll на остальных
  платформах, полный lifecycle,
  дополнительные клавиатуры/OS/browser combinations и clipboard между приложениями.
- Автоматическая коррекция по пробелу и прочая autocorrect матрица требуют
  отдельной проверки; Gboard candidate replacement и undo/redo прошли.

Compile и перечисленные smoke не означают завершение четырёхплатформенной миграции.
