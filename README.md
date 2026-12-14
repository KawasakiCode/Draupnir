# Draupnir

A private, offline personal finance tracker for Android.

- **Offline by design.** The app has no internet permission. Your data never leaves your phone.
- **No account, no cloud, no ads, no tracking.**
- **Free and open source** under the [GPLv3](LICENSE).

> Status: 1.0.0, the first store release.

## Features (prototype)

- First-run setup: choose your currency and create your first account, optionally with sample data
- Accounts with live balances and net worth
- Expenses, income and transfers between accounts
- Your own categories: create, rename, pick any emoji and colour, hide or delete, even mid-entry
- Every transaction has a name (e.g. "Monster"); known names are suggested and remember their category
- Transaction list by month, grouped by day, with search
- Monthly budgets per category, with bars that warn at a percentage you choose, and a "safe to spend per day" figure
- Reports for a month, a year or all time:
  - spending by category (donut), or by name: same names are added up, with their share of
    their category and of all spending
  - tap a category to see the names inside it, or a name to see its total, count, average and
    transactions
  - income vs expenses over time
- Light and dark appearance in an Apple-inspired design with Liquid Glass bars, sheets and alerts
- Currency relabeling (changes the symbol only, never converts amounts)
- Subscriptions, salaries and savings transfers that record themselves: weekly, monthly,
  quarterly or yearly. They are added when the app opens, each on its own date, so nothing
  runs in the background. Any category can be marked as repeating
- Encrypted backups:
  - export to any location the system file picker offers, import on any phone (also from the
    first-launch screen); import previews the backup and warns before replacing everything
  - automatic backups to a chosen folder daily, weekly, monthly, every 3 months or yearly,
    keeping the newest 5
- CSV export of every transaction for Excel, Google Sheets or Numbers: ISO dates, plain
  decimal amounts with spending negative, UTF-8 with a byte order mark
- App lock with its own PIN (4 to 8 digits) or password, and optional fingerprint unlock: locks
  immediately or after 30 seconds, 1 minute or 5 minutes in the background, and hides the
  app's preview in recent apps (Android 13+)

## App lock

The app has its own passcode, separate from the phone's screen lock: a PIN of 4 to 8 digits
or a password. Only a salted PBKDF2-SHA256 hash is stored (`security/Passcode.kt`). After five
wrong guesses the app makes you wait 1, 5, 15 and then 60 minutes, counted across restarts.
A forgotten passcode cannot be recovered; "Forgot PIN?" offers to erase everything, after
which a backup can be restored.

Fingerprint unlock is optional. It uses `BIOMETRIC_STRONG` with a key in the Android Keystore
that only a matching fingerprint unlocks, and that Android destroys when a fingerprint is
added to or removed from the phone. Someone who knows the phone's PIN and adds their own
finger therefore still needs the app's passcode. The app never sees a fingerprint.

The lock is a gate in the user interface, not encryption: it stops someone who picks up an
unlocked phone, but the database itself is not encrypted.

## Design

The interface follows Apple's design language rather than Material. Everything is defined
once under `ui/theme` and `ui/design`, and screens only combine those pieces:

- **Colours** (`Theme.kt`): Apple's semantic system colours (label, secondary label, grouped
  background, fills, separators) for light and dark.
- **Type** (`Type.kt`): Apple's text styles (Large Title 34 down to Caption 11), set in
  [Inter](https://rsms.me/inter/) with its optical-size axis, since SF Pro may not ship in an
  Android app.
- **Motion** (`Motion.kt`): four springs, described like Apple's (response and damping), plus
  one ease curve for fades. Navigation, sheets, controls and charts all use them.
- **Shapes** (`Shapes.kt`): continuous ("squircle") corners everywhere.
- **Glass** (`Glass.kt`): the tab bar, navigation buttons, sheets, alerts and toasts blur and
  bend the content beneath them, using the open-source
  [backdrop](https://github.com/Kyant0/AndroidLiquidGlass) library. Blur needs Android 12 and
  the lens needs Android 13; older phones get a frosted tint instead.

## Backup file format

Backups (`.draupnir`; older ones `.ftbackup`) are encrypted with a password that is never stored in the file:

```
"FTBK" | format version (1 byte) | PBKDF2 iterations (4 bytes, big-endian)
       | salt (16 bytes) | nonce (12 bytes) | AES-256-GCM ciphertext + tag
```

The key is PBKDF2-HMAC-SHA256(password, salt, iterations), 256 bits. The header is authenticated
as GCM associated data. The plaintext is gzip-compressed JSON (`BackupFile` in
[`backup/BackupFormat.kt`](app/src/main/java/app/draupnir/backup/BackupFormat.kt)). Anyone
with the password can decrypt a backup with standard tools; without it, nobody can.

## Tech stack

Kotlin · Jetpack Compose · Room · DataStore · Koin · Navigation Compose · Coroutines/Flow ·
backdrop (Liquid Glass) · Inter (SIL Open Font License)

Every dependency is open source and works offline (F-Droid compatible).

## Building

Requirements: JDK 17+ (Android Studio's bundled JDK works) and the Android SDK with platform 37.2.

```sh
./gradlew assembleDebug        # build the debug APK
./gradlew testDebugUnitTest    # run unit tests
./gradlew installDebug         # install on a connected device/emulator
```

Or open the project in Android Studio and press Run.

## Project layout

```
app/src/main/java/app/draupnir/
├── backup/       Backup encryption, file format, export/import and automatic backups
├── data/         Room database, DAOs, DataStore settings, repository, default data
├── domain/       Pure Kotlin: money parsing/formatting, enums, date helpers
├── di/           Koin module
├── security/     App lock: passcode hashing, wrong-guess delays, fingerprint key and prompt
└── ui/           Compose screens, one package per feature
    ├── theme/    Colours, type, motion and shapes: the only place they are defined
    ├── design/   Shared building blocks: screens, lists, controls, glass, sheets, alerts
    └── navigation/  Routes, transitions and the tab bar
```

The app icon and store graphics are generated: `python tools/make_store_art.py` (needs
Pillow and NumPy) writes the launcher icon layers in `app/src/main/res/drawable/`, plus the
512 × 512 store icon and the 1024 × 500 feature graphic in
`fastlane/metadata/android/en-US/images/`. Change them in the script, not in the generated
files.

Publishing, signing and the store listing are described in [RELEASING.md](RELEASING.md).
The app's privacy policy is in [PRIVACY.md](PRIVACY.md).

Money is always stored as `Long` minor units (cents). Never use `Float`/`Double` for amounts.

## License

Copyright (C) 2026 the Draupnir contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. See [LICENSE](LICENSE).
