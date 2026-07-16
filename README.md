# Morphix

**Product:** Morphix (Service Builder → Liferay Objects)  
**Module:** `modules/liferay-morphix` (`com.morphix.web` **1.0.0**)  
**Control Panel:** Objects → **Morphix**  
**Target:** Liferay DXP 2026.Q2.x

## What this is

Clay / Lexicon Control Panel workbench to morph Service Builder models into Liferay Objects.

Feature plan: [`../SERVICE-BUILDER-TO-OBJECTS-FEATURES.md`](../SERVICE-BUILDER-TO-OBJECTS-FEATURES.md)

## Current status (v1.0 shell)

| Tab | Status |
|-----|--------|
| Overview | Readiness snapshot (release, home, DB, read-only) |
| Discover / Analyze / Execute / Reconcile | Placeholder (next increments) |
| Audit | JSONL audit under `data/morphix/audit.jsonl` |
| Settings | Shows `morphix.read.only` |

## Security

- Company admin / omniadmin only
- Guest blocked from Control Panel access
- Optional read-only mode:

```properties
# portal-ext.properties
morphix.read.only=true
```

## Build & deploy

```bash
cd morphix
./gradlew :modules:liferay-morphix:deploy
```

`liferay.workspace.home.dir` in `gradle.properties` must point at your DXP home (default `../liferay-dxp`).

## End-to-end check

1. Sign in as administrator  
2. Control Panel → **Objects** → **Morphix**  
3. Confirm Overview readiness values  
4. Open Audit / Settings tabs  

## License

Add your license before public release.
