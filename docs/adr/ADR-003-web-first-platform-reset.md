# ADR-003: Web-first platform reset

## Status

Superseded by [ADR-004](ADR-004-compose-multiplatform-reset.md). This document records the abandoned web-first decision.

## Context

Текущая KMP-реализация объединяет canonical Kotlin model с Compose editing surface. Для полного document editor основными рисками являются IME, composition, selection, clipboard и совместимость с внешними rich-text источниками. Повторная нативная реализация этих механизмов на каждой платформе делает первую рабочую версию слишком дорогой.

Новая продуктовая цель шире Compose-компонента: конфигурируемая editor platform с profiles, schemas, extensions, formats и optional collaboration.

## Decision

1. Перезапустить основную реализацию как TypeScript monorepo.
2. Использовать ProseMirror как единственный внутренний rich-text engine v0.x.
3. Поставить DOM-view и React bindings первыми.
4. Использовать этот же web engine в Android WebView для сложных документов.
5. Не сохранять совместимость с Kotlin API, модулями и сериализованной моделью.
6. Не создавать engine adapter до появления второго работающего backend.
7. Сохранить идеи canonical JSON, diagnostics, unknown nodes и optional collaboration, но заново определить их контракты в TypeScript.
8. Рассматривать native Compose только как отдельный `plain`/`inline` adapter после web MVP.

## Consequences

- Текущие Gradle-модули будут удалены по migration plan.
- Пользователи прототипа должны переписать интеграцию; compatibility shims не будет.
- Сложный editor получает зрелую web input/selection основу и одинаковое поведение на desktop web и Android.
- Public API не обещает переносимость extensions между несуществующими engines.
- История Git остаётся единственным архивом старой реализации.
