# Qashy

A private, minimal budgeting app for Android.

<a href="https://fdroid.link/#https://qashyapp.github.io/qashy-app/fdroid/repo?fingerprint=65B85F2167C4E0B5A1C21BD93629BAF4BB851D966AF391258DB12984CEF42A19"><img src=".github/badges/fdroid.svg" alt="Add to F-Droid" height="56"></a>
<a href="https://qashyapp.github.io/qashy-app/obtainx/"><img src=".github/badges/obtainx.svg" alt="Add to ObtainX" height="56"></a>

Needs Android 13 or newer. The APK is also on the [latest release](https://github.com/QashyApp/qashy-app/releases/latest).

So far the app has its four tabs, first setup, the database and the lock, expenses, categories, Home, budgets, subscriptions with reminders, widgets, backup and export, and sync between your own devices over Wi-Fi.

## Layout

- `android/`: the Android app. See [`android/README.md`](android/README.md).
- `spec/`: what any Qashy app follows, whatever the platform. Start with [`spec/design.md`](spec/design.md).
- `VERSION`: the current version.

Another platform would get its own native app in its own folder and share `spec/`.
