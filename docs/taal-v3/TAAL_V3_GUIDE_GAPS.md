# TAAL SDK 3.0.0 guide gaps (found while testing in testingtaalv3sdk)

Fixed in dist/taal-sdk-3.0.0/TAAL_SDK_Integration_Guide_v3.0.0 (.md/.docx/.pdf), which continues the
July 2.0.0 guide (same layout, version history kept).

| # | Found | Problem | Fix | Status |
|---|---|---|---|---|
| 1 | Pre-known | New Android Studio template (Gradle 9 / JDK 25) | Tester built fine with the current template (compileSdk 37); no guide change needed | Closed |
| 2 | Tester gap 1 | ConnectionStatus type/import not given | Guide 11.1: `SurrUtils.ConnectionStatus` table, Kotlin + Java (`SurrUtils.INSTANCE`) | Fixed |
| 3 | Tester gap 2 | Connection code had no imports | Guide 11.1/11.2: full imports and a complete Activity example | Fixed |
| 4 | Tester gap 3 | Who asks for mic/USB permission | Guide 8 step 4 (auto-merged manifest) and step 5 (runtime permissions table) | Fixed |
| 5 | Tester gap 4 | Java `Companion.getIntent` vs `getIntent` | Guide 12.3 table + 13.1 note | Fixed |
| 6 | Tester STUCK | Screens under status/nav bar with targetSdk 35+ on Android 15/16 | SDK fix: TaalHostActivity applies system bar / cutout / IME insets. Verified on SM-A065F, target 34 and 36. Guide 8 step 6 | Fixed (SDK) |
| 7 | July guide review | `suk_` styling colours never existed in 2.0.0 | Guide 3.3 and 20: styling not supported, old list had no effect | Fixed |
| 8 | July guide review | July said Custom cannot be pre-selected | Guide 3.3: `"CUSTOM"` accepted in 3.0.0 | Fixed |

## Round 2 (tester bug report, 24 Dec 2026)

| # | Problem | Cause | Fix | Verified on SM-A065F (target 36) |
|---|---|---|---|---|
| 9 | Crash: Analyze > Full Screen > Back > Back | Rotation recreates the activity; nav graph was only set on first create, so NavController had no graph | `TaalHostActivity` sets the graph on every create (back stack restored) | Yes, no crash, lands on Saved Recordings |
| 10 | No RESULT_FILE_PATH after that | Activity result is lost on recreation | Saved path kept in saved state and re-applied | Not on device (needs a recording) |
| 11 | Full-screen X did nothing | Same as 9 (navigateUp with no graph) | Same fix | Yes |
| 12 | Report re-analysed after full screen | Result not reused | Reuse ViewModel result for the same raw file | Yes, instant |
| 13 | `filters` option lost after Saved Recordings > Back | `filterButtons` was `by lazy`, kept the destroyed view's buttons | Getter | Yes, Heart + Lungs, Lungs selected |
| 14 | Device icon dark while connected | Icon trusted any USB attach/detach event | Icon reads real state (`isTaalDeviceConnected`) | Not reproduced by me |
| 15 | "Stop Recording" while playing | Wrong string | "Stop Playing" | Build only |
| 16 | White strip in landscape full screen (from the edge-to-edge fix) | Cut-out padded with white background | No padding when bars are hidden | Yes |
| 17 | Live BPM jumps | Algorithm | Not changed | Open |
| 18 | Placement image typos ("3hrd", "stermal") | Text inside the picture | Needs new image | Open |
| 19 | Guide: targetSdk 37, ActivityResultContracts import, pre-amp locked while recording, Custom slider 0-24,000 start 20-10,000, playback slider 5 dB | Missing in guide | Guide sections 3.1, 6, 8, 12, 13, 15 | Fixed |

## Round 3 (retest report, 24 Dec 2026)

| # | Item | Decision / fix | Status |
|---|---|---|---|
| 20 | Selected filter reset to preFilter after Save/Saved Recordings + Back | Recorder keeps the last-used filter (and Custom range) while open | Fixed, device check pending |
| 21 | Pre-amp reset to preAmplification after Back and after background | Recorder keeps the last-used pre-amp while open | Fixed, device check pending |
| 22 | Guide Version History said targetSdk 35 and 36 | Now 35 to 37 | Fixed |
| 23 | Unplug while recording discards the partial recording | Kept (user decision), now in guide 12.5 | Documented |
| 24 | Delete keeps the Music/Taal Saved Audios copy | Kept (user decision), now in guide 14 | Documented |
| 25 | Live BPM jumps, Pregnancy BPM max 150 | No change (user decision) | Won't fix |
| 26 | Heart placement image typos | User will replace the image | User |
| 27 | Custom Low Cut 0 Hz was not refused (typed value silently became 1 Hz) | Store typed values; check refuses 0 Hz and > 24,000 Hz. Guide 12.7 | Fixed, verified on device (0, 500/100, 30000, blank) |
| 20, 21 | Last-used filter and pre-amp | Verified on device: Saved+Back, real Save+Back, background+return | Verified |

## Round 4 (clean rebuild report, 24 Dec 2026)

| # | Item | Action | Status |
|---|---|---|---|
| 28 | TaalPlayerActivity: Back after the report looped Saved Recordings/report | Plain Back when Saved Recordings is not on the stack | Fixed, verified on device |
| 29 | TaalPlayerActivity: on-screen back arrow did nothing (found while retesting) | Close the player when it is the first screen | Fixed, verified on device |
| 30 | Average systolic interval longer than one beat on noisy recordings | No change (user decision) | Won't fix |
| 31 | Live BPM jumps | No change (user decision, same as 25) | Won't fix |
| 32 | targetSdk 34: black navigation bar with dark buttons on TAAL screens | White navigation bar on Android 8.1+ | Fixed, verified on device and by the tester |
| 33 | Guide 8.5: microphone refused; 12.4: returned file may be deleted later | Added to guide | Documented |
| 34 | Guide: icon colour, Back blocked while recording, Back after report | Not added (user decision) | Open |

Round 4 retest by the guide-only tester: 11 of 11 passed (targetSdk 36 and 34), no STUCK, no new problems.
