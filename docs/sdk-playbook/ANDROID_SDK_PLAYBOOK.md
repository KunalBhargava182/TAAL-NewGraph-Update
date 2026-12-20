# Android SDK Playbook — how to turn an app into "core + ui-kit" AAR SDKs

**Written:** 2026-12-03, from the TAAL monorepo (`TaalDemoApp`, branch `StemzAppBranch`).
**Purpose:** a reusable, project-independent recipe for building client SDKs (AAR files) out of
an existing Android app, plus the integration/test guides that go with them. It is based on
what we actually did twice in this repo — **taal-core + taal-ui-kit** (1st generation) and
**taal-stemz-core + taal-stemz-ui-kit** (2nd generation) — including the mistakes we hit and
fixed.

Companion file: [`CLAUDE_CODE_SDK_PROMPT.md`](CLAUDE_CODE_SDK_PROMPT.md) — paste it into Claude
Code inside any other Android project to make it follow this playbook.

---

## Part A — What we have in this repo today (inventory, read-only check 2026-12-03)

### A.1 AAR files on disk

| File | Size | Date | What it is | Status |
|---|---|---|---|---|
| `taal-core.aar` (repo root) | 55 KB | 2026-05-28 | Old prebuilt of `:taal-core` | **Stale** — source has changed a lot since; do not hand out. Rebuild instead. |
| `taal-ui-kit.aar` (repo root) | 133 KB | 2026-05-28 | Old prebuilt of `:taal-ui-kit` | **Stale**, same reason |
| `dist/taal-stemz-sdk-1.0.0/taal-stemz-core.aar` | 478 KB | 2026-09-25 | Release (obfuscated) build of `:taal-stemz-core` | Current, device-tested 2026-09-29 |
| `dist/taal-stemz-sdk-1.0.0/taal-stemz-ui-kit.aar` | 560 KB | 2026-09-25 | Release (obfuscated) build of `:taal-stemz-ui-kit` | Current, device-tested 2026-09-29 |
| `*/build/intermediates/local_aar_for_lint/…/out.aar` | — | — | Gradle build intermediates | Not SDKs — ignore |

`*.aar` is git-ignored (`.gitignore:12`), so AARs are never committed — they are always rebuilt
from source.

### A.2 SDK modules (source of the AARs)

| Module | Namespace | minSdk | Java | Minified release | Resource prefix | Depends on |
|---|---|---|---|---|---|---|
| `:taal-core` | `com.musediagnostics.taal` | 24 | 1.8 | **No** | — | core-ktx, coroutines |
| `:taal-ui-kit` | `com.musediagnostics.taal.uikit` | 24 | 1.8 | **No** | none set | `implementation(project(":taal-core"))`, AndroidX UI, Navigation, MPAndroidChart |
| `:taal-stemz-core` | `com.musediagnostics.taal.stemz` | 26 | 17 | **Yes** (`-repackageclasses com.musediagnostics.o.core`) | — | core-ktx, coroutines, `api` ONNX Runtime 1.29.0 |
| `:taal-stemz-ui-kit` | `com.musediagnostics.taal.stemz.uikit` | 26 | 17 | **Yes** (`-repackageclasses com.musediagnostics.o.uikit`) | `tsuk_` | `api(project(":taal-stemz-core"))`, AndroidX UI, Navigation, `api` MPAndroidChart |
| `:taal-segmentation` / `:taal-segmentation-core` | `com.purnacardio.signal.pcg…` | 26 / JVM | 17 | No | — | internal libraries, folded into stemz-core |

Build commands:
```bash
./gradlew :taal-core:assembleRelease :taal-ui-kit:assembleRelease
./gradlew :taal-stemz-core:assembleRelease :taal-stemz-ui-kit:assembleRelease
# output: <module>/build/outputs/aar/<module>-release.aar
```

### A.3 What the 2nd generation (stemz) fixed vs the 1st (taal-core/ui-kit)

