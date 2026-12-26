# Qashy

A private, minimal budgeting app for Android.

So far the app has its four tabs, first setup, the database and the lock, expenses, categories, Home, budgets, subscriptions with reminders, widgets, and backup and export. Sync is next.

## Layout

- `android/`: the Android app. See [`android/README.md`](android/README.md).
- `spec/`: what any Qashy app follows, whatever the platform. Start with [`spec/design.md`](spec/design.md).
- `VERSION`: the current version.

Another platform would get its own native app in its own folder and share `spec/`.
