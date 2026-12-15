# NEURAL AI

Android voice-in, text-out assistant powered by Google Gemini.

## Features
- Continuous speech recognition while the Android foreground microphone service is active.
- Gemini answers displayed in chat; no text-to-speech output.
- English (India) speech recognition by default.
- API key entered inside the app and stored in app-private preferences; it is never committed to this repository.
- Start/stop controls and a persistent microphone notification.

## Build APK on GitHub
Every push to `main` and manual workflow dispatch runs **Build NEURAL AI APK**.
1. Open the repository's **Actions** tab.
2. Select the latest **Build NEURAL AI APK** run.
3. When it succeeds, download the **NEURAL-AI-debug-apk** artifact.

## Use
1. Install the debug APK.
2. Open NEURAL AI and enter your Gemini API key.
3. Grant microphone and notification permissions.
4. Tap **START LISTENING**. Tap **STOP LISTENING** to stop.

## Privacy and security
The microphone is active only after the user starts the foreground service and Android displays its persistent notification. Android's configured speech-recognition service processes speech and may use a network service. Spoken questions are sent to Google's Gemini API. The API key is stored in app-private preferences, not source control. A client-side APK cannot keep an API key fully secret; use a secured backend for production.
