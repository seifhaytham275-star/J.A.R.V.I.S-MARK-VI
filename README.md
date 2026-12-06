# J.A.R.V.I.S. MARK VIII — Android
Version 8.0.0.

## Included
- MARK VIII app identity and refreshed interface.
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
GitHub Actions builds a debug APK on pushes to main and manual workflow dispatch. Download the artifact named JARVIS-MARK-VIII-Android-APK from the successful workflow run.
