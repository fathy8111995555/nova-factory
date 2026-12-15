# Skill: Build and release

## How a build happens

`.github/workflows/build.yml` builds the APK/AAB on every push to `main` and on
manual dispatch (Actions - Build APK - Run workflow).

Dispatch inputs:

| Input | Default | Effect |
|---|---|---|
| `app_name` | `App Factory` | App label shown on the phone. Arabic works fine typed here at dispatch time. |
| `package_name` | `com.fathyoman.appfactory` | Android application ID. |

The workflow:
1. Copies `app-content/` into `app/src/main/assets/www/` (that is why the page is `file:///android_asset/www/index.html`).
2. Substitutes `__APP_NAME__` in the manifest and `__PACKAGE_NAME__` in `app/build.gradle`.
3. Sets `versionCode` = GitHub run number (always increasing, so updates install over older builds).
4. If `app-content/icon.png` exists, it becomes the launcher icon.
5. Builds release APK + AAB with Gradle 8.7 (pinned) and signs both with the keystore from Secrets.

## Secrets (repo Settings - Secrets and variables - Actions)

`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
The keystore is the same one signing the production `html2apk` apps, so factory builds
install as updates over them when the package name matches.

## Artifacts

Each run uploads `app-apk` (install directly on a phone) and `app-aab` (for Play Console).
Download from the run page - Artifacts section. Install the APK, allow unknown sources if asked.

## Rules

- Never commit the keystore or passwords to the repo.
- A red run is normal while a feature batch is mid-commit; only the run on the LAST commit matters.
- If GitHub ever throttles or challenges the account, stop and report - account safety first.

## The factory client app (factory-client/)

`factory-client/index.html` is a phone-side client: pick an HTML file, it commits it to
`app-content/index.html` via the GitHub API, dispatches this workflow, polls the run,
downloads the APK artifact and saves it to Downloads through `Android.saveBlob`.
Build it once with dispatch inputs `content_dir=factory-client`,
`package_name=com.fathyoman.factoryclient` (separate package so it installs next to the demo).

- The page carries `<meta name="app-allow-remote" content="true">` because it talks to
  api.github.com - without it the trust guard disables the bridges it needs.
- The user's GitHub token is a fine-grained PAT THEY create and paste into the app
  themselves (stored in the app's localStorage, on-device only). Scopes: app-factory repo
  only, Contents: Read and write, Actions: Read and write. Short expiry recommended.
  Never ask for the token in chat and never commit it.
- The client can also pick an icon image: it center-crops and resizes it to 512x512 PNG
  in-page and commits it as app-content/icon.png; the workflow's icon step picks it up.
  Skipping the picker keeps the previously committed icon.
- Each client build REPLACES app-content/index.html (the demo page lives in git history).
- Same package name installs as an update; a new one installs side by side.

## Direct install from the client

The wrapper has `Android.installApk(base64, filename)` (Android 10+): it saves the APK to
Downloads via MediaStore and opens the system installer. First use needs the "install unknown
apps" toggle - the bridge detects that, toasts, and opens the right settings page; the user
enables it and taps build again. The client unzips the artifact in-page (small hand-rolled
ZIP reader + DecompressionStream, no library) and calls installApk; if anything fails it
falls back to saving the zip to Downloads as before.
