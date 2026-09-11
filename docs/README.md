# Карта документации

Документация описывает целевую версию Methode Compose Editor после полного rewrite KMP/Compose-библиотеки.

| Документ | Что фиксирует |
|---|---|
| [product-vision.md](product-vision.md) | продукт, аудитории, профили и порядок поставки |
| [architecture.md](architecture.md) | pure KMP core, Compose adapter, модули и зависимости |
| [editor-model.md](editor-model.md) | canonical model, schema, selection, transactions и extensions |
| [platforms.md](platforms.md) | общий Compose UI и границы Android/iOS/Desktop/Web |
| [formats.md](formats.md) | JSON, adapters, losses, unknown nodes и migrations |
| [collaboration.md](collaboration.md) | optional binding/provider layer и convergence requirements |
| [migration-plan.md](migration-plan.md) | полный rewrite без compatibility layer |
| [implementation-plan.md](implementation-plan.md) | фазы, результаты и exit gates |
| [quality-plan.md](quality-plan.md) | input matrix, accessibility и performance budgets |
| [implementation-status.md](implementation-status.md) | фактическое состояние и следующий разрешённый changeset |
| [source-coverage.md](source-coverage.md) | соответствие разделов `new plan.md` нормативным документам |
| [legacy-baseline.md](legacy-baseline.md) | M0 build/test baseline, fixtures, data decision и freeze policy |

## Нормативность

1. ADR фиксируют решения и причины.
2. Документы выше описывают действующее целевое состояние.
3. `new plan.md` — согласованное продуктовое основание; детальные контракты находятся в `docs/`.
4. [ADR-004](adr/ADR-004-compose-multiplatform-reset.md) отменяет web-first решение ADR-003.
5. Старые KMP-планы остаются только историческими redirects и не являются backlog.

## Правило изменения

Изменение публичной модели, canonical JSON, platform matrix, module boundaries или migration order одновременно обновляет соответствующий документ, ADR и exit gate. Новая abstraction не добавляется без первой работающей реализации и теста.
