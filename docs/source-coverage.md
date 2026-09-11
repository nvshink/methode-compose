# Покрытие `new plan.md`

| Раздел исходного плана | Нормативное решение |
|---|---|
| 1. Продукт и профили | [product-vision.md](product-vision.md) §§1–3 |
| 2. Model/editor/view/collaboration state | [architecture.md](architecture.md) §2, [editor-model.md](editor-model.md) §5 |
| 3. KMP/Compose architecture | [architecture.md](architecture.md) §§3–6 |
| 4–5. Model, schema, constraints | [editor-model.md](editor-model.md) §§1–4 |
| 6–7. Transactions и selection | [editor-model.md](editor-model.md) §§6–8 |
| 8–9. Compose surface/performance | [platforms.md](platforms.md) §§2–3, [quality-plan.md](quality-plan.md) §6 |
| 10. Extensions | [architecture.md](architecture.md) §9, [editor-model.md](editor-model.md) §10 |
| 11–12. Formats, clipboard, platform services | [formats.md](formats.md), [platforms.md](platforms.md) §§4–6 |
| 13. Collaboration | [collaboration.md](collaboration.md) |
| 14. Modules | [architecture.md](architecture.md) §§4–5 |
| 15–16. v0.1 и release train | [implementation-plan.md](implementation-plan.md) |
| 17. Risks | [quality-plan.md](quality-plan.md) §§3–10 |
| 18. Recommendation | [product-vision.md](product-vision.md) §4, [ADR-004](adr/ADR-004-compose-multiplatform-reset.md) |

## Осознанные решения

- pure KMP core отделён от Compose snapshot/input state;
- block-based hybrid editor выбран вместо одного giant `BasicTextField`;
- all-target compatibility входит в v0.1 gate;
- v0.1 фокусируется на basic rich text; inline entities и Markdown/HTML идут в v0.2;
- base Compose artifact не зависит от Material 3;
- engine/CRDT abstractions не создаются до второй implementation или выбранного spike.
