# Releasing

## The upload key

Release builds are signed with an **upload key**. With Play App Signing (the default for new
apps) Google keeps the real app signing key; the upload key only proves an upload came from
you. If it is ever lost or leaked, Google can reset it, but that takes a support request and
some days, so keep it safe.

Two files make up the key. Neither is in Git, and both must be backed up together, somewhere
off this computer (a password manager can hold both):

| File | Where | What |
| --- | --- | --- |
| `financetracker-upload.jks` | `C:/Users/preda/.android-keys/` | the key itself |
| `keystore.properties` | repository root (gitignored) | its location and passwords |

`keystore.properties` looks like this:

```properties
storeFile=C:/path/to/financetracker-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Without that file, `./gradlew assembleRelease` still works but produces an unsigned build,
which is what F-Droid wants: it builds from source and signs with its own key.

## Building a release

1. Raise `versionCode` by one and set `versionName` in `app/build.gradle.kts`.
2. Write what changed in `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`
   (500 characters at most).
3. Run `./gradlew testDebugUnitTest bundleRelease`.
4. Upload `app/build/outputs/bundle/release/app-release.aab`.

To install a release build on your own phone directly, run `./gradlew assembleRelease` and
install `app/build/outputs/apk/release/app-release.apk`. Later builds signed with the same
key update it in place and keep your data. A build from the Play Store is signed with
Google's key instead, so switching between the two means uninstalling, which erases the
app's data: make a backup first.

## Publishing on GitHub

Pushing a version tag runs `.github/workflows/release.yml`. It runs the tests, builds and signs
the APK, and publishes it with its SHA-256 checksum as a GitHub release, using the changelog as
the release notes.

### Once: add the signing key

In the repository on GitHub, open Settings → Secrets and variables → Actions and add four
repository secrets:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the `.jks` file as Base64 text |
| `KEYSTORE_PASSWORD` | `storePassword` from `keystore.properties` |
| `KEY_ALIAS` | `keyAlias` from `keystore.properties` |
| `KEY_PASSWORD` | `keyPassword` from `keystore.properties` |

This PowerShell command copies the first one to the clipboard without showing it:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:/path/to/financetracker-upload.jks")) | Set-Clipboard
```

GitHub encrypts secrets and hides them in logs, but anyone who can push to the repository can
write a workflow that uses them. Give write access only to people you trust with the key.

### Every release

1. Do steps 1 to 3 of "Building a release", commit and push.
2. Tag that commit with the `versionName` and push the tag:
   `git tag v1.0.0` and then `git push origin v1.0.0`.

The workflow stops with an error if the tag and `versionName` differ, the changelog is missing
or a secret is not set. Fix a secret and use "Re-run jobs" on the Actions page; for the other two,
fix the file, then delete the tag and push it again on the new commit.

## The privacy policy

`PRIVACY.md` is the single copy. The build bundles it into the app, where Settings → Privacy
Policy shows it, and its GitHub page is the link given to Play. Edit only that file, and
change its effective date when the meaning changes. A unit test checks that the app can
still lay it out, so keep to headings (`##`), paragraphs, `-` bullets and `**bold**`.

## Store listing assets

Everything Play asks for is in `fastlane/metadata/android/en-US/`:

| Play Console field | File |
| --- | --- |
| App name (30) | `title.txt` |
| Short description (80) | `short_description.txt` |
| Full description (4000) | `full_description.txt` |
| App icon, 512 × 512 | `images/icon.png` |
| Feature graphic, 1024 × 500 | `images/featureGraphic.png` |
| Phone screenshots | `images/phoneScreenshots/1.png` … `8.png` |
| Release notes | `changelogs/<versionCode>.txt` |

The icon and feature graphic come from `python tools/make_store_art.py`.

## Renaming the app

The visible name can change at any time, also after publishing. The package ID cannot.
Change the name in:

1. `app/src/main/res/values/strings.xml` (`app_name`): the home screen label, the welcome
   and lock screens and the fingerprint prompt all read it from here.
2. `fastlane/metadata/android/en-US/title.txt` (30 characters at most), then run
   `python tools/make_store_art.py` to redraw the feature graphic with it.
3. The text: `full_description.txt`, `PRIVACY.md` and `README.md`.
4. The Play Console store listing, by pasting the new title.

Search for the old name afterwards (`git grep "Old Name"`) to catch anything left.

## First publication on Google Play

### 1. Developer account

Create one at https://play.google.com/console (one-time fee, identity check). New personal
accounts must run a **closed test with at least 12 testers who stay opted in for 14 days**
before production access is granted. Friends or family with an Android phone and a Google
account are enough: add their email addresses to the closed testing track.

### 2. Create the app

- App name: Draupnir: Expense Tracker · Default language: English · App · Free
- Package name comes from the first upload: `app.draupnir`.
  It can never change.

### 3. App content (Policy → App content)

| Section | Answer |
| --- | --- |
| Privacy policy | `https://github.com/KawasakiCode/Draupnir/blob/main/PRIVACY.md` (the repository must be public). Play also expects the policy inside the app: it is under Settings → Privacy Policy. |
| App access | All functionality is available without special access |
| Ads | No ads |
| Content rating | Fill in the questionnaire; category *Utility/Productivity*. Answer no to violence, sexuality, gambling, user interaction and sharing location. |
| Target audience | 18 and over (keeps the app out of the Families programme) |
| Data safety | **Does your app collect or share any of the required user data types? No.** Nothing leaves the device, so nothing counts as collected. |
| Financial features | Select the option for budgeting or personal finance tracking only if offered; the app holds no money, gives no loans and connects to no bank. |
| Government app, health, news | No |

### 4. Store listing and settings

- Paste the texts and upload the images listed above.
- Category: **Finance**.
- Contact email: required and shown publicly. Consider a separate address for the app.

### 5. Release

1. Testing → Closed testing: create a release, upload the `.aab`, add testers, roll out.
2. After the 14 days, apply for production access, then promote the release to production.

Reviews of a first release usually take a few days.

## F-Droid

F-Droid builds the app itself from this repository and reads the same `fastlane/` folder.
To be listed, open a merge request at https://gitlab.com/fdroid/fdroiddata adding
`metadata/app.draupnir.yml`; their documentation explains the
format. Tag each release in Git (`git tag v1.0.0`) so F-Droid can find it.
