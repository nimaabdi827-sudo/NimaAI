# NIMA AI · Portrait preview 0.6.0

Android personal workspace using Nima's approved humanoid portrait, bundled locally.
Application ID: `ai.nima.personal.preview`; installs alongside earlier Nima AI builds.
The source namespace remains `ai.nima.realestate`.

## Included
- Approved portrait, charcoal and champagne palette, English branding/navigation, Persian input/output.
- Shared execution path for typed and spoken content commands.
- Persian contact lookup, dialer and SMS composer, requested only when needed.
- Local property content templates; optional existing Gemini settings.
- Review and individual approval before sharing, including explicitly selected media.
- Project history on the device. CRM is excluded.

The portrait is a static interface asset, not a talking avatar.
The external Flow/Gemini/Canva entries are shortcuts; direct image/video generation is not implemented.
A configured API key does not prove a live connection; real Gemini output requires a valid key and a model available to that account.

## Validation
GitHub Actions compiles the APK, runs the offline template/unique-ID unit test,
then runs Android 15 emulator tests for portrait rendering, Persian typing,
generation, per-draft approval and history, and captures internal review screenshots.
No API key, paid model call, real call, SMS or external share is used in these tests.

## Signing
Preview signing has an explicit cached keystore path. This is test signing only.
The CI cache is not durable key custody; before any production distribution,
establish an independently backed-up release key in a secret store.
Never promise upgrades after a lost/evicted preview key. No old installed app needs to be removed for this separate preview package.
