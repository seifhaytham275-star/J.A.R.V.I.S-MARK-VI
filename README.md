# J.A.R.V.I.S. MARK VII — Android
Version 7.0.0.

- Redesigned dark holographic chat interface.
- Gemini API and OpenRouter provider selector.
- Gemini default model: `gemini-4-hydrogen`.
- Google Search grounding requested for Gemini.
- OpenRouter web plugin requested where supported by model/account.
- Image attachments sent as multimodal image input.
- Text/Markdown/JSON/CSV/XML/Kotlin/Python attachments read as UTF-8 text.
- Android speech-to-text input (Arabic Egypt locale) and spoken replies.
- Separate provider API keys encrypted locally with Android Keystore AES-GCM.
- Local conversation history.

Setup: Install APK, open Settings, choose provider, enter its API key once and save. Model IDs are editable. Actual model access depends on provider account. Attachments are limited to 12 MB. Other binary document formats are not parsed in this build.

Search depends on the selected provider/model and account support; not every response necessarily uses search. Never share API keys or attach untrusted files.

Build: GitHub Actions creates `JARVIS-MARK-VI-Android-APK`; extract `app-debug.apk`.
