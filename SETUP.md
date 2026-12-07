# Setup Guide — TrackTik Notification Forwarder

This guide walks through configuring Google Cloud OAuth 2.0 for the Gmail API (`gmail.send`) and installing the app onto a Pixel 7. No credentials or secrets are committed to this repository.

## 1. Prerequisites

- Android Studio (or Android SDK 35 + JDK 17+)
- Pixel 7 with USB debugging enabled (or transfer the built `.apk` to the phone to sideload)
- Google account: `jadefairbanks98@gmail.com`

## 2. Get your app signing certificate SHA-1

Google Play Services matches your installed Android app to your Google Cloud Android OAuth Client ID using the **package name** (`com.jadefairbanks.tracktikhelper`) and the **SHA-1 certificate fingerprint** used to sign the APK.

Run:

```bash
./gradlew signingReport
```

Copy the `SHA1` value under `Variant: debug` (or under your release keystore if building a signed release APK).

## 3. Configure Google Cloud (Gmail API + Android OAuth Client ID)

1. Open [Google Cloud Console](https://console.cloud.google.com/) signed in as `jadefairbanks98@gmail.com`.
2. Create a new project (for example, `tracktik-forwarder`).
3. **Enable the Gmail API:**
   - Go to **APIs & Services → Library**.
   - Search for **Gmail API** and click **Enable**.
4. **Configure the OAuth consent screen:**
   - Go to **Google Auth Platform → Branding / Audience** (or **APIs & Services → OAuth consent screen**).
   - Choose **External** user type (standard for `@gmail.com` accounts) and keep publishing status in **Testing** (no public Google verification required for personal use).
   - App name: `TrackTik Forwarder`, User support email & Developer contact: `jadefairbanks98@gmail.com`.
   - Under **Data Access / Scopes**, add scope:
     `https://www.googleapis.com/auth/gmail.send`
   - Under **Audience → Test users**, add `jadefairbanks98@gmail.com`.
5. **Create the Android OAuth Client ID:**
   - Go to **APIs & Services → Credentials → Create Credentials → OAuth client ID**.
   - Application type: **Android**.
   - Name: `TrackTik Forwarder (Pixel 7)`.
   - Package name: `com.jadefairbanks.tracktikhelper`
   - SHA-1 certificate fingerprint: paste the SHA-1 from Step 2.
   - Click **Create**.

> **Note:** No `client_secret.json` or API key needs to be copied into the codebase. Google Play Services `AuthorizationClient` automatically matches the installed APK's package name and signing SHA-1 against the Android OAuth Client ID in Google Cloud.

## 4. Build and install on Pixel 7

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy `app/build/outputs/apk/debug/app-debug.apk` to your Pixel 7 and open it to install.

## 5. First-run onboarding on the phone

Launch **TrackTik Forwarder** and complete the 4 onboarding steps:

1. **Grant Permissions:**
   - Tap **Open Notification Access** and enable **TrackTik Notification Forwarder**.
   - Tap **Exempt from Battery Optimization** and choose **Allow** so Android does not sleep the listener.
   - Allow the app's own foreground notification when prompted (`Forwarding TrackTik notifications`).
2. **Confirm TrackTik App:**
   - Select the auto-detected TrackTik app (or search all installed apps / enter the package name manually).
3. **Sign in with Google:**
   - Confirm destination email (`jadefairbanks98@gmail.com`).
   - Tap **Sign in with Google** and approve `gmail.send` access for `jadefairbanks98@gmail.com`.
4. **Send Test Email:**
   - Tap **Send Test Email (`[TrackTik] Test`)** and confirm the email arrives in `jadefairbanks98@gmail.com`.
   - Tap **Finish Setup**.

## Optional Fallback: SMTP with a Gmail App Password

If you want to start forwarding immediately before setting up Google Cloud OAuth:

1. Ensure 2-Step Verification is enabled on your Google account.
2. Create an App Password at [myaccount.google.com/apppasswords](https://myaccount.google.com/apppasswords).
3. In the app (Step 3 of onboarding or the **Email** card on the main screen), tap **Use Gmail App Password (SMTP fallback)**.
4. Enter `jadefairbanks98@gmail.com`, the 16-character app password, host `smtp.gmail.com`, port `465`, and save. The app password is stored encrypted via `EncryptedSharedPreferences`.
