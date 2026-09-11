# Текущий статус

Дата Compose/KMP reset: 2026-09-10; state bridge refactor: 2026-09-11.

## Принято

- продукт называется Methode Compose Editor;
- implementation — full KMP rewrite, не рефакторинг текущего prototype;
- pure `commonMain` core не зависит от Compose;
- Compose Multiplatform surface first-class для Android, iOS, Desktop/JVM и Web/Wasm;
- editing topology — block-based hybrid;
- base Compose artifact Foundation-only;
- первый release — basic rich text с cross-block editing;
- v0.1 formats — canonical JSON и plain text;
- compatibility со старым Kotlin API и JSON отсутствует;
- ADR-004 supersedes web-first ADR-003.

## Реальный код сейчас

Legacy KMP prototype удалён из active source graph на M3 cutover. Его
semantic/JSON/regression corpus сохранён verbatim в
[`legacy-fixtures/`](../legacy-fixtures/), а финальная implementation доступна
через Git history/tag `legacy-kmp-prototype-final`.

Active graph содержит только новые `methode-editor-*` модули и
multiplatform sample `samples/composeApp`.

## Что ещё не существует

- production remote publication credentials/repository endpoint;
- manual device accessibility and screen-reader evidence;
- full external-consumer matrix on every published target.

## Phase 1 / Новый KMP workspace

Созданы новые независимые модули:

- `methode-editor-core`;
- `methode-editor-format-json`;
- `methode-editor-format-text`;
- `methode-editor-testing`;
- `methode-editor-compose`;
- `samples/composeApp`.

Pure-Kotlin модули настроены на Android KMP library, iOS device/simulator,
JVM и Wasm. Compose surface использует только Runtime, Foundation и UI;
Material 3 подключён только в sample. Новые модули не зависят от legacy
`token-*`, `document-*` или `collaboration-*`.

Минимальные public entry points и smoke tests добавлены как foundation для
следующего vertical slice. Проверены JVM tests, Android, Desktop/JVM, iOS
Arm64 cross-compilation и Wasm compilation. `iosX64` оставлен только в
pure-Kotlin модулях, поскольку текущие Compose UI artifacts не публикуются
для этого simulator target.

## Текущая фаза

**Phase 4 / UI-neutral text bridge и default Compose surface: implemented.**

`methode-editor-core` содержит `EditorTextController` и общий public text-host
contract. `methode-editor-compose` содержит Compose adapter и Foundation-only
default composables. Sample содержит только Material showcase и integration
wiring.

Автоматическая проверка текущего refactor: JVM core/Compose tests, Android/Desktop/
Wasm/iOS Arm64 sample compilation и standalone published consumer smoke проходят.
На Windows полный `methode-editor-compose:allTests` дополнительно упирается в
настройку browser runner без обнаруженных Wasm-тестов, а core p95 benchmark
пограничен под нагрузкой текущего Java runtime; это отдельные release-environment
gates, не функциональные ошибки text bridge.

Документационное направление обновлено; green legacy report, fixture manifest,
production-data decision и tag `legacy-kmp-prototype-final` зафиксированы в
[legacy-baseline.md](legacy-baseline.md).

## Следующий разрешённый changeset

После `0.1.0-preview` — только release follow-ups: credentialed remote
publication, device evidence и новые features по отдельному versioned plan.

Источники правды: [ADR-004](adr/ADR-004-compose-multiplatform-reset.md), [architecture](architecture.md), [rewrite plan](migration-plan.md), [implementation plan](implementation-plan.md), [quality plan](quality-plan.md).
