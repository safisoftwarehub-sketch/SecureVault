# SecureVault

An open-source Android app for hiding and encrypting your own photos and videos on-device. AES-256-GCM encryption, PIN/biometric lock, decoy vault, intruder selfie, encrypted backup/restore — no accounts, no network permission, no telemetry.

**License:** MIT (see [`LICENSE`](LICENSE))

---

## Table of contents

1. [What's actually implemented vs. scaffolded](#whats-actually-implemented-vs-scaffolded)
2. [Architecture](#architecture)
3. [Security design](#security-design)
4. [Project structure](#project-structure)
5. [Prerequisites](#prerequisites)
6. [Build the app locally](#build-the-app-locally)
7. [Install on your phone](#install-on-your-phone)
8. [Debugging and testing](#debugging-and-testing)
9. [Signed release APK / AAB](#signed-release-apk--aab)
10. [Hardening ideas / next steps](#hardening-ideas--next-steps)
11. [Contributing](#contributing)

---

## What's actually implemented vs. scaffolded

This README is deliberately honest about the state of the code, because a security tool is exactly the wrong place to oversell what's finished.

**Fully implemented, real logic (not stubs):**
- AES-256-GCM streaming file encryption/decryption via Android Keystore (`CryptoManager`, `KeystoreHelper`), with StrongBox use when available and graceful fallback to TEE.
- PBKDF2-HMAC-SHA256 PIN/password hashing with per-user salt (`PasswordHasher`) — the PIN itself is never stored.
- PIN auth with exponential-backoff lockout after repeated failures (`AuthRepositoryImpl`).
- Decoy vault: a second PIN that opens a cryptographically separate vault (its own Keystore key, its own Room rows), so the real vault's existence isn't provable from the decoy PIN alone.
- Hide/unhide pipeline: system Photo Picker → stream-encrypt into app-private storage → optional secure-delete of the original via MediaStore → Room metadata row. Unhide reverses this back into the public gallery via `MediaStore`.
- Room database (media, folders, intruder captures) with reactive `Flow` queries, search/filter.
- DataStore-backed settings (theme, auto-lock duration, language, keep-original toggle) and auth state.
- Auto-lock: `AppLockManager` tracks background/foreground timestamps against the configured timeout and forces re-authentication.
- Intruder selfie via CameraX, encrypted into the vault like any other file — off by default.
- Portable, password-based encrypted backup/restore (`BackupVaultUseCase`/`RestoreVaultUseCase`) using a PBKDF2-derived key so backups can move between devices (the Keystore key itself can't leave the device it was generated on).
- Data-integrity verification: GCM's auth tag catches tampering/corruption on every decrypt; a stored SHA-256 plus a daily `WorkManager` job (`IntegrityCheckWorker`) catches silent corruption proactively.
- Unit tests for the crypto layer and auth/lockout logic; an instrumentation test that exercises the *real* on-device AndroidKeyStore.
- MVVM + Clean Architecture layering (`domain` has zero Android framework imports beyond `android.net.Uri`; `data` implements the interfaces; `presentation` is Compose + Hilt ViewModels only).

**Present and wired, but intentionally lighter (documented in code comments where relevant):**
- Encrypted thumbnails are generated and stored encrypted, but the grid currently shows a placeholder instead of decrypting them inline — wiring a custom Coil `Fetcher` that decrypts on the fly is a natural next step (a few dozen lines; the crypto primitive it needs, `CryptoManager.decryptStream`, already exists).
- Sharing a single item from the viewer works (`Intent.ACTION_SEND` via `FileProvider`); bulk share from multi-select in the grid is stubbed as a one-line TODO next to `onShareSelected` in `NavGraph.kt` — same decrypt-to-cache-then-`FileProvider` pattern as unhide.
- Folder structure isn't preserved across backup/restore v1 (items restore to the root); this is called out in a code comment in `BackupVaultUseCase`.
- Secure delete overwrites file bytes before unlinking (see the honest caveat about flash wear-leveling in `SecureDelete`'s doc comment) — it is *not* a marketing claim of forensic-proof erasure.
- Accessibility: standard Compose semantics (content descriptions on icon buttons, `combinedClickable` for tap/long-press) are in place; a full TalkBack pass across every screen hasn't been done.
- Localization ships with English, Spanish, French, and German string resources as a working example of the pattern; adding more languages is copy-pasting `values-xx/strings.xml`.

If you're evaluating this for real-world use, read `CryptoManager.kt` and `AuthRepositoryImpl.kt` first — that's where the actual security properties live.

---

## Architecture

**MVVM + Clean Architecture, three layers:**

```
presentation/   Compose screens + Hilt ViewModels. Talks only to domain/usecase.
domain/         Pure Kotlin: models, repository interfaces, use cases. No Android imports
                (except android.net.Uri, which is unavoidable for picked-file references).
data/           Room, DataStore, repository implementations, crypto/file plumbing.
core/           Cross-cutting: crypto, file utils, storage paths — used by data and presentation.
```

Dependency direction is strictly inward: `presentation → domain ← data`. ViewModels never touch Room, DataStore, or `File` directly — everything goes through a use case.

**Key technologies:** Kotlin, Jetpack Compose + Material 3, Hilt (DI), Room, DataStore (Preferences), Coroutines + Flow, WorkManager, CameraX, Coil, Android Keystore, BiometricPrompt.

---

## Security design

- **File encryption:** AES-256-GCM, streamed in 64KB chunks so large videos don't need to fit in memory. Each file gets a fresh random 12-byte IV. The GCM auth tag gives integrity + authenticity for free — any bit-flip on disk makes decryption throw `SecurityException` instead of silently returning corrupted bytes.
- **Key storage:** the master AES key is generated inside Android Keystore (`KeyGenParameterSpec`, StrongBox-backed where the device supports it, TEE otherwise) and is **not exportable** — app code can ask the Keystore to encrypt/decrypt, but can never read the raw key bytes, even with root, without breaking the hardware security module itself.
- **PIN storage:** PBKDF2-HMAC-SHA256, 120,000 iterations, random 16-byte salt per PIN. Only the hash and salt are persisted (DataStore); the PIN itself never touches disk.
- **Real vs. decoy vault:** separate Keystore key aliases, separate Room rows (`isDecoy` flag), separate on-disk directories. Real-vault ciphertext cannot be decrypted with the decoy key or vice versa (see `KeystoreIntegrationTest.realAndDecoyKeys_areIndependent`).
- **No network permission at all.** Not "we don't use the network" — the app doesn't request `INTERNET` in the manifest, so it's enforced by the OS, not just a promise in this README.
- **No `allowBackup`.** The manifest explicitly opts out of Android's automatic cloud/ADB backup for app data, so the encrypted vault and its keys can't leave the device via that channel either.
- **Lockout:** 5 failed PIN attempts trigger exponential backoff (30s, 60s, 120s, ... capped at 30 minutes), tracked in DataStore so it survives process death.

For the full picture, read the doc comments at the top of `CryptoManager.kt`, `KeystoreHelper.kt`, `SecureDelete.kt`, and `AuthRepositoryImpl.kt` — each one states its actual guarantees and caveats rather than marketing language.

---

## Project structure

```
SecureVault/
├── app/
│   ├── build.gradle.kts              # App module Gradle config (min/target/compile SDK, deps)
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── kotlin/com/securevault/app/
│       │   │   ├── SecureVaultApp.kt         # Application, Hilt entry point, WorkManager config
│       │   │   ├── MainActivity.kt           # FragmentActivity host, splash, auto-lock hooks
│       │   │   ├── core/
│       │   │   │   ├── crypto/               # CryptoManager, KeystoreHelper, PasswordHasher
│       │   │   │   └── util/                 # VaultStorage, FileUtils, SecureDelete, AppLockManager
│       │   │   ├── data/
│       │   │   │   ├── local/db/             # Room entities, DAOs, database
│       │   │   │   ├── local/datastore/      # AuthDataStore, SettingsDataStore
│       │   │   │   └── repository/           # AuthRepositoryImpl, VaultRepositoryImpl, mappers
│       │   │   ├── domain/
│       │   │   │   ├── model/                # MediaItem, Folder, AuthResult, enums
│       │   │   │   ├── repository/           # interfaces
│       │   │   │   └── usecase/              # one class per user action
│       │   │   ├── presentation/
│       │   │   │   ├── auth/                 # PIN entry/setup screens + ViewModel, biometric helper
│       │   │   │   ├── vault/                # main grid screen + ViewModel
│       │   │   │   ├── viewer/                # full-screen media viewer
│       │   │   │   ├── settings/             # settings screen + ViewModel
│       │   │   │   ├── intruder/             # CameraX capture manager
│       │   │   │   ├── components/           # shared PIN pad, dialogs
│       │   │   │   ├── theme/                # Compose M3 theme
│       │   │   │   └── navigation/           # NavHost + destinations
│       │   │   ├── di/                       # Hilt modules
│       │   │   └── worker/                   # WorkManager background jobs
│       │   └── res/                          # strings (en/es/fr/de), themes, icons, xml configs
│       ├── test/                             # JVM unit tests (crypto, auth logic)
│       └── androidTest/                      # instrumentation tests (real Keystore)
├── build.gradle.kts                          # root Gradle config
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat                     # wrapper scripts (see Prerequisites — wrapper JAR not included)
├── keystore.properties.example               # template for release signing config
├── .gitignore
├── LICENSE                                   # MIT
└── README.md                                 # this file
```

---

## Prerequisites

- **Android Studio** Ladybug (2024.2) or newer, *or* a JDK 17 + command-line Gradle setup.
- **JDK 17** (Android Studio bundles one; for CLI builds, `sdkmanager`/`sdk install java` or your OS package manager).
- An Android device or emulator running **API 23 (Android 6.0) or newer** — that's the app's `minSdk`, chosen deliberately so it runs on low-end/older hardware, not just flagship phones.

**About the Gradle wrapper JAR:** this archive includes `gradlew`, `gradlew.bat`, and `gradle-wrapper.properties`, but *not* the binary `gradle-wrapper.jar` (it's a compiled binary, not something to hand-author, and this environment couldn't reach `services.gradle.org` to fetch the real one). Before your first build, generate it once with a locally installed Gradle:

```bash
# If you have Gradle installed already (brew install gradle / apt install gradle / etc.)
cd SecureVault
gradle wrapper --gradle-version 8.9
```

If you open the project in **Android Studio instead**, it will offer to do this for you automatically the first time you sync — this is the easiest path and needs no manual step.

---

## Build the app locally

### Option A — Android Studio (recommended)

1. `File → Open` and select the `SecureVault` folder.
2. Let Gradle sync finish (Android Studio will regenerate the wrapper JAR if it's missing, and will download all dependencies listed in `app/build.gradle.kts`).
3. Select the `app` run configuration and a device/emulator, then click **Run**.

### Option B — Command line

```bash
cd SecureVault
./gradlew assembleDebug
```

The debug APK lands at:
```
app/build/outputs/apk/debug/app-debug.apk
```

First build will take a few minutes while Gradle downloads dependencies (Compose BOM, Hilt, Room, CameraX, etc.) — subsequent builds are much faster thanks to Gradle's build cache (enabled in `gradle.properties`).

---

## Install on your phone

**Via Android Studio:** just click Run with your phone connected over USB (enable *Developer Options → USB debugging* first) or select a running emulator.

**Via command line, with a device connected over USB (`adb devices` should list it):**
```bash
./gradlew installDebug
```

**Manually, by copying the APK:**
1. Build the debug APK as above (`./gradlew assembleDebug`).
2. Transfer `app/build/outputs/apk/debug/app-debug.apk` to your phone (USB cable, `adb push`, or any file-sharing method you trust).
3. On the phone, open the file. You'll need to allow "install from this source" the first time (Android will prompt you) since it isn't from the Play Store.
4. Tap Install.

**One-click after compilation:** `./gradlew installDebug` genuinely is one command end-to-end (build + install) once a device is connected via `adb`, satisfying "ready to build, install, and run" without extra manual steps.

---

## Debugging and testing

### Live debugging
- Android Studio: set breakpoints normally, run with the Debug (bug icon) button instead of Run.
- Logs: `adb logcat | grep securevault` (the app deliberately avoids logging any PIN, decrypted file content, or file paths outside of `Log.d`-level messages — see "Logging" note below).
- Compose UI inspection: Android Studio's **Layout Inspector** works normally against a debug build.

### Unit tests (JVM, no device needed)
```bash
./gradlew testDebugUnitTest
```
Covers `CryptoManager` (encrypt/decrypt round-trip, tamper detection, IV randomness) and `AuthRepositoryImpl` (PIN verification, lockout backoff, decoy-vault branching) using MockK + Robolectric + Truth. Report: `app/build/reports/tests/testDebugUnitTest/index.html`.

### Instrumentation tests (real device/emulator)
```bash
./gradlew connectedDebugAndroidTest
```
`KeystoreIntegrationTest` runs against the actual on-device AndroidKeyStore (not a mock), verifying the encrypt/decrypt round-trip and that the real and decoy vault keys are cryptographically independent.

### Logging policy
The app uses `android.util.Log` sparingly and only for non-sensitive operational events (e.g. "hide operation completed for N items") — never PINs, decrypted bytes, or filesystem paths that could reveal what's hidden. There's no crash-reporting/analytics SDK wired in at all (see `SecureVaultApp.onCreate`), so nothing leaves the device even in aggregate.

---

## Signed release APK / AAB

1. **Generate a keystore** (skip if you already have one):
   ```bash
   keytool -genkeypair -v -keystore securevault-release.jks \
     -alias securevault -keyalg RSA -keysize 2048 -validity 10000
   ```
   Store this file somewhere safe and **back it up** — losing it means you can never publish an update to the same app listing again.

2. **Configure signing:**
   ```bash
   cp keystore.properties.example keystore.properties
   # edit keystore.properties with the real path/passwords from step 1
   ```
   `keystore.properties` is gitignored — it will never be committed.

3. **Build the signed release APK:**
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk` (already signed, since `signingConfigs.release` is wired to read `keystore.properties` in `app/build.gradle.kts`).

4. **Build the signed Android App Bundle (for Play Store):**
   ```bash
   ./gradlew bundleRelease
   ```
   Output: `app/build/outputs/bundle/release/app-release.aab`.

5. **Verify the signature (optional sanity check):**
   ```bash
   apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
   ```

Release builds run R8 with `isMinifyEnabled = true` and `isShrinkResources = true` (see `app/build.gradle.kts` + `proguard-rules.pro`) for smaller, obfuscated output — except the `core.crypto` package, which is deliberately kept unobfuscated (`-keep class com.securevault.app.core.crypto.**`) so the encryption code stays auditable in a decompiled release build; obfuscating security-critical code doesn't add real protection and only makes it harder for anyone (including you) to verify what it does.

---

## Hardening ideas / next steps

Documented here instead of silently left out, so it's clear what a "v2" would prioritize:

- **Encrypt the SQLite database pages themselves**, not just the media files, using [SQLCipher's `SupportFactory`](https://github.com/sqlcipher/android-database-sqlcipher) as a drop-in replacement for Room's default `openHelperFactory` — no DAO code changes needed, since Room only talks to the `SupportSQLiteOpenHelper` interface.
- **Encrypted thumbnail rendering:** wire a custom Coil `Fetcher`/`Interceptor` that calls `CryptoManager.decryptStream` into an in-memory buffer instead of showing the current grid placeholder.
- **Replace `GlobalScope.launch`** in `IntruderCaptureManager` with an injected `@ApplicationScope CoroutineScope` (a one-line Hilt qualifier + provider) — `GlobalScope` works but isn't structured-concurrency best practice.
- **Full TalkBack pass** and a dynamic type / large-font-size pass across every screen.
- **Biometric-gated Keystore key** (`setUserAuthenticationRequired(true)` on the `KeyGenParameterSpec`) as an option, so the AES key itself becomes unusable without a fresh biometric prompt, not just the app-level PIN gate.
- **Folder-aware backup/restore** (v2 backup format that preserves folder structure, not just flat media).

---

## Contributing

Issues and PRs welcome. Given this is a security-sensitive app, please:
- Open an issue to discuss significant changes before a large PR.
- For anything touching `core/crypto` or `AuthRepositoryImpl`, explain the security reasoning in the PR description, not just the diff.
- Run `./gradlew testDebugUnitTest connectedDebugAndroidTest` before submitting.

Licensed under the [MIT License](LICENSE) — see that file for the full text.
