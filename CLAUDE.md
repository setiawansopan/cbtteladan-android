# CLAUDE.md

Android exam client for CBT Teladan (server: `setiawansopan/cbtteladan`, desktop
client: `setiawansopan/cbtteladan-frontend`). Single-activity Kotlin app, a
locked-down WebView pointed at `BuildConfig.EXAM_URL`. `MainActivity` extends the framework
`Activity`. AndroidX is limited to `androidx.webkit` plus what ML Kit (face detection, 5.1.0)
brings in transitively.

## Commands

```bash
./gradlew testDebugUnitTest   # JVM unit tests (signature test vector, camera rules, exit key, paths)
./gradlew assembleDebug       # debug APK, never contains the signing key
CBT_APP_SECRET=... CBT_KEYSTORE_FILE=... CBT_KEYSTORE_PASSWORD=... \
CBT_KEY_ALIAS=... CBT_KEY_PASSWORD=... ./gradlew assembleRelease
```

CI (`.github/workflows/build.yml`) runs tests + debug build on every push/PR and
builds/signs/publishes the release APK on `v*` tags (tag must match `appVersionName`).

## How the server recognises the app

The server (`StudentAccessPolicy`) treats a student request as the official app when:

1. User-Agent contains `CBTTeladan/<version>` and `cbt-teladan/<version>`
   (`ExamClient.userAgent`), version >= the admin's minimum (default 5.0.0);
2. headers `X-CBT-Client` / `X-CBT-Version`;
3. when the server has `CBT_APP_SECRET`: `X-CBT-Timestamp` (epoch seconds) and
   `X-CBT-Signature` = hex HMAC-SHA256(secret, timestamp), ±24h. Test vector:
   secret `rahasia-uji`, timestamp `1763290000` →
   `9c1344be7afacfec0610dc3fb68daa5e7917129e124f27a2743132f0088caa57`.
   Keep this identical to the desktop `signature.js` and the server.

The signature deliberately does not cover method/path: WebView XHRs keep their
custom headers across redirects, so a per-path signature would break after
login or exam start.

Headers reach the server through two paths, both needed:
- main-frame navigations: `loadUrl(url, ExamClient.headers())`, including
  redirects re-issued from `shouldOverrideUrlLoading`;
- XHR/fetch (Inertia visits, answer autosave, heartbeat, violations):
  `assets/cbt-bridge.js`, injected at document start (`addDocumentStartJavaScript`,
  fallback `evaluateJavascript`), asks `CBTNative.headers()` for fresh headers.

## Secrets

`CBT_APP_SECRET` is only baked into release builds, XOR-masked in `BuildConfig`
(`SECRET_DATA`/`SECRET_MASK`). Never commit it or a keystore (`*.jks` is ignored).
A determined student can still extract it from the APK; the goal is to stop
casual User-Agent spoofing from a normal browser.

## Update notice

At start the app fetches `<EXAM_URL>/app-update` (public JSON: `android.latest`/`android.url`,
`minimum`, set by the admin in Aplikasi Siswa). `UpdateCheck.status` (JVM-tested) decides
NONE / AVAILABLE / REQUIRED; the precheck shows a card with a download button (https links only,
opened in the browser before screen pinning) and the exam bar shows a small marker. Failures are
silent. "Unduh & Pasang" (5.2.0): `ApkInstaller` downloads `CBT-Teladan-<version>.apk` from the hard-coded
GitHub release (`SelfUpdate`: https + host allowlist re-checked on every redirect), verifies SHA-256 against the
release's `SHA256SUMS.txt` (written by the workflow), then installs via `PackageInstaller` (system confirmation;
same signing key required; needs "install unknown apps" permission, requested via settings). The version comes
from the server's `android.latest` and must be strictly newer. Keep release asset names in sync with `SelfUpdate.assetName`.

## Self-view camera

`SelfPreview` (Camera2 + `TextureView`, no AndroidX) shows the front camera in a draggable
corner box (`camBox`) during the exam, as a self-monitoring aid like the desktop webcam
preview. Frames are only rendered locally: never recorded, stored or sent. The web page still
gets no camera/mic (`onPermissionRequest` denies). Optional: no camera/permission => no box.
Geometry helpers live in `PreviewMath` (JVM-tested). Camera2 rotates frames upright for the
device's *natural* orientation only, so `SelfPreview.fitToView` compensates for the current
display rotation (as in Google's Camera2Basic) and centre-crops; tapping the box adds a persisted
90-degree turn as a fallback for tablets where the guess is wrong.

## Exam lockdown

- Screen pinning (`startLockTask`) is required before the exam loads; a 1s monitor
  shows `lockOverlay` and pauses the WebView when unpinned or in multi-window,
  which makes the web app's `visibilitychange` handler log a violation.
- `FLAG_SECURE`, `setHideOverlayWindows`, network security config (HTTPS only,
  system CAs only), navigation limited to the exam origin, copy/paste blocked.

## Camera findings (5.1.0)

`CameraMonitor` samples 2-3 small frames from `SelfPreview.captureFrame()` (TextureView bitmap) every
1-5 minutes (random), `FaceAnalyzer` (ML Kit, bundled model, no network) turns them into `FrameResult`s
and `CameraAnalysis.decide` requires >=2 agreeing frames before reporting one finding via
`POST /siswa/exams/{id}/violation` (`cam_sleep`, `cam_not_focused`, `cam_multiple_faces`,
`cam_no_face`; the server logs them without counting toward the violation limit). **Images are never
stored or sent.** `CameraAnalysis` mirrors the desktop `camera-analysis.js` (same thresholds idea, delay,
frame-count adaptation). Eye/yaw thresholds (`EYE_CLOSED_PROBABILITY`, `TURN_DEGREES`) were not tuned on
real devices; adjust with classroom data. `FaceAnalyzer` retries the other 3 rotations when no face is
found and remembers the one that worked, because the TextureView bitmap orientation is not guaranteed
upright on every device (otherwise a rotated frame would be reported as "no face").

## Exit key (5.1.0)

`confirmExit()` -> `ExitKeyDialog`: `GET /siswa/exit-key/required` then `POST /siswa/exit-key/verify` through
`ExamApi` (same session cookie, XSRF header and `X-CBT-*` identity as the WebView). 401/403/419 = not
logged in / not a student -> exit allowed; network or server errors block the exit and offer "Coba lagi";
429 locks the input with a countdown. `ExitKeyApi` (pure, JVM-tested) maps responses; the key is
verified by the server and never stored. It deters leaving early; it cannot stop the OS from killing
the app.
