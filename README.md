# Morphix

**Product:** Morphix (Service Builder → Liferay Objects)  
**Module:** `modules/liferay-morphix` (`com.morphix.web` **1.0.0**)  
**Control Panel:** Objects → **Morphix**  
**Target:** Liferay DXP 2026.Q2.x  
**Status:** ✅ **v1.0 complete**

## What this is

Clay / Lexicon Control Panel workbench to morph Service Builder models into Liferay Objects.

Feature plan: [`../SERVICE-BUILDER-TO-OBJECTS-FEATURES.md`](../SERVICE-BUILDER-TO-OBJECTS-FEATURES.md)

## v1.0 tabs

| Tab | Status |
|-----|--------|
| Overview | Readiness (DXP, DB, Objects API, jobs, read-only) |
| Discover | Templates (Low/Med/High), upload `service.xml`, namespace list, entity discovery |
| Analyze | Support matrix, field mapping, dry-run + CSV/JSON export |
| Execute | Create Objects / Migrate / Both — confirm token, batch jobs, quarantine |
| Reconcile | SB vs Object counts + ERC sample, CSV export |
| Audit | JSONL audit under `data/morphix/audit.jsonl` |
| Settings | `morphix.read.only`, batch size, confirm token |

## End-to-end pilot

1. Discover → download **Low** template (or upload your `service.xml`) → **Upload and Discover**  
2. Analyze → **Build plan** → review matrix → **Dry-run**  
3. Execute → action **Create + Migrate** → confirm token `I_UNDERSTAND` → start  
4. Reconcile → run and check pass/fail  
5. Audit → confirm actions logged  

> Data migrate needs the Service Builder tables present in the portal DB (deployed SB module). Create-only works from `service.xml` alone.

## Security

- Company admin / omniadmin only  
- Confirm token `I_UNDERSTAND` for execute  
- Optional read-only:

```properties
morphix.read.only=true
morphix.batch.size=100
```

## Build & deploy

```bash
cd morphix
./gradlew :modules:liferay-morphix:deploy
```

`liferay.workspace.home.dir` in `gradle.properties` must point at your DXP home (default `../liferay-dxp`).

## License

Add your license before public release.