This table is the core lesson of the playbook — **build every new SDK the 2nd-generation way.**

| Topic | 1st gen (taal-core / ui-kit) | 2nd gen (stemz) — do this |
|---|---|---|
| Obfuscation | none, every internal class readable | R8 on release; public API kept by name, internals renamed |
| Duplicate classes between two obfuscated AARs | n/a | `-repackageclasses '<unique.pkg>'` **per SDK** — otherwise both emit `a.a` → "Duplicate class a.a" in the client app |
| Resource clashes with the host app | no prefix | `resourcePrefix = "tsuk_"` on the UI kit |
| FileProvider authority | `${applicationId}.taaluikit.fileprovider` | own unique authority `${applicationId}.taalstemz.fileprovider`, exposed via a public helper |
| Activity launch | client had to declare activities (with `tools:replace`) | activities merged from the library manifest, `exported="false"`; client calls `XActivity.getIntent(context, …)` |
| Config | scattered | one `getIntent(...)` with named, defaulted params; carried as intent extras to every screen |
| Result to the caller | ad-hoc | documented `RESULT_OK` + `RESULT_FILE_PATH` extra |
| Version | not exposed | `BuildConfig.SDK_VERSION` (core) + `TaalStemzUiKit.VERSION` (ui-kit) |
| Dependencies in the guide | two missing deps found only by a client build error | every Maven dep listed in the guide, verified by a throwaway consumer build |
| Guide testing | written, then sent | test guide → independent tester builds an app with **only** AARs + guide → fix every gap → then official guide |
| Debug logging | shipped | `-assumenosideeffects` strips `Log.v/d/i` from release |

---

## Part B — The flow (10 phases)

```
 0 Audit app ─► 1 Decide (ask owner) ─► 2 Create library modules ─► 3 Design public API
      ─► 4 R8 / consumer rules ─► 5 Tests + release AARs ─► 6 Throwaway consumer build
      ─► 7 Test guide ─► 8 Independent device test (loop back to 2–7 on any gap)
      ─► 9 Official integration guide ─► 10 Hand-off folder + docs + versioning
```

