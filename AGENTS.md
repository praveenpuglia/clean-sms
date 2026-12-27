# CLAUDE.md - Clean SMS Project Guide

## Project Overview

Clean SMS is a privacy-focused Android SMS messaging client written in Kotlin. It provides intelligent message categorization using TRAI headers (Indian SMS standard), OTP management, and spam detection with a modern Material Design 3 UI.

**Current Version**: 2.0.1
**Min SDK**: 33 (Android 13) | **Target SDK**: 36 (Android 16) | **Compile SDK**: 37

## Tech Stack

- **Language**: Kotlin 2.4.21 (AGP built-in Kotlin)
- **Build System**: Gradle 9.8.1 with Kotlin DSL (AGP 9.4.1, JDK 21 toolchain)
- **UI**: Jetpack Compose with Material Design 3 and dynamic colors (Material You); XML is retained only for notification `RemoteViews`
- **Architecture**: Standard Android with Activities, Receivers, and Services
- **Key Dependencies**: libphonenumber (phone parsing), AndroidX, Material Components

## Project Structure

```
app/src/main/java/com/praveenpuglia/cleansms/
├── MainActivity.kt              # Inbox host: onboarding, permissions, navigation
├── InboxViewModel.kt            # Inbox state + SMS provider work (survives rotation)
├── AppSettings.kt               # User preferences (SharedPreferences)
├── Trash.kt / TrashActivity.kt # Deleted messages, kept 30 days in a local database (never backed up)
├── SenderRules.kt / BlockedActivity.kt # Pin, mute, block: whole business while grouped, exact sender ID otherwise
├── MarkedUnread.kt             # Messages marked unread by hand: shown unread, but not counted as new
├── SenderGroups.kt             # One conversation per business and category (display only; Settings > Inbox)
├── SmsSender.kt                 # Single send path (multipart + Sent box record)
├── ContactDirectory.kt          # Contact matching/index for SMS addresses
├── SimSlots.kt                  # SIM list and subscription → slot mapping
├── SenderBrands.kt              # Bundled brand logos for DLT sender headers
├── ThreadDetailActivity.kt      # Conversation view
├── NewMessageActivity.kt        # New message creation
├── SettingsActivity.kt          # App settings: a list of sections, each opening its own screen (SettingsSection)
├── ui/                           # Compose screens, shared UI, and theme
├── CategoryClassifier.kt        # Message categorization engine (TRAI headers)
├── SmsDeliverReceiver.kt        # Incoming SMS handling & notifications
├── Message.kt / ThreadItem.kt   # Data models
└── DebugSettings.kt             # Debug-only Compose settings content
```

## Development Workflow

### Prerequisites
- Android device connected via USB with developer mode enabled
- ADB configured and device visible (`adb devices` shows your device)

### Build & Install Commands

Debug builds install as `com.praveenpuglia.cleansms.debug` ("Clean SMS Debug", icon with an Android badge), next to the Play Store app, so a phone never has to give up the stable version for testing. Use the `.debug` package in adb commands for debug builds.

```bash
# Install debug APK on connected device (primary workflow command)
./gradlew installDebug

# Build debug APK without installing
./gradlew assembleDebug

# Build release APK (signed)
./gradlew assembleRelease

# Build App Bundle for Play Store
./gradlew bundleRelease

# Clean build
./gradlew clean

# Run unit tests
./gradlew test

# Run instrumented tests (requires connected device)
./gradlew connectedAndroidTest
```

### Auto-Install After Changes

After making code changes, run this to automatically build and install on connected phone:
```bash
./gradlew installDebug
```

For faster iteration, you can also use:
```bash
# Quick reinstall (skips some checks)
./gradlew installDebug --offline
```

### Live Reload / Hot Reload

Native Android doesn't support true hot reload like Flutter. Options for faster iteration:

1. **Apply Changes** (Android Studio): Use `Ctrl+Alt+F10` to apply code changes without full reinstall (works for method body changes)

2. **Apply Code Changes** (Android Studio): Use `Ctrl+F10` for structural changes

3. **Automatic rebuild on file save**: Use file watcher with gradle:
   ```bash
   # Watch and rebuild (in a separate terminal)
   ./gradlew assembleDebug --continuous
   # Then manually install when ready
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

### Quick ADB Commands

```bash
# Check connected devices
adb devices

# Install APK directly
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Uninstall app
adb uninstall com.praveenpuglia.cleansms.debug

# View logs from app
adb logcat | grep -i cleansms

# Launch app after install
adb shell am start -n com.praveenpuglia.cleansms.debug/com.praveenpuglia.cleansms.MainActivity

