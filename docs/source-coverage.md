# Coverage of `new plan.md`

| Original plan section | Normative decision |
|---|---|
| 1. Product and profiles | [product-vision.md](product-vision.md) §§1–3 |
| 2. Model/editor/view/collaboration state | [architecture.md](architecture.md) §2, [editor-model.md](editor-model.md) §5 |
| 3. KMP/Compose architecture | [architecture.md](architecture.md) §§3–6 |
| 4–5. Model, schema, constraints | [editor-model.md](editor-model.md) §§1–4 |
| 6–7. Transactions and selection | [editor-model.md](editor-model.md) §§6–8 |
| 8–9. Compose surface/performance | [platforms.md](platforms.md) §§2–3, [quality-plan.md](quality-plan.md) §6 |
| 10. Extensions | [architecture.md](architecture.md) §9, [editor-model.md](editor-model.md) §10 |
| 11–12. Formats, clipboard, platform services | [formats.md](formats.md), [platforms.md](platforms.md) §§4–6 |
| 13. Collaboration | [collaboration.md](collaboration.md) |
| 14. Modules | [architecture.md](architecture.md) §§4–5 |
| 15–16. v0.1 and release train | [implementation-plan.md](implementation-plan.md) |
| 17. Risks | [quality-plan.md](quality-plan.md) §§3–10 |
| 18. Recommendation | [product-vision.md](product-vision.md) §4, [ADR-004](adr/ADR-004-compose-multiplatform-reset.md) |

## Explicit decisions

- Separate pure KMP core from Compose snapshot and input state.
- Select a block-based hybrid editor instead of one giant BasicTextField.
- Include all-target compatibility in the v0.1 gate.
- Focus v0.1 on basic rich text; inline entities and Markdown/HTML follow in v0.2.
- Keep Material 3 out of the base Compose artifact.
- Do not introduce engine or CRDT abstractions before a second implementation or selected spike.

This records the original plan's mapping; later plans and dated implementation evidence may differ.
