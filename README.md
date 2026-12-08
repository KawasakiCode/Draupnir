# Finance Tracker (working name)

A private, offline personal finance tracker for Android.

- **Offline by design.** The app has no internet permission. Your data never leaves your phone.
- **No account, no cloud, no ads, no tracking.**
- **Free and open source** under the [GPLv3](LICENSE).

> Status: early prototype (v0.1.0). Expect breaking changes.

## Features (prototype)

- First-run setup: choose your currency and create your first account, optionally with sample data
- Accounts with live balances and net worth
- Expenses, income and transfers between accounts
- Categories with emoji, payee suggestions that remember the last category
- Transaction list by month, grouped by day, with search
- Monthly budgets per category, with warning colours and a "safe to spend per day" figure
- Reports: spending by category (donut) and income vs expenses over 6 months
- Light, dark and Material You themes
- Currency relabeling (changes the symbol only, never converts amounts)

Planned next: backup/restore and CSV export, app lock, recurring transactions, category management.

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Room · DataStore · Koin · Navigation Compose · Coroutines/Flow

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
app/src/main/java/app/financetracker/
├── data/         Room database, DAOs, DataStore settings, repository, default data
├── domain/       Pure Kotlin: money parsing/formatting, enums, date helpers
├── di/           Koin module
└── ui/           Compose screens, one package per feature, plus theme/navigation/components
```

Money is always stored as `Long` minor units (cents). Never use `Float`/`Double` for amounts.

## License

Copyright (C) 2026 the Finance Tracker contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. See [LICENSE](LICENSE).
