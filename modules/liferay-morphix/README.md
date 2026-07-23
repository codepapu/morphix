# Morphix — liferay-morphix module

Control Panel portlet under **Objects → Morphix**.

| | |
|--|--|
| BSN | `com.morphix.web` |
| Version | **2.0.0** |
| Target | DXP 2026.Q2 / Jakarta EE |

Full product guide (features, how they work, step-by-step):  
**[`../../README.md`](../../README.md)**

Feature plan: [`../../SERVICE-BUILDER-TO-OBJECTS-FEATURES.md`](../../SERVICE-BUILDER-TO-OBJECTS-FEATURES.md)

## Build

```bash
./gradlew :modules:liferay-morphix:deploy
```

## Config (`portal-ext.properties`)

```properties
morphix.read.only=false
morphix.batch.size=100
morphix.notify.on.job=true
```
