# Skill: app-content conventions

`app-content/` is the web app. Everything in it lands in the APK at
`file:///android_asset/www/`. Entry point: `index.html`.

## Meta tags the wrapper understands

```html
<meta name="app-fullscreen" content="true">     <!-- immersive fullscreen at start -->
<meta name="app-keep-screen-on" content="true"> <!-- screen never sleeps -->
<meta name="app-lock" content="true">           <!-- lock screen with fingerprint/PIN at start -->
<meta name="app-allow-remote" content="true">   <!-- keep bridges on even if the page loads remote http(s) resources (CDN etc.) - only for content you trust -->
```

## Bridge API (call as `Android.<method>`, always guarded)

| Call | What it does |
|---|---|
| `Android.toast(msg)` | Short Android toast |
| `Android.notify(title, body)` | Instant local notification |
| `Android.scheduleNotification(id, title, body, delayMs)` | Notification after delay (survives app close) |
| `Android.cancelNotification(id)` | Cancel a scheduled/shown notification |
| `Android.share(text)` | System share sheet |
| `Android.vibrate(ms)` | Vibrate |
| `Android.keepScreenOn(bool)` | Keep screen awake toggle |
| `Android.setFullscreen(bool)` | Immersive fullscreen toggle |
| `Android.lockApp()` / `Android.unlockApp()` | Biometric/PIN lock overlay |
| `Android.allowRemoteContent()` | Opt-in: keep bridges enabled when the page loads remote resources |
| `Android.appVersion()` | Returns the build's versionCode (= GitHub run number). Show it in your UI so testers always know which build they have |
| `Android.copyText(text)` | Copy to clipboard, with a "Copied" toast |
| `Android.setStatusBarColor('#0f172a')` | Tint the status bar to match the app theme |
| `Android.exitApp()` | Close the app |
| `Android.deviceInfo()` | "MODEL / Android X (SDK N)" - handy for bug reports |
| `Android.openInBrowser(url)` | Open a URL in the external browser |
| `Android.setNavBarColor('#0f172a')` | Tint the navigation bar |
| `Android.setOrientation('portrait'\|'landscape'\|'auto')` | Lock or free screen orientation. Also as meta: `<meta name="app-orientation" content="portrait">` |
| `Android.saveBlob(base64, mime)` | Internal: blob downloads land in Downloads |

Guard pattern: `if (window.Android && Android.vibrate) { Android.vibrate(300); }`

## Built-in behaviors (no code needed)

- `<input type="file">` opens the native picker; images read via FileReader are
  auto-compressed to max 900px JPEG so `localStorage` does not overflow.
- Downloads (including `blob:` URLs) save to the phone's Downloads folder.
- External links (`http(s)://` leaving the app, `tel:`, `mailto:`) open in the right app.
- Pull-to-refresh reloads the page.
- Back button navigates page history before closing.
- `splash.html` (optional) shows at startup for at least 1.5s.
- Notifications use the "alerts" channel at HIGH importance (heads-up popups).
- Bridges give visible feedback by Toast on the factory demo actions (notify, vibrate, keep-screen-on, copy, permission results) so a tap never looks dead.

## Trust model (نموذج الأمان)

The `Android.*` bridges and device permissions (camera/mic/location) work ONLY while the
wrapper trusts the calling content:

- The top-level page must be the packaged local app (`file:///android_asset/`).
- If the page loads ANY remote http(s) resource (script, iframe, image, fetch), the bridges
  and permission grants switch off for the rest of that page view - unless the app author
  opted in with the `app-allow-remote` meta tag.
- Remote pages loaded in the WebView get nothing: no bridges, no camera/mic/location.

This is a heuristic guard, not hard per-frame isolation (the legacy JavascriptInterface is
injected into every frame; the native side refuses to act for untrusted states). Do not load
third-party HTML you do not trust inside the app, even with these guards.

## Rules

- Arabic text is normal UTF-8. If a commit turns it into mojibake, recommit before building.
- Store small data in `localStorage`; never whole photos (they are compressed, but still).
- `Android.retryLoad()` / `Android.goHome()` - reload the failed URL / return to the app home. Used by the built-in Arabic error page the wrapper now shows when the main page fails to load (network down, missing asset); you can also call them yourself.
- `Android.openAppSettings()` - opens this app's system settings page (the right place to send the user when they permanently denied a permission).
- `Android.shareImage(base64Png, filename)` - saves a PNG to the gallery and opens the share sheet (great for sharing generated cards). Reliable on Android 10+; on older phones without storage permission it shows a "Share failed" toast.
- `Android.speak(text)` - reads text aloud with the device text-to-speech (Arabic voice preferred, falls back to the device default with a toast if Arabic is not installed). First call takes a second while the voice loads. `Android.stopSpeaking()` stops it.
- `Android.getNetworkInfo()` - returns JSON like `{"connected":true,"type":"wifi"}` (wifi / cellular / other / none). Handy before big downloads.
