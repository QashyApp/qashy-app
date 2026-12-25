# Android app

No code yet.

## Decided

- Application ID: `com.qashyapp.qashy`.
- Database: Room 3 (SQLite).
- One Gradle module, with a folder per feature.
- Parts are created and passed in by hand. No dependency injection library.
- The database code uses no Android-only types where it can, so it can move to a shared Kotlin Multiplatform module when a second platform starts.
- Encryption is a setting:
  - **Standard** (default): Android's own file encryption, with an optional biometric lock on the app.
  - **Password lock**: SQLCipher with a key derived from a password using Argon2id, and an optional biometric unlock.
- The encryption choice is part of the first-run setup and can be changed later in Settings. It applies to one device only.
- Android's Google backup includes the app's data, and only when the backup is end-to-end encrypted by the screen lock.
