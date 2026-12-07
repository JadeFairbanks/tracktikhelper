# TrackTik Notification Forwarder

A minimal, privacy-first Android app (Kotlin, Jetpack Compose, `minSdk 26`, `targetSdk 35`) built for Pixel 7 that listens for notifications from the TrackTik app and forwards each distinct notification by email to `jadefairbanks98@gmail.com` with the `[TrackTik]` subject prefix for downstream shift-tracking by Muse.

## Features

- **Strict TrackTik-only listening:** Uses Android's `NotificationListenerService` and immediately ignores notifications from every package other than the user-selected TrackTik app. No other app's notifications are read, stored, or transmitted.
- **Dynamic TrackTik detection:** Scans installed apps for packages or names matching `tracktik` (case-insensitive) during onboarding and in Settings — no hardcoded package name.
- **Reliable email forwarding:**
  - **Primary:** Gmail REST API (`messages.send`) authenticated via Google Play Services Identity `AuthorizationClient` (OAuth 2.0 scope `https://www.googleapis.com/auth/gmail.send`). Tokens are stored exclusively in `EncryptedSharedPreferences`.
  - **Optional fallback:** SMTP over TLS (port 465 / 587) with a Gmail App Password stored in `EncryptedSharedPreferences`.
- **Muse-compatible formatting:** Subjects always start with `[TrackTik]`, timestamps are formatted in `America/Vancouver`, and bodies contain Title, Message, Time received, and App on separate lines.
- **Deduplication:** Room-backed deduplication using notification key + posting time with a 7-day TTL, plus a short in-place update guard so repeated or updated notifications are forwarded once without suppressing new terse notifications later.
- **Offline queue & reboot survival:** Pending notifications are stored persistently in Room and retried with WorkManager exponential backoff (`NetworkType.CONNECTED`). A low-priority foreground service (`"Forwarding TrackTik notifications"`) and `BOOT_COMPLETED` receiver keep forwarding active across app kills and phone reboots.
- **Guided first-run onboarding & single-screen dashboard:** Permissions + battery optimization exemption → confirm TrackTik app → sign in with Google → send `[TrackTik] Test` email → main dashboard with status, toggle, destination email, app picker, test button, and last 20 items of history.

## Privacy & Security

- Zero credentials, OAuth client secrets, or tokens are committed to this repository.
- OAuth tokens and optional SMTP app passwords are stored on-device using Android Keystore (`EncryptedSharedPreferences`).
- No analytics, no third-party servers, and no network traffic other than sending forwarded emails directly to Gmail.

## Build & Test

Requires JDK 17+ (tested on JDK 21) and Android SDK 35 (`ANDROID_HOME` configured).

```bash
# Run all unit tests (formatter, extractor, dedupe, Room queue, MIME builder)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Install onto a connected Pixel 7 via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Setup Guide

See [SETUP.md](SETUP.md) for step-by-step instructions to:
1. Configure the Google Cloud project and Android OAuth 2.0 Client ID for Gmail API (`gmail.send`).
2. Build and install on Pixel 7.
3. Complete the in-app first-run onboarding and verify delivery with `[TrackTik] Test`.
