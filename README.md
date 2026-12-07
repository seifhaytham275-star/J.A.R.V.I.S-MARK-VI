# JARVIS MARK XII — Android
Version 11.0.0.

## Included
- MARK XII app identity and refreshed interface.
- Gemini and OpenRouter provider selection.
- API keys encrypted locally using Android Keystore AES-GCM.
- Gemini Google Search grounding request; returned grounding sources are shown when supplied by the API.
- OpenRouter web-search plugin request; visible citations are shown when the selected provider returns URL annotations.
- Interactive Page Studio for editing HTML/CSS/JavaScript and previewing it inside an isolated WebView.
- Local device clock tool.
- Voice input (Arabic Egypt recognition) and spoken responses.
- Image and supported text-file attachments.
- Local conversation history.

## Setup
Install the APK, open Settings, select Gemini or OpenRouter, enter the corresponding API key and save. Keys are stored encrypted on the device. Model IDs are editable; actual model availability depends on the provider account.

## Important limitations
- Page Studio executes HTML/CSS/JavaScript in an app WebView preview. It is not a general-purpose Python, Kotlin, shell, or operating-system execution environment.
- Web search and citations depend on provider/model support and the metadata returned by the API.
- The requested default Gemini model ID gemini-4-hydrogen is retained but must exist and be enabled in the user's Google AI account; otherwise choose an available model in Settings.
- Text extraction supports plain text, Markdown, JSON, CSV, XML, Kotlin, and Python files. Other binary document formats are not parsed.
- Email/Gmail integration is intentionally excluded.

## Build
GitHub Actions builds a debug APK on pushes to main and manual workflow dispatch. Download the artifact named JARVIS-MARK-XI-Android-APK from the successful workflow run.


## Skills and integrations
- See `Skills.md` for the documented skill catalog, permissions, privacy boundaries, and plugin availability rules.
- Remote plugins are connected through MCP Manager; only tools discovered from a connected server are available.
- WhatsApp sending is not automated. Any message-sharing flow must show a preview and require the user to choose WhatsApp and confirm in the target app.
- Spoken replies are disabled by default; voice output must be explicitly enabled by the user.


## JARVIS Music Music integration
- The JARVIS Music music experience is embedded in JARVIS MARK XI.
- Import and play local audio files, search YouTube using a user-provided restricted YouTube Data API v3 key, and play YouTube content only through the official embedded player.
- Listening statistics are stored locally and can be added to the JARVIS conversation for analysis.
- JARVIS Music does not rip, extract, or download YouTube audio. Listening statistics do not track activity in other apps.
- The  can pass its listening summary back to JARVIS through `jarvis://vybe/insights`.
