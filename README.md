# J.A.R.V.I.S. MARK VI — Android

Native Android edition of J.A.R.V.I.S. MARK VI.

## Build the APK
Every push that changes the Android project triggers **Build Android APK**. You can also run it manually from GitHub → Actions → Build Android APK → Run workflow.

When the workflow succeeds:
1. Open the workflow run.
2. Scroll to **Artifacts**.
3. Download **JARVIS-MARK-VI-Android-APK**.
4. Extract the ZIP and install `app-debug.apk` on your Android device.

The build currently targets Android 8.0+ (API 26+) and is built with JDK 17 / Gradle 8.9.

## First launch
Enter your OpenRouter API key once in the setup dialog. Android does not use a project `.env` file like a desktop app; the key is encrypted locally using Android Keystore-backed AES-GCM storage. It is not committed to this repository or sent anywhere except OpenRouter when you make a chat request.

You can change the model ID and API key in Settings. The default model is `openai/gpt-4o-mini`; change it to any model ID supported by your OpenRouter account.

## Included in this initial Android build
- Native Android Compose interface with a dark cyan JARVIS HUD theme.
- OpenRouter chat completion integration.
- First-run API key setup and encrypted on-device key storage.
- Local conversation history.
- MCP remote HTTP endpoint connection and tools-list request.

## MCP on Android
Android apps cannot launch local MCP stdio processes in the same way a desktop app can. This Android build is designed for reachable **MCP Streamable HTTP** endpoints. The current MCP screen tests the remote endpoint and requests its tool list; it does not yet automatically expose MCP tools to the model or execute them.

## Current limitations
This is the first Android foundation build. Voice input/output, wake word, screen understanding, advanced agent orchestration, and full MCP tool execution are not implemented yet. Do not treat the initial APK as containing those features.

## Security
- Never paste your API key into GitHub files, issues, or chat.
- The key is stored encrypted on the Android device.
- Only connect to MCP endpoints you trust.