Golden rules for the whole flow:
1. **The original app is never broken.** SDK modules are built from *copies* of the app's code
   (we copied stemz-app's code into the stemz SDKs; stemz-app itself was untouched). Migrating
   the app onto the SDK is a separate, later decision.
2. **Ask, don't assume,** for every product decision (Phase 1). Record the answers.
3. **Nothing goes to a client that wasn't built and run from the AAR files alone.**
4. **Docs are generated from tested files, never retyped.**

### Phase 0 — Audit the app (read-only)

Produce an inventory before writing anything:
- Every feature the app has, and which files implement it.
- Split each file into a layer:
  - **Engine / core** — logic with no screens: hardware/IO, recording, DSP, maths, file formats,
    networking, ML models, utils. Must not import `Fragment`/`Activity`/layouts.
  - **UI kit** — Activities, Fragments, ViewModels, custom Views, layouts, drawables, nav graphs,
    themes, strings.
  - **App-only** — things the SDK must NOT carry: app's Room DB / patient records, login,
    analytics, debug screens, dead code, experiments.
- Every external dependency (Maven coordinate + version), native `.so` libs, assets (models,
  images — note large ones), permissions, manifest components, FileProviders.
- Dead code / unreachable screens (we found several — don't ship them).
- Build facts: AGP, Kotlin, Gradle, JDK, compile/min/target SDK, Java target.

Output: an audit table + a proposed split, shown to the owner.

### Phase 1 — Decisions to ask the owner (one by one)

Use this as the question list. Our stemz answers are shown as examples.

| # | Decision | Stemz example |
|---|---|---|
| 1 | SDK names (AAR file names) and root packages | `taal-stemz-core.aar` / `com.musediagnostics.taal.stemz`; `taal-stemz-ui-kit.aar` / `…stemz.uikit` |
| 2 | Shape: core only, ui-kit only, or core + ui-kit | core + ui-kit (ui-kit includes core) |
| 3 | Standalone, or built on an existing SDK | standalone copy (changes to the other SDK can't break it) |
| 4 | Which features are in / out | all screens in; hum filter out |
| 5 | Defaults for every option | Lite filter, 15 s auto-stop, 10 dB pre-amp |
| 6 | minSdk / compileSdk / Java target | 26 / 34 / 17 |
| 7 | CPU ABIs (if native code) | arm64-v8a + armeabi-v7a |
| 8 | Obfuscate the release AARs? | yes |
| 9 | Branding / theming (fixed, or overridable colors) | stemz look, colors overridable |
| 10 | Where user files go (internal / public folder, name) | `filesDir/saved/` + `Music/Stemz Recordings` |
| 11 | Permission to ship 3rd-party/partner code or models | confirmed |
| 12 | Version number | 1.0.0 |
| 13 | Distribution: plain `.aar` files, or a Maven repo (see Phase 10) | plain `.aar` files |
| 14 | Sample/test app: separate project by a tester, or in-repo | separate project by an independent tester |
| 15 | Which branch the work lives on | `StemzAppBranch` |

Record the answers in a decisions file (we keep them in Claude memory + the module docs) so no
later session re-asks.

### Phase 2 — Create the library modules

`settings.gradle.kts`: `include(":<sdk>-core")`, `include(":<sdk>-ui-kit")`.

**Core `build.gradle.kts` template** (from `taal-stemz-core/build.gradle.kts`):
```kotlin
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.yourcompany.yoursdk"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        aarMetadata { minCompileSdk = 34 }          // tells clients the compileSdk they need
        consumerProguardFiles("consumer-rules.pro") // rules applied inside the CLIENT's app
        buildConfigField("String", "SDK_VERSION", "\"1.0.0\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true                  // obfuscated release AAR
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"                // rules for building THIS library
            )
        }
    }
    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // Only if you ship model/asset files that must be read uncompressed:
    // androidResources { noCompress += "onnx" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    // `api` ONLY for libraries whose types appear in your public API; everything else `implementation`.
    // api("com.example:lib-in-public-api:x.y.z")
    testImplementation("junit:junit:4.13.2")
}
```

**UI kit additions** (from `taal-stemz-ui-kit/build.gradle.kts`):
```kotlin
android {
    namespace = "com.yourcompany.yoursdk.uikit"
    buildFeatures { viewBinding = true }
    resourcePrefix = "ysdk_"   // every layout/drawable/string/color/style name starts with this
}
dependencies {
    api(project(":<sdk>-core"))   // ui-kit exposes core to its users
    // AndroidX UI libs as `implementation`; a chart lib as `api` only if a public View exposes it
}
```

Rules for moving code in:
- **Copy** files, change the package, keep the app untouched.
- Keep a "where every file came from" table (source path → SDK path → what changed). It is the
  single most useful thing for future maintenance (see `SUPERMASTER_TAAL_STEMZ_CORE.md` §2).
- Rename every UI resource with the prefix (layouts, drawables, colors, strings, styles,
  navigation, xml). ViewBinding class names change accordingly. Do **not** look resources up by
  name with `getIdentifier()` — it breaks with the prefix and with client resource shrinking; use
  explicit `R.drawable.x` lists.
- Remove app-only couplings (app DB, app singletons, feature flags) — replace them with config
  passed in by the client.
- Shrink big assets (we cut a 6.7 MB PNG to a 322 KB WebP with the same pixels).

### Phase 3 — Design the public API

The public API is the contract; everything else is allowed to change.

**Core**
- A small number of facade classes (we have `TaalRecorder`, `TaalPlayer`) with clear setters,
  `start()/stop()/reset()/release()`, and a **state enum**.
- **Listener interfaces** with optional default-empty methods; document **which thread** each
  callback runs on (our `onProgressUpdate` runs on the SDK's audio thread — the client must hop
  to main).
- **Typed exceptions** for every client-facing failure (`TaalDisconnectedException`,
  `InvalidFileNameException`, …); `IllegalStateException`/`IllegalArgumentException` for misuse.
  Document every one.
- Clamp numeric inputs to documented ranges; document what's silently ignored.
- Constants for defaults and limits (`DEFAULT_RECORDING_TIME_SECONDS = 15`).
- Expose the maths/helpers a client needs to build their own UI (we exposed `PcgTimeScale`,
  `PcgAmplitudeScale`, display filters, WAV decoder, BPM) — "core must be enough to rebuild the
  UI kit" is a good bar.
- Long-running work: `suspend` functions that switch dispatcher internally; `Closeable` for
  native resources (`TaalCardiacSegmentation(context).use { }`).
- Result types as sealed classes (`SegmentationOutcome.Ok / TooWeak / NoHeartSounds / Unavailable`).

**UI kit**
- One entry `Activity` per entry point, each with
  `companion object { fun getIntent(context, opt1 = default, …): Intent }`.
- All options travel as intent extras in one internal config object that every screen reads.
- A documented result contract (`RESULT_OK` + `RESULT_FILE_PATH`, else `RESULT_CANCELED`).
- Activities, permissions, `uses-feature`, and the FileProvider are declared **in the library
  manifest** (merged automatically); activities `exported="false"`.
- **Own FileProvider authority** (`${applicationId}.<sdk>.fileprovider`) + a public helper
  returning it, so it never clashes with the client's provider.
- A small public object (`TaalStemzUiKit`) with `VERSION` and useful helpers.
- Make reusable custom Views public (graph views, charts) so clients can mix kit and own screens.
- Colors in one `values/<prefix>colors.xml` = the documented override points.

### Phase 4 — R8 / obfuscation (the part that bit us most)

Two different rule files per module:

| File | Used when | Purpose |
|---|---|---|
| `proguard-rules.pro` | building **your** release AAR | what to keep/rename inside the SDK |
| `consumer-rules.pro` | building the **client's** minified app | rules shipped inside the AAR so the client needs zero extra rules |

Checklist for `proguard-rules.pro`:
```proguard
-dontusemixedcaseclassnames                     # a/A class names collide on Windows
-repackageclasses 'com.yourcompany.o.core'      # UNIQUE per SDK (o.core, o.uikit) — fixes "Duplicate class a.a"
-keep class kotlin.Metadata { *; }              # Kotlin callers see default args, nullability, extensions
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keepattributes SourceFile,LineNumberTable      # readable crash stack traces
-renamesourcefileattribute SourceFile
-dontwarn java.lang.invoke.StringConcatFactory  # Java 17 string concat

# Public API (everything else gets renamed). Negations exclude internals you want hidden:
-keep class !com.yourcompany.yoursdk.internal.**,com.yourcompany.yoursdk.** { public protected *; }
-keep enum com.yourcompany.yoursdk.** { *; }

# UI kit: nav graphs instantiate Fragments/ViewModels by class name -> keep names + no-arg ctor
-keepnames class com.yourcompany.yoursdk.uikit.** extends androidx.fragment.app.Fragment
-keep class com.yourcompany.yoursdk.uikit.** extends androidx.fragment.app.Fragment { <init>(); }
-keep class com.yourcompany.yoursdk.uikit.** extends androidx.lifecycle.ViewModel { <init>(); }

# Native/reflection libs used by the SDK
# -keep class ai.onnxruntime.** { *; }

# Strip debug logs from the shipped AAR
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
```

Gotchas we hit:
- **Core consumer rules must exclude the ui-kit package.** A wildcard like
  `com.yourcompany.yoursdk.**` also matches `…yoursdk.uikit.**`, and silently kept every UI-kit
  class un-obfuscated. Fix: `!com.yourcompany.yoursdk.uikit.**,com.yourcompany.yoursdk.**`.
- **Verify, don't trust:** after `assembleRelease`, unzip the AAR's `classes.jar` and list the
  classes — public API names visible, internals renamed into your `o.*` package.

### Phase 5 — Tests + release AARs

- Move the JVM unit tests for every copied class into the SDK modules; add tests for new
  defaults/presets/constants. Run `./gradlew :<sdk>-core:testDebugUnitTest :<sdk>-ui-kit:testDebugUnitTest`.
- If you ship native code (e.g. ONNX), note that only a device run proves it loads.
- Build: `./gradlew :<sdk>-core:assembleRelease :<sdk>-ui-kit:assembleRelease`.
- Rename outputs to the agreed file names (`<sdk>-core.aar`, not `…-release.aar`).

### Phase 6 — Throwaway consumer build (catches what tests can't)

**A plain `.aar` file carries no dependency list.** `api(...)` dependencies only flow through when
the module is consumed as a Gradle project or from a Maven repo with a POM. So:

1. Create a brand-new project **outside** the repo (scratch folder).
2. Put only the two release AARs in `app/libs/`, write `build.gradle.kts` exactly as the guide
   will tell the client: `implementation(files("libs/x.aar"))` + **every** Maven dependency the
   SDKs use + any extra repos (JitPack for MPAndroidChart).
3. Paste the guide's code files, build **debug and minified release**, and fix anything that
   fails in the SDK or the guide.

This step found "Duplicate class a.a" for us before any client saw it.

### Phase 7 — Write the test guide

Model: `docs/stemz-sdk/STEMZ_SDK_TEST_GUIDE.md`. Structure:

0. **Ground rules** (keep verbatim in spirit): don't open/unzip/decompile the AARs; use only
   what the guide gives; don't change versions; on any gap **STOP and ask** with step number +
   exact error; paste files exactly.
1. What you need — Android Studio, **JDK with an upper bound** (e.g. "17 or 21, not 22+"),
   phone/API level, hardware, the AAR files.
2. Create the project — exact template, name, package, minSdk, Kotlin DSL.
   **Name every template file to delete** (new Android Studio templates add
   `gradle/gradle-daemon-jvm.properties` pinned to JDK 25, `app/src/main/keepRules/`, template
   test folders).
3. Add the AARs to `app/libs/` (exact file names).
4. Gradle files — whole-file contents of `settings.gradle.kts`, root `build.gradle.kts`,
   `gradle.properties`, `gradle-wrapper.properties`, `app/build.gradle.kts` (with a "why each
   block is there" list), `proguard-rules.pro`; then how to pick the Gradle JDK and sync.
5. App files — whole-file contents, verbatim from the tested project. A test app with
   **three buttons**:
   1. Open the UI kit.
   2. Core only — a simple screen of your own (proves the core API alone).
   3. Core only — a full re-creation of the UI kit's main screens (proves core is complete).
   End with the final file list.
6. Build and install.
7. Test checklists per button (numbered checks + Pass column).
8. FAQ — grows with every test round.
9. What to send back.

Generate code blocks **from the tested files** (script it), then rebuild the app from the guide's
code blocks alone and diff — we did this: 36 files, 0 diffs.

### Phase 8 — Independent device test (the loop)

Give the hand-off folder (AARs + test guide) to someone who has **not** seen the SDK source.
Every STOP they hit = a gap in the SDK or guide → fix → rebuild AARs → update guide → retest.
Our real findings from this loop: missing deps (1st gen), JDK 25 template incompatibility,
crackle from `AudioTrack.WRITE_NON_BLOCKING` in a demo screen, client wanting
hear-while-recording and analysis UI on core-only screens.

### Phase 9 — Official client integration guide

Only after Phase 8 passes. Model: `docs/stemz-sdk/OFFICIAL_GUIDE_PROMPT.md`.
- **Content source:** the tested test guide (only source of truth for code).
- **Format source:** a previous official guide (cover, header/footer, version history, TOC,
  numbered sections, "Public Methods" tables `Method | Valid States | Description`, exceptions
  table, best practices, troubleshooting, appendix with full files).
- A **Facts Sheet** verified against the SDK source (every class, method, default, range,
  exception, file path) — anything not in it or the test guide is written as `[TO CONFIRM: …]`.
- Rename test-project names to neutral ones (`com.yourcompany.yourapp`), change nothing else.
- Drop test-only material (ground rules, checklists, "what to send back").
- Output `.md` + `.docx` + `.pdf` with identical content.

### Phase 10 — Hand-off, docs, versioning

- Hand-off folder (git-ignored AARs):
  ```
  dist/<sdk>-<version>/
  ├── <sdk>-core.aar
  ├── <sdk>-ui-kit.aar
  └── <SDK>_TEST_GUIDE.md   (or the official guide PDF)
  ```
- Per-module reference doc (`docs/master/SUPERMASTER_<MODULE>.md` style): overview table,
  where-every-file-came-from, public API, what's obfuscated, build/R8 config, tests, known
  issues, **changelog**.
- Versioning: one version for both AARs; bump `SDK_VERSION`/`VERSION` constants, the guide's
  version history, and the folder name together. Semantic: patch = fix, minor = new API, major =
  breaking API.
- **Optional upgrade over plain AARs:** publish with `maven-publish` to a private Maven repo
  (GitHub Packages, a file-based repo, Nexus). Then the POM carries the dependency list and the
  client writes one line per SDK instead of ~15 dependency lines. Neither generation in this repo
  does this yet; it's a decision for the owner (Phase 1 #13).

---

## Part C — "Perfect SDK" final checklist

- [ ] Original app still builds and runs unchanged
- [ ] Core has zero Activity/Fragment/layout code; UI kit depends on core via `api`
- [ ] Public API: facades, state enum, listeners with documented threads, typed exceptions, clamped/documented inputs, version constant
- [ ] UI kit: `getIntent(...)` with defaults, result contract, manifest-merged activities (`exported=false`), own FileProvider authority, `resourcePrefix`
- [ ] `api` only where types leak into the public API
- [ ] Release R8: public API kept, internals renamed, unique `-repackageclasses` per SDK, `-dontusemixedcaseclassnames`, `kotlin.Metadata` kept, logs stripped
- [ ] `consumer-rules.pro` shipped; client needs no extra rules; core wildcard excludes ui-kit package
- [ ] `classes.jar` inspected after build
- [ ] Unit tests green
- [ ] Throwaway consumer project builds debug + minified release from AARs only
- [ ] Test guide: ground rules, JDK upper bound, template files to delete, every dependency, whole files verbatim, 3-button app, checklists, FAQ
- [ ] Guide code regenerated from tested files and re-diffed
- [ ] Independent tester passed on a real device
- [ ] Official guide written from test guide + facts sheet, no invented API
- [ ] Hand-off folder, per-module doc + changelog, version bumped everywhere

---

## Part D — Reference files in this repo

| File | Use it as |
|---|---|
| `taal-stemz-core/build.gradle.kts`, `proguard-rules.pro`, `consumer-rules.pro` | template for a core module |
| `taal-stemz-ui-kit/build.gradle.kts`, `proguard-rules.pro`, `consumer-rules.pro`, `src/main/AndroidManifest.xml` | template for a ui-kit module |
| `docs/master/SUPERMASTER_TAAL_STEMZ_CORE.md`, `…_UI_KIT.md` | template for per-module docs |
| `docs/stemz-sdk/STEMZ_SDK_TEST_GUIDE.md` | template for the test guide |
| `docs/stemz-sdk/OFFICIAL_GUIDE_PROMPT.md` | template for producing the official guide |
| `TAAL_SDK_Integration_Guide_v2.0.0_July_Update.pdf` | format reference for the official guide |
| `dist/taal-stemz-sdk-1.0.0/` | example hand-off folder |
