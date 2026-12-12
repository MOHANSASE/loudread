# LoudRead Alarm — Native Android App (.APK)

A native Android alarm clock application where **the alarm only turns off when you read your custom wake-up message out loud above your target decibel/loudness threshold**.

## Key Features
- **Exact System Wake-Up (`AlarmManager` + `FullScreenIntent`)**: Wakes up your Android screen even when the phone is locked or in Doze mode.
- **Persistent Siren (`ForegroundService` + `AudioTrack`)**: Plays a synthesized high-priority alarm siren on `STREAM_ALARM` with vibration until verified.
- **Dual Verification Gate (`SpeechRecognizer` + Live Volume Meter)**:
  1. **Loudness Gate (`onRmsChanged`)**: Measures your real-time microphone volume in dB/percentage and blocks whispering.
  2. **Message Match Gate**: Highlights each word of your wake-up phrase in green as you speak it and dismisses the alarm once both thresholds are met.
- **Smart Siren Ducking**: Temporarily pauses the siren while you hold/tap **"Tap to Speak Out Loud"** so your phone's microphone hears your voice clearly.

---

## How to Get Your Installable `.apk` File (2 Easy Ways)

### Option 1: Build `.apk` Directly on Your Phone via GitHub (No PC Required — ~2 Minutes)
This project includes a pre-configured **GitHub Actions Cloud APK Builder** (`.github/workflows/build-apk.yml`):
1. Create a free repository on [github.com](https://github.com) from your phone or computer.
2. Upload the contents of this ZIP folder to your repository.
3. Tap the **Actions** tab in your GitHub repository and select **Build LoudRead Android APK**.
4. In ~2 minutes, scroll down to **Artifacts** on the finished workflow run and download **`LoudRead-Alarm-APK.zip`**, which contains your signed, installable **`app-debug.apk`**.
5. Open `app-debug.apk` on your Android phone and tap **Install**.

### Option 2: Build `.apk` in Android Studio (On Windows / Mac / Linux)
1. Extract this ZIP folder and open it in **Android Studio**.
2. Wait for Gradle Sync to finish, then click **Build > Build Bundle(s) / APK(s) > Build APK(s)** in the top menu.
3. Grab your `.apk` from `app/build/outputs/apk/debug/app-debug.apk`, transfer it to your Android phone, and tap to install!
