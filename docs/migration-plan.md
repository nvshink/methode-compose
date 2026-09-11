# План полного KMP/Compose rewrite

## 1. Цель

Заменить текущий prototype новой Kotlin implementation архитектуры Methode Compose Editor: pure KMP core, Compose Multiplatform editor и first-class Android/iOS/Desktop/Web targets.

Runtime/API compatibility со старыми modules, types и serialized JSON не сохраняется.

## 2. Неизменяемые правила

1. Legacy code сохраняется в Git tag/history и используется только как source of semantic fixtures.
2. Новая implementation не копирует package names ради совместимости.
3. Старый JSON не распознаётся автоматически public runtime.
4. Deprecated facades, dual write и adapters между двумя runtime APIs не создаются.
5. Cutover выполняется только после functional replacement v0.1.
6. Все target families проходят одинаковые core contracts до publication.
7. Production documents, если они существуют, конвертируются отдельным offline tool.

## 3. Что переносится как знание

- separation model/editor/view/collaboration;
- stable IDs и transaction-only changes;
- schema versions, diagnostics и unknown preservation;
- format capability/loss contracts;
- existing editor/format tests как behavioral fixtures;
- выявленные IME, selection и Compose recomposition failure cases.

Существующие classes и implementation не считаются foundation новой версии.

## 4. Судьба текущих modules

| Legacy module | Решение | Новая граница |
|---|---|---|
| `token-core`, `token-compose` | удалить после v0.1 replacement | atomic inline feature в v0.2 |
| `document-core` | fixtures only | `methode-editor-core` |
| `document-compose` | не рефакторить | `methode-editor-compose` |
| `document-json` | semantic fixtures | `methode-editor-format-json` |
| `document-markdown` | parser corpus only | новый adapter v0.2 |
| file/SQLite storage | удалить из editor SDK | host application responsibility |
| collaboration modules | convergence ideas only | новая выбранная implementation v0.4 |
| Android sample | удалить при cutover | multiplatform `samples/composeApp` |

## 5. Data migration

До implementation start фиксируется наличие production legacy documents. Если их нет, converter не создаётся.

Если они есть:

1. собрать corpus/checksums и backup;
2. описать mapping legacy model → canonical v1;
3. сделать отдельный CLI/offline converter;
4. выдавать per-document converted/rejected/loss report;
5. выполнить dry run и verify output;
6. убрать converter из runtime artifacts.

## 6. Rewrite phases

### M0. Freeze and baseline

Принять ADR-004/docs, получить green legacy report, сохранить fixtures/data decision и поставить `legacy-kmp-prototype-final`.

### M1. Parallel clean modules

Создать только modules Phase 1 нового implementation plan. Legacy modules остаются read-only reference; никаких dependencies из новых modules в legacy.

### M2. Functional replacement

Завершить Phases 1–4: pure core, JSON/text, Compose renderer/editing и all-target v0.1 gates.

### M3. Cutover — complete

Legacy modules и старый Android sample удалены из working tree и root graph.
`settings.gradle.kts` содержит только новые KMP modules и multiplatform sample;
legacy implementation сохранена в Git history/tag. Migration, semantic и
regression fixtures перенесены verbatim в `legacy-fixtures/`.

### M4. Cleanup — complete

Fixture corpus сохранён, canonical JSON v1 зафиксирован golden contract tests,
а release gates и performance budget baseline включены в root build. Остаются
только credentialed remote publication и manual/device evidence, если они
требуются конкретным release host.

## 7. Rollback

До M3 rollback — возврат к tag `legacy-kmp-prototype-final`. После M3 — отдельный revert/cut release. Compatibility layer не является rollback mechanism.

## 8. Definition of rewritten

- active source graph не содержит legacy modules/packages;
- `methode-editor-core` не зависит от Compose;
- v0.1 basic rich text опубликован для Android/iOS/Desktop/Web;
- canonical JSON v1 и fixtures зафиксированы;
- Compose performance/input gates пройдены;
- active docs не предписывают TypeScript, React, ProseMirror или WebView;
- production-data decision выполнено.
