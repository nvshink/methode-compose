# Видение Methode Compose Editor

## 1. Продукт

Methode Compose Editor — Kotlin Multiplatform-библиотека, из которой разработчик собирает нативный Compose editor конфигурацией schema, extensions, policies, formats и UI slots.

```text
Methode Compose Editor
├── pure KMP model/editing core
├── Compose Multiplatform state and view
├── schemas and extensions
├── format adapters
└── optional collaboration
```

Это не готовый Notion clone, не WebView wrapper и не пять независимых editors. Один transaction engine обслуживает профили `plain`, `inline`, `rich-text`, `block` и `document`.

## 2. Аудитория и обещание

Библиотека предназначена для KMP-команд, которым нужны rich text, domain entities, custom blocks или совместное редактирование без отдельной реализации на каждой Compose-платформе.

Разработчик получает:

- одинаковые document/schema/command contracts на Android, iOS, Desktop и Web;
- нативный Compose UI без DOM и WebView;
- заменяемый UI через slots без изменения document model;
- canonical JSON и явные diagnostics/losses форматов;
- optional features без обязательной collaboration или Material dependency;
- headless core для тестов, import/export и server-side Kotlin/JVM use.

## 3. Профили и release order

| Профиль | Назначение | Поставка |
|---|---|---|
| `rich-text` | paragraphs, headings, lists, marks, cross-block editing | v0.1 |
| `plain` | ограниченный одно-/многострочный текст | v0.2 preset поверх core |
| `inline` | atomic chips, mentions, autocomplete | v0.2 |
| `block` | custom blocks, slash menu, DnD, tables/files | v0.3 |
| `document` | comments, suggestions, sections, collaboration workflows | после v0.4 |

Профиль — набор schema nodes, commands и defaults. Он не создаёт новый engine и не скрывает optional dependencies.

## 4. Принятые решения

1. Реализация — Kotlin Multiplatform + Compose Multiplatform.
2. First-class targets первой версии: Android, iOS, Desktop/JVM и Web/Wasm.
3. Model/editing core остаётся pure Kotlin и не зависит от Compose.
4. Compose module использует block-based hybrid surface, state-based text input и granular invalidation.
5. Базовый UI зависит от Compose Foundation/UI/Runtime, но не от Material 3.
6. v0.1 — basic rich text с cross-block selection, canonical JSON и plain text.
7. Текущий код переписывается полностью; Kotlin API и legacy JSON несовместимы с новой версией.
8. UI меняет документ только commands/transactions.
9. Collaboration и тяжёлые formats подключаются отдельными modules.
10. Неизвестные extension nodes сохраняются, но не редактируются без codec/renderer.

## 5. Не входит в v0.1

- chips/mentions и arbitrary inline composables;
- tables, images/files, DnD и slash menu;
- Markdown/HTML/DOCX adapters;
- collaboration, comments и suggestions;
- Material UI kit;
- сменный engine adapter;
- compatibility wrappers для текущих modules/API;
- spreadsheet, canvas, PDF или code-editor model families.

## 6. Критерий успеха

v0.1 считается рабочей, когда один public KMP artifact graph предоставляет basic rich-text editing на всех четырёх target families, core contract tests совпадают, platform IME/selection suites проходят, а изменение одного блока не вызывает document-wide recomposition или serialization.
