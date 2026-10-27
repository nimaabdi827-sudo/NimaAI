# NIMA 0.7.0 — Native Android voice assistant

NIMA opens a native character screen with the approved generated robot artwork. The property form and bottom navigation are removed.

Tap Settings to enter your own Gemini API key and an available model name. The key is encrypted on the device. No key is included in source or APK. Send a typed message, or tap Start conversation: Persian speech recognition sends your turn to Gemini, Persian Android text-to-speech reads the answer, then listening resumes. Stop conversation or leaving the app stops the microphone and speech. Microphone/network/TTS failures remain visible; the app does not substitute canned AI answers.

You can select one JPEG, PNG or WebP image up to 8 MiB and send a question about it. Selected images and recent conversation text go to Gemini only when sent. The last 40 text turns are stored in app-private storage; images are not persisted. Clear conversation is in Settings. Android backup is disabled.

Requirements: Android 8+, internet, a valid Gemini key/model, Android speech recognition service and a Persian TTS voice. Actual voice and model access require testing on the user's phone. The portrait is static with a pulsing visual during speech; lip sync, blinking, real-time avatar animation, live web research, cross-app automation, reminders and image/video generation are not implemented. This is a test build, not the complete agent demonstrated in the reference clip.

Build: Gradle 8.10.2, Java 17, Android SDK 35; `gradle --no-daemon :app:assembleDebug`. GitHub Actions publishes a debug APK on the nima-voice-0.7.0 branch. Debug signing may differ from previously distributed APKs; do not uninstall an existing app without backing up needed data.