# Full workflow: build, install, and launch
./gradlew installDebug && adb shell am start -n com.praveenpuglia.cleansms.debug/com.praveenpuglia.cleansms.MainActivity
```

### Seeding test messages (debug builds only)

[DebugSeedReceiver](app/src/debug/java/com/praveenpuglia/cleansms/DebugSeedReceiver.kt) populates the inbox with curated messages covering every TRAI category, all 4 OTP detection strategies, OTP false-positive guards (PNRs, order numbers, monetary-only), Airtel-SPAM-prefixed spam, and a mix of read/unread. Useful for UI testing on a fresh emulator.

One-time setup on a new device:
```bash
./gradlew installDebug
# Grant the SMS role so the app has WRITE_SMS (required to insert into the SMS provider)
adb shell cmd role add-role-holder android.app.role.SMS com.praveenpuglia.cleansms.debug 0
```

Seed or re-seed (clears its own prior rows, leaves real messages alone):
```bash
adb shell am broadcast -p com.praveenpuglia.cleansms.debug -a com.praveenpuglia.cleansms.DEBUG_SEED
```

For performance testing, generate up to 5,000 messages across 500 threads. Keep the app open until the completion toast appears:
```bash
adb shell am broadcast -p com.praveenpuglia.cleansms.debug -a com.praveenpuglia.cleansms.DEBUG_SEED --ei count 5000
```

Seeded rows are tagged via `service_center=CLEAN_SMS_DEBUG_SEED`. The receiver only exists in the `debug` source set, so release builds are unaffected.

## Project Principles

Enduring rules that govern all changes. PR descriptions should call out any deviations.

### Material Design 3 & Theming
- Use Material 3 Compose components. Keep composables stateless where practical: Activities own Android framework work and pass display state plus callbacks.
- Typography follows the M3 type scale (Title Medium 16sp for primary text, Body Medium 14sp for metadata, Body Small 12sp for timestamps, Label Small 11sp for badges).
- Icons: 24dp standard, 16dp only for inline metadata. **All icons/drawables must be theme-aware** — tint with the appropriate `MaterialTheme.colorScheme` role, never hardcoded colors.
- Use `MaterialTheme.colorScheme` semantic roles rather than inline color literals.
- Dynamic color (Material You) everywhere (minSdk 33 always supports it). Dark theme must reach parity.
- Use M3 shape tokens; avoid arbitrary corner radii. Elevation only where semantically meaningful.
- `notification_otp.xml` is the sole screen-layout exception because Android custom notifications require `RemoteViews`.

### UX & Interaction
- **No brand logos in notifications**: logos appear only inside the app. A wrong or look-alike logo on an OTP notification could make someone trust and share the code; plain text makes them read the sender.
- **No implicit navigation side-effects**: sending a message does NOT auto-open the thread view. User stays in context.
- OTP detection must be high precision — avoid aggressive heuristics that yield false positives. Filter monetary amounts.
- Every send action gives immediate feedback (toast/snackbar) and reflects message state visually where possible.
- Compose flow: supports multiple recipients; backspace on empty input removes last chip; raw numbers not in contacts are treated as valid recipients.
- Accessibility: 48dp minimum touch targets, content descriptions on all icon-only buttons (Back, Send, FAB, Delete), TalkBack support, chips/text fields handle large font scaling.

### Architecture & Performance
- Separation of concerns: Activities own navigation, permissions and onboarding; `InboxViewModel` owns inbox state and provider work; composables render state and emit callbacks. Shared provider logic lives in small helpers (`SmsSender`, `ContactDirectory`, `SimSlots`), not per-screen copies.
- Screens refresh from `ContentObserver`s while visible; never reach into another Activity's instance.
- Defensive queries: always null/empty-check cursor columns; close cursors with `use { }` blocks.
- OTP detection and thread enrichment run off the UI thread (coroutines / structured concurrency — no ad hoc thread spawning).
- Lazy/incremental loading for contacts and large lists; debounce/batch on-device queries.
- Compose lists use `LazyColumn`/`LazyRow` with stable keys; paged screens use Compose pagers with stable page state.

### Code Style
- Idiomatic Kotlin; data classes, extension functions sparingly, avoid long parameter lists.
- Catch specific exceptions — no broad `catch (Exception)` unless wrapping/annotating and rethrowing.
- Logging: structured tags, no PII (don't log full phone numbers, SMS bodies, or OTP values — use placeholders/shortened forms).
- Strings in `strings.xml` with placeholders; don't concatenate user data with static phrases.
- Always use [Conventional Commits](https://www.conventionalcommits.org/) for commit messages.

### Privacy & Permissions
- Read minimal data required — don't prefetch full SMS bodies where metadata suffices.
- No external network calls for SMS/content enrichment without explicit user opt-in. Never transmit messages or OTPs off-device.
- Runtime permissions requested only when needed; features requiring the Default SMS Role must degrade gracefully when not granted.

### Build & Release
- Use debug builds for iterative development (`./gradlew installDebug`). After install, auto-relaunch with `adb shell am start -n com.praveenpuglia.cleansms.debug/com.praveenpuglia.cleansms.MainActivity` to verify.
- Reserve release builds for final testing or production.
- Builds must be lint-clean (or suppression justified). Deprecated APIs (e.g. `SmsManager.getDefault()`) tracked for replacement.

## Key Architecture Patterns

### Message Categorization (`CategoryClassifier.kt`)
- Parses TRAI headers (format: `XY-HEADER-SFX`)
- Categories: PERSONAL, PROMOTIONAL, TRANSACTIONAL, SERVICE, GOVERNMENT, UNKNOWN
- Uses caching via `CategoryStorage` for performance

### OTP Extraction
- High-precision proximity-based detection
- Filters monetary amounts to avoid false positives
- Supports "is XXXX" pattern recognition

### Spam Detection (`SpamDetector.kt`)
- Detects Airtel SPAM prefix
- Extracts clean message body

## Testing

```bash
# Unit tests
./gradlew test

