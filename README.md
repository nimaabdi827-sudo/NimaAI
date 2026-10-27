# NIMA Android

A single native Android app (package ai.nima.realestate). The launcher and main screen use NIMA's own logo, and the approved generated robot stands against a blue/gold neural-light background without windows.

Capabilities implemented:
- Persian typed and spoken conversation, with recent conversation context.
- Online Persian speech with Gemini TTS (default gemini-3.8-flash-tts, Charon). A local Persian TTS voice is a fallback when present. Modern TTS uses the Interactions API, with store:false; legacy 2.5 TTS models use generateContent.
- User-selected images or PDFs up to 8 MiB, sent only with the user's request.
- Google Search grounding for explicit research requests, with source links and provider search suggestions.
- Save/read local notes, and schedule/read local notification reminders with approximate timing. Reminder alarms are restored after reboot or app replacement.
- Open Android's share chooser for an explicitly requested text; the app does not send the text itself.

The user supplies their own Gemini key once in Settings, where it is encrypted. Settings can list accessible conversation models and test both chat and Persian audio. No API key is bundled. Model access, quota, provider region and real speech quality cannot be verified without a working user account. No paid plan or billing is enabled by this project.

Privacy: text and selected files go to Gemini for the requested task. The last 40 text turns, notes and reminders remain in app-private storage; selected file bytes are not persisted, temporary audio is deleted after playback, Android backup is disabled. Stop/backgrounding halts recognition and playback. The microphone runs only during the explicit conversation session. Notes, reminders and sharing require matching intent in the current user command before the tool executor can act.

The character artwork is a static portrait with a neural-light animation during speech. Facial lip sync, arbitrary cross-app control and generated image/video files are not implemented. Do not advertise this as a complete universal agent or as matching all behavior of the reference video.

Validation is owned by .github/workflows/android-debug-apk.yml: API contract/error tests, Android APK compilation, and API 35 device smoke tests for native startup, logo/avatar, keyboard visibility, recreation, notes persistence and rejecting past reminder times. These checks use mock network fixtures and do not prove live Gemini access or microphone/voice quality on the user's phone.
