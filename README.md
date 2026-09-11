# Methode Compose Editor

`methode-compose` переориентируется в **Methode Compose Editor** — Kotlin Multiplatform-библиотеку для нативных rich-text и document editors на Compose Multiplatform.

Целевая архитектура: pure Kotlin editor core в `commonMain`, Compose-first editing surface и узкие platform adapters для Android, iOS, Desktop/JVM и Web/Wasm. Текущая реализация считается прототипом; новая версия создаётся полным rewrite без совместимости со старым Kotlin API и JSON.

## Документация

- [Целевое видение и исходный план](new%20plan.md)
- [Видение продукта](docs/product-vision.md)
- [Целевая архитектура](docs/architecture.md)
- [Модель документа и редактирования](docs/editor-model.md)
- [Compose и платформы](docs/platforms.md)
- [Собственный UI поверх controller](docs/custom-ui.md)
- [Форматы и сохранность данных](docs/formats.md)
- [Collaboration](docs/collaboration.md)
- [План rewrite](docs/migration-plan.md)
- [Поэтапная реализация](docs/implementation-plan.md)
- [Качество и производительность](docs/quality-plan.md)
- [Release gates и публикация](docs/stage-9-release-gates.md)
- [Текущий статус](docs/implementation-status.md)
- [Legacy M0 baseline и freeze policy](docs/legacy-baseline.md)

Нормативными являются документы из `docs/`; архитектурные решения фиксируют ADR. Действующее направление закреплено в [ADR-004](docs/adr/ADR-004-compose-multiplatform-reset.md).

Готовая Compose-реализация:

```kotlin
val state = rememberMethodeTextFieldState(document)
MethodeTextField(state)
```

Для собственного UI используйте `EditorTextController` из `methode-editor-core`;
он не зависит от Compose и принимает text, selection и IME composition.