# Instrumented tests (on device)
./gradlew connectedAndroidTest

# Test with coverage
./gradlew testDebugUnitTest

# End-to-end smoke on an emulator (real modem SMS → receiver → provider → notification)
scripts/e2e-smoke.sh
```

### Signoff
Merging to `main` requires the statuses `signoff/unit` and `signoff/emulator` on the PR's head commit. GitHub Actions never run automatically, so post them one of two ways:
```bash
# On GitHub (no local emulator needed): PR Tests runs both and posts both statuses to the tested commit
gh workflow run pr-tests.yml -f ref=<branch>

# Locally (needs `gh extension install basecamp/gh-signoff`, a running emulator, a clean tree and a pushed HEAD)
scripts/signoff.sh            # both
scripts/signoff.sh unit       # unit tests + lint only
```

## Release Process

Releases are manual: **Actions → Release → Run workflow**, pick a version bump (`auto` reads Conventional Commits). The workflow bumps the version in `app/build.gradle.kts`, builds the signed APK + AAB, commits and tags `vX.Y.Z` on `main`, and publishes a GitHub Release. Nothing runs on push or tag.

Baseline profile: the Release workflow regenerates `app/src/release/generated/baselineProfiles` on an emulator from the journeys in `baselineprofile/` and commits it with the version bump (if that fails, the release ships the committed profile and the run summary says so). The emulator steps live in `.github/actions/baseline-profile`, shared with the manual **Baseline Profile** workflow, which runs them without releasing. Locally, `scripts/baseline-profile.sh` (emulator only; it installs the release package) does the same, and `--benchmark` compares cold start without and with the profile.

What's new: every PR with a user-visible change adds a short, plain-language point to `whats_new_next` in `app/src/main/res/values/strings.xml`. The Release workflow fails if it's empty, then `scripts/whats_new.py` renames it to the released version (the app's What's new opens it by default and dots the way there after an upgrade) and sends the same points to the Play Store's "What's new" (500 characters max) and the GitHub release.

See [RELEASE_GUIDE.md](RELEASE_GUIDE.md) for detailed instructions.

## Important Files

| File | Purpose |
|------|---------|
| `app/build.gradle.kts` | App-level build config, version management |
| `gradle/libs.versions.toml` | Dependency version catalog |
| `app/src/main/AndroidManifest.xml` | Permissions and component declarations |
| `keystore.properties` | Signing credentials (local only, not in git) |

## Permissions Used

- `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS` - Core SMS functionality
- `READ_CONTACTS` - Contact name/photo display
- `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` - MMS support
- `POST_NOTIFICATIONS` - Message notifications

## Common Tasks

### Adding a new message category
1. Add enum value in `MessageCategory.kt`
2. Update classification logic in `CategoryClassifier.kt`
3. Update UI in relevant adapters

### Adding an experimental feature
Add an entry to `ExperimentalFeature.kt` (Settings > Experimental lists every entry with a switch) and check `AppSettings.isFeatureEnabled` wherever the feature appears.

### Settings descriptions
At most two lines. Longer explanations go in `SettingsSwitchRow`'s `info`, shown behind a filled ?.

### Adding a sender logo
1. Find the brand's exact registered company name(s) in `data/dlt/jio-headers.csv` (case-sensitive; never match on header text, look-alikes exist).
2. Add the brand to `data/brands.json` with `owners` and either `play` (its own Play Store app, developer verified) or `domain`. If the owner sends for several brands (e.g. CAMS also runs MF Central), restrict with `headers`. If the brand isn't in Jio's list, copy its rows from Vi's public list into `data/dlt/extra-headers.csv`.
3. `scripts/dlt/fetch_logos.py <brand_id>`, then check the logo by eye: no app sub-brands, no NEW/OLD or festive variants, no State Emblem. Government bodies only when the logo has no State Emblem and no usage ban (not UIDAI/Aadhaar, RBI, Income Tax, Indian Railways). If the app icon is a sub-brand (common for banks), use the bank's mark from the [Indian Banks SVG Logos Figma file](https://www.figma.com/design/CCPeJdnX8tpsNpjsmvAfp1) ("Bank Logos (Small)") or a companieslogo.com icon/symbol SVG, scaled to ~70% on white so a circular avatar doesn't clip it, and record the source in `data/logo-sources.json`.
4. `scripts/dlt/build_brand_map.py` to regenerate `app/src/main/assets/sender_brands.tsv`.

### Modifying notification behavior
- Edit `SmsDeliverReceiver.kt` for incoming SMS notifications
- Edit `OtpCopyReceiver.kt` for OTP-related notifications

### Updating UI themes
- Compose theme: `ui/theme/CleanSmsTheme.kt`
- Activity/window theme: `res/values/themes.xml` and `res/values-night/themes.xml`
- Notification colors: `res/values/colors.xml`
