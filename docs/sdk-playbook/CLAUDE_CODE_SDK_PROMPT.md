# Prompt for Claude Code — "Turn this Android project into core + ui-kit SDKs"

**How to use:**
1. Copy `ANDROID_SDK_PLAYBOOK.md` into the other project at `docs/sdk/ANDROID_SDK_PLAYBOOK.md`.
2. Open Claude Code in that project's root folder.
3. Paste everything below the line. Fill in the `<…>` placeholders first (or leave them —
   Claude will ask).

---

I want to build client SDKs (AAR files) from this Android project, the same way we did it in
another project: a **core** SDK (engine, no screens) and a **ui-kit** SDK (ready-made screens on
top of the core), plus a test guide that lets an outside developer integrate them using only the
AAR files and the guide.

The full method is in `docs/sdk/ANDROID_SDK_PLAYBOOK.md`. **Read it completely before doing
anything else** and follow its phases in order. Part A of it describes the *other* project — use
it only as an example; every fact about *this* project must come from this project's code.

My starting info (anything marked `<…>` is not decided yet — ask me):
- SDK names: `<name>-core.aar`, `<name>-ui-kit.aar`
- Root package: `<com.company.sdkname>`
- Version: `<1.0.0>`
- Branch to work on: `<create a new branch, e.g. sdk/v1>`

## How to work

**Phase 0 — Audit (read-only, no changes).** Read the whole project: every Gradle file, the
manifest(s), every source file, resources, assets, native libs. Then give me:
1. Build facts: AGP, Kotlin, Gradle, JDK, compile/min/target SDK, Java target, modules.
2. A feature list, each with the files that implement it.
3. A table of every source file → proposed layer: **core** / **ui-kit** / **app-only (not
   shipped)**, with one line why. Flag files that mix layers and say how you'd split them.
4. Every dependency (exact Maven coordinate + version), native libs, large assets, permissions,
   manifest components, FileProviders, any 3rd-party code or models.
5. Dead code / unreachable screens you found.
6. Risks (reflection, `getIdentifier()`, singletons tied to the app, DB coupling, hardcoded
   package names, etc.).

Then **STOP** and wait for me.

**Phase 1 — Decisions.** Ask me the decision list from Playbook Phase 1 **one question at a
time**, each with your recommendation and the trade-off. Don't start building until all are
answered. Write the answers into `docs/sdk/SDK_DECISIONS.md`.

**Phases 2–6 — Build.** Follow the playbook exactly:
- New library modules `:<name>-core` and `:<name>-ui-kit`, built from **copies** of the app's code.
  **Do not change the existing app module** unless I ask.
- Keep a "where every file came from" table as you go.
- Public API per Playbook Phase 3; R8 per Phase 4 (unique `-repackageclasses` per SDK,
  `-dontusemixedcaseclassnames`, keep `kotlin.Metadata`, consumer rules, core wildcard
  excluding the ui-kit package, strip debug logs); `resourcePrefix` on the ui-kit.
- Copy/write unit tests; run them; build both release AARs; list `classes.jar` to prove the
  public API is readable and internals are renamed.
- Build a **throwaway consumer project in a scratch folder outside the repo** using only the two
  release AARs + Maven dependencies, debug **and** minified release. Fix every failure in the SDK
  (not by adding workarounds to the consumer).
- After each phase, give me a short status: what was done, what was verified (with the command
  and result), what's open.

**Phase 7 — Test guide.** Write `docs/sdk/<NAME>_SDK_TEST_GUIDE.md` following Playbook Phase 7:
ground rules (no opening/decompiling the AARs, use only the guide, don't change versions,
STOP and ask on any gap with the exact error), exact toolchain with a JDK upper bound, template
files to delete, every Gradle file in full, every app file in full, a 3-button test app (UI kit /
simple core screen / full core re-creation of the UI kit's main screens), checklists, FAQ, what
to send back. **Generate all code blocks from the tested consumer-project files with a script —
never retype code** — then rebuild the app from the guide's code blocks alone and show me a
0-diff result.

**Phase 10 — Hand-off + docs.** Put the renamed AARs + test guide in `dist/<name>-sdk-<version>/`
(make sure `*.aar` is git-ignored). Write one reference doc per SDK module
(`docs/sdk/<MODULE>_REFERENCE.md`: overview table, where-every-file-came-from, public API, what is
obfuscated, build/R8 config, tests, known issues, changelog). Phases 8–9 (device test by an
outside person, official guide) happen after I come back with test results.

## Rules
1. Never invent facts about this project. If you didn't verify something in the code, say so.
2. Ask me before any product decision, before deleting anything, and before committing. Don't push.
3. Cite `file:line` for claims in the docs.
4. If a decision turns out impossible (e.g. an `.aar` file can't carry its dependencies), explain
   the constraint and the options; don't silently deviate.
5. Keep my existing app building and working the whole time.

Start with Phase 0 now.
