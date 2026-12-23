# Vault – read-only inputs

Every agent reads from here and **no agent writes here**. These files are copies of `../../srs-doc/`, taken on 2026-11-26 and re-synced on 2026-11-28 (decisions from G0 preflight). If `srs-doc/` changes, re-copy and log it in `build/BUILD_LOG.md`.

## Mapping to the names used in `BUILD_ORCHESTRATOR.md`

| Orchestrator expects | Here | Status |
|---|---|---|
| `Handover_Packages/00-Shared-Foundations.md` | – | ✅ Approved at G0 (2026-11-30). Holds: Target Stack (§1), layering rules (§4), shared kernel (§5), outbox/inbox/events (§6), local environment (§7). Partial sources: `Design/Tactical-Design-Phase1.md` §2, §3, §18. |
| `Handover_Packages/BC-NN-*.md` | – | ✅ Approved at G0 (2026-11-30). One per module in `build/state.json`. Source per module: the matching section of `Design/Tactical-Design-Phase1.md` + its stories. |
| `Stories/Context_Map.md` | `Stories/Bounded-Context-Map-Phase1.drawio` (+ `-preview.svg`), `Design/DDD-Domain-Analysis.md` §7 | ✅ equivalent |
| `Stories/Event_Catalog.md` | `Stories/Event-Map-Phase1.md` | ✅ equivalent |
| `Stories/BC_Mapping.md` | `Stories/Bounded-Contexts-Phase1.csv` | ✅ equivalent |
| `Stories/Stories_Index.md` | `Stories/user-stories/README.md` | ✅ equivalent |
| `Stories/US-*.md` | `Stories/user-stories/US-*.md` | ✅ |
| `Stories/Saga_Catalog.md` | – | Written in Phase 2b to `build/design/Saga_Catalog.md` |

## Contents

| Folder | Files |
|---|---|
| `Design/` | `DDD-Domain-Analysis.md` (strategic design), `Tactical-Design-Phase1.md` (aggregates, invariants, events per context) |
| `Stories/` | `User-Stories-Phase1.md`, `user-stories/US-*.md`, `Event-Map-Phase1.md`, `Bounded-Contexts-Phase1.csv`, `Bounded-Context-Map-Phase1.drawio`, `Ubiquitous-Language-Matching-and-JobPosting.csv` |
| `SRS/` | The original SRS (Annex A) PDF |
| `Handover_Packages/` | 16 approved packages (G0, 2026-11-30) |
