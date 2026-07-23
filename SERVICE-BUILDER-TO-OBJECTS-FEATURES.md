# Morphix — Features

**Product:** Morphix (morph Service Builder → Liferay Objects)  
**Workspace:** `morphix`  
**Module:** `modules/liferay-morphix` (`com.morphix.web` **2.0.0**)  
**Control Panel:** Objects → **Morphix**  
**Target:** Liferay DXP 2026.Q2.x  
**Status:** ✅ **v2.0 COMPLETE** — Rollback, batch client extension, promote package, partition pre-flight, REST/CI API

### Why “Morphix”?

Morphix is a made-up brand name from **morph** — to transform shape or form.

In this product it means: take a Service Builder model and **morph** it into a Liferay Object (structure + data).

---

## Releases

| Version | Scope | Status |
|---------|--------|--------|
| **v1.0** | Discover → Map → Create → Migrate → Reconcile → Audit | ✅ |
| **v1.1** | Relationships, picklists, layouts/views, scope, deletion policy | ✅ |
| **v1.2** | Sync (Object ↔ SB) + hybrid Keep/Migrate/Integrate/Defer | ✅ |
| **v2.0** | REST/CI, rollback, batch client extension, Marketplace packaging | ✅ |

### Platform-backed extras

| When | Feature |
|------|---------|
| **v1.0** | ServiceBuilder-grade parser; batched migrate + Morphix async jobs |
| **v1.1** | Picklists; layouts/views; scope mapping; relationship deletion policy |
| **v1.2** | SystemObjectDefinitionManager stub generator; notification (website); Groovy/webhook sync |
| **v2.0** | Batch client extension (`batch-engine-data.json`); multi-env promote; partition pre-flight |

---

## v1.2 features (COMPLETE)

| Feature | Ship form | In Morphix JVM? |
|---------|-----------|-----------------|
| Keep / Migrate / Integrate / Defer classifier | Analyze UI + Execute respects mode | Yes |
| SystemObject stub generator | Downloadable ZIP | No (customer deploys) |
| Object → SB sync | Webhook Object Actions + sample Groovy in ZIP | Action register: Yes |
| Groovy / webhook | Webhook attach + Groovy sample artifact | Partial |
| Job notifications | `UserNotificationEvent` (website) | Yes |
| SB → Object ModelListener | Generated module ZIP + conflict policy on plan | No (customer deploys) |
| Headless smoke | `getObjectEntriesCount` + API Details badge | Yes |
| Runbook Markdown | Download from Execute | Yes (generation) |

## v2.0 features (COMPLETE)

| Feature | Ship form | In Morphix JVM? |
|---------|-----------|-----------------|
| Rollback (undo a job) | `RollbackService` + Execute button + REST | Yes |
| Migrated-entry tracking | `MorphixJob.MigratedEntry` (max 5000/job), persisted | Yes |
| Job history (was: latest only) | `MorphixJobStore.MAX_JOBS` 1 → 20 | Yes |
| Batch client extension export | Downloadable ZIP (`morphix-batch-<ns>`) | No (customer deploys) |
| Promote package export | Downloadable ZIP (CX + runbook + pre-flight + CI script) | No (customer deploys) |
| Partition pre-flight | JDBC connectivity + table/column checks, JSON/Markdown | Yes (generation) |
| REST / CI API | JAX-RS under `/o/morphix/v1.0` (jobs, rollback, ready, CI dry-run gate) | Yes |
| Marketplace packaging | `MARKETPLACE.md` runbook (LPKG / workspace publish) | No (manual) |

### Honest v2.0 boundaries

- **Rollback** only resolves **company-scoped** Object entries (no
  `groupId` tracked per migrated entry yet) — site/depot-scoped entries
  are reported as failed with a manual-cleanup message instead of
  guessing a group id.
- **Batch client extension / promote package exports** skip Object
  **relationships** and **Picklist** fields — plain scalar fields only.
  Documented in the generated ZIP `README.md`.
- **REST dry-run** has no portlet session to fall back on: `GET
  /v1.0/ci/dry-run-report` always returns 404; the real CI gate is `POST
  /v1.0/ci/dry-run-report` with a `service.xml` payload in the body.
- **Partition pre-flight** table/column checks are best-effort JDBC
  metadata lookups — a table not found is a WARN (verify manually), not
  a hard FAIL, since drivers vary in case-sensitivity and catalog/schema
  handling.

### Still deferred (v2.1+)

- Unique-finder → true 1-1 heuristic  
- Localization field migration  
- Native Dispatch / Batch Engine jobs  
- Full `NotificationTemplate` email pipelines  
- Live OSGi install of generated stubs  
- Site/depot-scoped rollback (needs per-entry `groupId` tracking)  
- Relationships + Picklists in the batch client extension export  

---

## Accuracy rules (always)

1. Support matrix before execute  
2. No silent column/relationship drop  
3. Explicit skip is audited  
4. External reference = legacy PK  
5. Post-migrate reconcile with pass/fail  
6. Per-row failure quarantine  
7. Dry-run required outside dev (configurable)

---

## Out of scope

- Auto-rewrite `*LocalServiceImpl` logic into Object Actions  
- Auto-convert portlet/JSP UI to Fragments  
- Migrate Liferay portal core entities  
- Auto DROP SB tables after migrate  

---

## Done when (v1.2 pilot)

1. Analyze sets Keep/Migrate/Integrate/Defer per entity; Execute skips non-Migrate  
2. Integrate ZIP downloads a compiling stub scaffold  
3. Sync listener ZIP + conflict policy documented in runbook  
4. Optional webhook Object Actions attach after create when URL set  
5. Job finish sends website notification (when enabled)  
6. Headless smoke PASS/FAIL appears on API Details  

---

## Done when (v2.0 pilot)

1. Every successful migrate row adds a `MorphixJob.MigratedEntry`; job history keeps the last 20 jobs (was 1)  
2. Execute's Rollback button (or `POST /o/morphix/v1.0/jobs/{jobId}/rollback`) deletes every Object entry a completed job created, and only those entries  
3. Batch client extension ZIP downloads and matches the `portalx-batch-objects` UPSERT shape  
4. Promote package ZIP nests the batch CX, runbook, partition pre-flight, and a CI script  
5. Partition pre-flight reports PASS/WARN/FAIL per JDBC/table/column check  
6. `GET /o/morphix/v1.0/jobs`, `GET /o/morphix/v1.0/jobs/{jobId}`, and `POST /o/morphix/v1.0/ci/dry-run-report` all work with only an admin token — no portlet session required  
7. `MARKETPLACE.md` documents LPKG / workspace-publish packaging and required permissions  
