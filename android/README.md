# Android app

## Where it stands

The app shell, first setup, the database and the lock, expenses, categories, Home, budgets, subscriptions with reminders, widgets, backup and export, and sync.

## Build

Needs JDK 17 or newer and the Android SDK (`ANDROID_HOME`).

```bash
./gradlew :app:assembleRelease
```

The version name comes from [`../VERSION`](../VERSION). To sign with the release key, set `QASHY_KEYSTORE` to the key file and `QASHY_KEYSTORE_PASSWORD` to its password (key alias `qashy`). Without them the build uses a debug key.

## Test

```bash
./gradlew :app:testDebugUnitTest   # on the computer
./gradlew :app:phoneDebugAndroidTest   # encryption, database upgrades, restoring a backup, reminders and widgets, on a virtual phone that Gradle sets up
```

The second works best with hardware virtualization (KVM). GitHub runs it for pull requests that touch saved data, the lock, sync or libraries, and on request: Actions, "Phone tests", Run workflow.

## Signing

The key file holds three keys, all under the same password:

| Alias | Key | Used for |
|---|---|---|
| `qashy` | RSA 4096 | The signature Android 13 to 16 check |
| `qashy2` | RSA 4096 | The classical half of the newer signature |
| `qashy-pqc` | ML-DSA-87 | The post-quantum half |

[`sign-hybrid.sh`](../.github/scripts/sign-hybrid.sh) signs the APK a second time for Android 17 with APK Signature Scheme v3.2, so an installed app updates as usual. It needs JDK 25. The production bundle is signed with `qashy` alone.

## GitHub

- **Pull requests** ([`check.yml`](../.github/workflows/check.yml)): no build. It checks the dependencies, compiles and runs the lint checks that can block a release.
- **Phone tests** ([`device-tests.yml`](../.github/workflows/device-tests.yml)): the tests on virtual phones with Android 13, 16 and 17, for the pull requests named under Test.
- **Pushes to `main`** ([`build.yml`](../.github/workflows/build.yml)): the quick tests, then a signed APK to install and a signed bundle for production. A version with no release yet is then tagged and drafted as a GitHub Release with the APK and its notes from [`../release-notes/`](../release-notes/), for the owner to publish. It needs the repository secrets `QASHY_KEYSTORE_BASE64` and `QASHY_KEYSTORE_PASSWORD`.
- **Published releases** ([`fdroid.yml`](../.github/workflows/fdroid.yml)): the three newest go into Qashy's own F-Droid repository on GitHub Pages, at `https://qashyapp.github.io/qashy-app/fdroid/repo`. It needs Pages set to "GitHub Actions" and the secrets `QASHY_FDROID_KEYSTORE_BASE64` and `QASHY_FDROID_PASSWORD`. The repository has its own signing key (alias `repo`): lose it and everyone has to add the repository again.

## Code

In `app/src/main/kotlin/com/qashyapp/qashy/`: `data` (settings and what the user logged), `db` (the database), `lock` (keys and the lock screen), `money`, `rates`, `logo`, `widget`, `backup`, `sync`, `theme`, `ui` (shared pieces), `shell` (tabs), and a folder per feature (`setup`, `home`, `expense`, `category`, `budget`, `subs`, `settings`).

The logo library is one file, `app/src/main/assets/logos.bin`, committed to the repository. `node android/tools/pack-logos.mjs`, run from the repository root, rebuilds it from pinned packages.

## Decided

- Application ID: `com.qashyapp.qashy`. Minimum Android 13 (API 33), targeting Android 17 (API 37).
- The release APK carries native code for ARM only.
- Sync before Android 17 uses Conscrypt for the post-quantum exchange. It gets security fixes only with a Qashy update, so keep it current.
- Kotlin and Jetpack Compose, with Navigation 3 and ViewModels.
- One Gradle module, with a folder per feature.
- Parts are created and passed in by hand. No dependency injection library.
- Settings are kept in DataStore, outside the database, so they can be read while it is locked.
- Database: Room 3 on the SQLCipher engine, which runs both the plain and the encrypted file. Each layout version is written to [`app/schemas`](app/schemas).
- The database code uses no Android-only types where it can, so it can move to a shared Kotlin Multiplatform module when a second platform starts.
- Encryption is a setting:
  - **Standard** (default): Android's own file encryption, with an optional biometric lock on the app.
  - **Password lock**: SQLCipher with a random key. The key is stored locked with AES-256-GCM under a key derived from the password using Argon2id (64 MiB, 3 passes, 4 lanes, via argon2kt), so changing the password rewrites nothing else. Optional biometric unlock keeps a second locked copy of the key that stays on the phone.
- The encryption choice is part of the first-run setup and can be changed later in Settings. It applies to one device only.
- The fingerprint, face and PIN prompts are the platform's own, with no extra library.
- Android's Google backup includes the app's data, and only when the backup is end-to-end encrypted by the screen lock.
- Exchange rates come from [Frankfurter](https://frankfurter.dev), asked with Android's own HTTP client.
- A day is stored as a count of days, so no time zone can move an expense. Weeks start on the phone region's first day.
- Home reads one month at a time, with no paging library.
- How a budget stands is worked out from the expenses when it is shown. Only the budget, what it counts and the amounts it used to have are stored.
- Pictures the user adds are stored in the database, so they are encrypted and deleted with it.
- Reminders use Android's `AlarmManager`: one alarm at a time, for about 9:00, booked again after a restart, an update or a clock change. No library and nothing running in between.
- While a password keeps the database closed, reminders are made from a separate copy, encrypted with AES-256-GCM under an Android Keystore key and kept where backups don't look. Each write makes a new key.
- Widgets use Android's own `RemoteViews`, with no library. The home screen can't load the app's fonts, so each widget is drawn as one picture, with a touch area over its add button and a description for screen readers.
- While a password keeps the database closed, widgets are drawn from a copy of their own, protected like the reminders' one. It is written only while "Widgets while locked" is on.
- One inexact alarm redraws widgets after midnight. It doesn't wake the phone.
- A backup is JSON in [the shared format](../spec/backup-format.md), built and read with Android's own `org.json`, not a copy of the database. It is written and read one record at a time, so a large one is never held twice. Files are picked and saved through Android's file picker, with no storage permission.
- A restore writes the records, and the settings still to be written, in one transaction. The settings follow, on the next opening if need be.
- A restore in a sync group notes its time. Records made before it are dropped wherever they are, however late they arrive.
- An empty file beside the settings notes that setup finished, to tell lost settings from a new install.
- Screens keep their state in a store of their own, which erasing replaces.
- A password's database is closed by a timer in the running app when the lock delay runs out, and background work checks the time before it reads.
- Sync is Android's own TLS 1.3, offering only X25519MLKEM768, with each side checking the other against the key it learned when pairing. That key is an EC P-256 key in the Android Keystore. A handshake has 20 seconds, and only a few callers are answered at once. No sync library.
- Devices find each other with Android's network service discovery, under a made-up name each time. A device gives its own name only while pairing.
- SQL triggers note every change in the database, so no write can be missed. A deleted record leaves a marker with only its ID, until every device in the group has it, and none at all without a group.
- The background check is a `JobScheduler` job and instant sync a `connectedDevice` foreground service. No WorkManager.
- Fonts are bundled with the app. Their licences are in `app/src/main/assets/licenses/`.
