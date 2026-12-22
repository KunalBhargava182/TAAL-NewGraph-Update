# TAAL v3 compatibility test client

A client app written ONLY from the March 21, 2026 TAAL SDK integration guide (Kotlin
`MainActivity.kt` + Java `JavaClient.java`), plus the v3 guide's new examples
(`app/src/v3only/`). It proves v3 is a drop-in upgrade: the same code builds with the March
AARs and with the v3 AARs.

Put the AARs in place first (not committed):
- `app/libs/march/` : the root `taal-core.aar` + `taal-ui-kit.aar` of this repo (= March 21 release)
- `app/libs/v3/` : `dist/taal-sdk-3.0.0/taal-core.aar` + `taal-ui-kit.aar`

Create `local.properties` with your `sdk.dir`, then from the repo root:

```
./gradlew -p docs/taal-v3/compat-client -Psdk=march :app:assembleDebug :app:assembleRelease
./gradlew -p docs/taal-v3/compat-client -Psdk=v3    :app:assembleDebug :app:assembleRelease
```

Tested 2026-12-22: both build (debug + minified release), v3 also with client Java 1.8 and 11.
On a Samsung SM-A065F with TAAL_PRO: SurrUtils CONNECTED, core recorder start/stop, recorder
screen opened from the old `getIntent(...)`, Lungs recording saved, `RESULT_OK` +
`filePath`, player opened from `TaalPlayerActivity.getIntent(context, filePath)`.
