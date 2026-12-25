# Android app

## Where it stands

The app shell and first setup. Still to come, in this order: database and lock, expenses and Home, budgets, subscriptions, widgets, then sync and export.

First setup saves only the home currency so far. The lock choice applies once the database exists, and the first budget once budgets do.

## Build

Needs JDK 17 or newer and the Android SDK (`ANDROID_HOME`).

```bash
./gradlew :app:assembleRelease
```

The version name comes from [`../VERSION`](../VERSION). To sign with the release key, set `QASHY_KEYSTORE` to the key file and `QASHY_KEYSTORE_PASSWORD` to its password (key alias `qashy`). Without them the build uses a debug key.

## GitHub

- **Pull requests** ([`check.yml`](../.github/workflows/check.yml)): no build. It checks the dependencies, compiles and runs the lint checks that can block a release.
- **Pushes to `main`** ([`build.yml`](../.github/workflows/build.yml)): a signed APK to install and a signed bundle for production. It needs the repository secrets `QASHY_KEYSTORE_BASE64` and `QASHY_KEYSTORE_PASSWORD`.

## Code

In `app/src/main/kotlin/com/qashyapp/qashy/`: `data` (settings), `theme`, `ui` (shared pieces), `shell` (tabs), and a folder per feature (`setup`, `home`, `budget`, `subs`, `settings`).

## Decided

- Application ID: `com.qashyapp.qashy`. Minimum Android 16 (API 36), targeting Android 17 (API 37).
- Kotlin and Jetpack Compose, with Navigation 3 and ViewModels.
- One Gradle module, with a folder per feature.
- Parts are created and passed in by hand. No dependency injection library.
- Settings are kept in DataStore, outside the database, so they can be read while it is locked.
- Database: Room 3 (SQLite).
- The database code uses no Android-only types where it can, so it can move to a shared Kotlin Multiplatform module when a second platform starts.
- Encryption is a setting:
  - **Standard** (default): Android's own file encryption, with an optional biometric lock on the app.
  - **Password lock**: SQLCipher with a key derived from a password using Argon2id, and an optional biometric unlock.
- The encryption choice is part of the first-run setup and can be changed later in Settings. It applies to one device only.
- Android's Google backup includes the app's data, and only when the backup is end-to-end encrypted by the screen lock.
- Fonts are bundled with the app. Their licences are in `app/src/main/assets/licenses/`.
