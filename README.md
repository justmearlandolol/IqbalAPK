# Iqbal Ride

Android WebView app for **Iqbal Ride** — daily ride expense tracker
(website: `web/iqbal.html`, deployed at `https://iqbalride.vercel.app`).

- Package: `id.iqbalride.app` · minSdk 23 · target/compileSdk 35 · AGP 8.7.3 · Gradle 8.9 · JDK 17
- Features: Supabase-backed dashboard & Quick Record (via the website),
  weekday 15:00 WIB reminder notifications, Frutiger Aero branding.

## Download the APK (GitHub Actions)

Every push / pull request to `main` builds a debug APK automatically:

1. Open **GitHub → Actions** in this repository.
2. Select a successful run (**Build Android APK**).
3. Scroll to **Artifacts** → download **`iqbal-ride-debug-apk`**.
4. Unzip and install `app-debug.apk` on your phone
   (allow installs from unknown sources if prompted).

Artifacts are kept for **14 days**. You can also trigger a build manually:
**Actions → Build Android APK → Run workflow**.

## Build locally

Requires JDK 17 and the Android SDK (platform 35).

```bash
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Weekday reminder (Mon–Fri, 15:00 Asia/Jakarta)

A native local notification — **"Iqbal Ride — Take notes for today ride?"** —
fires every weekday at 15:00 WIB, even with the app closed and without
internet. It uses one-shot `AlarmManager` alarms (exact when permitted,
inexact fallback otherwise), re-arms after reboot / app update / time
changes, and never shows more than one reminder per day.

- **Yes bru** → opens the app on the dashboard, scrolls to *Catat Cepat
  Hari Ini* (Quick Record) with today's date and the configured default
  amount prefilled. Nothing is submitted automatically; if today's record
  already exists it is shown instead (no duplicates). If you are logged
  out, the request resumes automatically after login.
- **Nah** → dismisses the notification only. The app is not opened and no
  data is touched.

On first launch the app asks for notification permission (Android 13+)
and exact-alarm permission (Android 12+). Denying exact alarms does not
break the reminder — it falls back to inexact delivery.

> **Force-stop limitation:** if the app is force-stopped
> (Settings → Apps → Iqbal Ride → Force stop), Android cancels all alarms
> and the reminder will not fire until the app is opened again. This is an
> Android platform restriction.

## Website (`web/iqbal.html`)

Single-file website (Supabase auth + records). The copy in this repo
includes the native bridge (`window.iqbalRidePrefillToday()`) used by the
"Yes bru" action and the refreshed Iqbal Ride branding. **Redeploy it to
`iqbalride.vercel.app`** for the reminder prefill to work in the app.

## Notes

- The app loads `https://iqbalride.vercel.app` in the WebView
  (`MainActivity.APP_URL`).
- No signing keys, passwords, or Supabase secrets are stored in this repo;
  CI builds a **debug** APK only.
