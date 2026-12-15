<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="Draupnir app icon: a white wallet on blue">
</p>

<h1 align="center">Draupnir</h1>

<p align="center">A private, offline money tracker for Android.</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Home: net worth, this month and budgets">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="Activity: transactions grouped by day">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="Reports: spending by category">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" alt="Budgets: monthly limits with warning colours">
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="24%" alt="Adding a transaction">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="24%" alt="The lock screen with a PIN pad">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="24%" alt="Home in dark mode">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="24%" alt="Reports in dark mode">
</p>

- **Offline by design.** The app has no internet permission, so your data cannot leave your phone
  unless you export it yourself.
- **No account, no cloud, no ads, no tracking.**
- **Free and open source** under the [GPLv3](LICENSE).

Named after Odin's gold ring in Norse myth, which every ninth night drops eight new rings as
heavy as itself.

## Install

Download the newest `.apk` from [Releases](https://github.com/KawasakiCode/Draupnir/releases) and
open it on your phone. Android asks once for permission to install apps from your browser or
file manager. Newer versions install over the old one and keep your data.

Needs Android 8.0 or later.

## Features

**Track**

- Expenses, income and transfers between accounts, with live balances and net worth
- Your own categories: create, rename, pick any emoji and colour, hide or delete, even mid-entry
- Names on every transaction: known ones are suggested and remember their category
- Transactions by month, grouped by day, with search
- Subscriptions, salaries and savings transfers that record themselves weekly, monthly, quarterly
  or yearly. They are added when the app opens, each on its own date, so nothing runs in the
  background for them

**Understand**

- Monthly budgets per category, with a "safe to spend per day" figure. Bars turn amber at a
  percentage you choose (85% by default) and red when the limit is reached
- Reports for a month, a year or all time, by category or by name. Tap a category for the names
  inside it, or a name for its total, count, average and transactions
- Income and spending side by side over the last months

**Protect**

- App lock with its own PIN or password, optional fingerprint unlock, and a choice of how soon it
  locks after you leave
- Amounts that can be blurred, all of them or only the totals, with an eye button on Home to hide
  or show them quickly
- Encrypted backups to any place you choose, by hand or automatically from daily to yearly
- CSV export of every transaction for Excel, Google Sheets or Numbers

**Make it yours**

- Light and dark appearance in an Apple-inspired design with glass bars, sheets and alerts
- Any currency. One at a time: changing it changes the symbol and never converts amounts
- Optional sample data on first launch, to look around before typing anything in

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
unlocked phone, but the database itself is not encrypted. With the lock on, the app's preview in
the recent apps list is hidden on Android 13 and later.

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

## Backups and exports

Backups (`.draupnir`; older ones `.ftbackup`) are encrypted with a password that is never stored in the file:

```
"FTBK" | format version (1 byte) | PBKDF2 iterations (4 bytes, big-endian)
       | salt (16 bytes) | nonce (12 bytes) | AES-256-GCM ciphertext + tag
```

The key is PBKDF2-HMAC-SHA256(password, salt, iterations), 256 bits. The header is authenticated
as GCM associated data. The plaintext is gzip-compressed JSON (`BackupFile` in
[`backup/BackupFormat.kt`](app/src/main/java/app/draupnir/backup/BackupFormat.kt)). Anyone
with the password can decrypt a backup with standard tools; without it, nobody can.

Automatic backups keep the newest five files in the chosen folder. CSV files are plain text, not
encrypted, and cannot be imported: dates are ISO, amounts use a dot, and spending is negative.

## Tech stack

Kotlin · Jetpack Compose · Room · DataStore · Koin · Navigation Compose · Coroutines/Flow ·
backdrop (Liquid Glass) · Inter (SIL Open Font License)

Every dependency is open source and works offline.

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

Publishing, signing, GitHub releases and the store listing are described in [RELEASING.md](RELEASING.md).
The app's privacy policy is in [PRIVACY.md](PRIVACY.md).

Money is always stored as `Long` minor units (cents). Never use `Float`/`Double` for amounts.

## License

Copyright (C) 2026 the Draupnir contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. See [LICENSE](LICENSE).
