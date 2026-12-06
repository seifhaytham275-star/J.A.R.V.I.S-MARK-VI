# J.A.R.V.I.S. MARK VI

A Windows-first desktop AI assistant powered by OpenRouter, with an extensible MCP tool layer.

## Current implementation
- PySide6 desktop HUD with chat, model selection, status indicators and settings.
- OpenRouter chat completions with streaming-compatible architecture (non-streaming first-run baseline).
- First-run API key setup; saves the key to a local `.env` file beside the app.
- SQLite conversation history and explicit memory notes.
- MCP stdio server configuration and tool discovery/execution through the official MCP Python SDK.
- Permission confirmation before executing MCP tools.
- Windows packaging workflow using PyInstaller.

## Requirements
- Windows 10/11
- Python 3.11+
- OpenRouter API key

## Run from source
1. Install Python 3.11 or newer.
2. Run `run_windows.bat`.
3. On first launch, enter your OpenRouter API key in Setup.
4. Choose a model from the model selector or enter a model ID in Settings.

## Security
The requested local `.env` storage is convenient but is plaintext. Keep the file on your own device, never commit it, and never share it. The app adds `.env` to `.gitignore`. MCP servers can run local processes and expose tools, so only connect servers you trust. JARVIS asks before running MCP tools. It does not execute arbitrary shell commands from model output.

## MCP configuration
Use Settings → MCP Servers to add a server command and arguments. Servers use MCP stdio transport. Example configuration is documented in `config/mcp_servers.example.json`.

## Build Windows EXE
Push to GitHub and run the **Build Windows EXE** workflow from Actions, or run `build_windows.bat` locally.

## Notes
Voice, wake-word, screen vision, browser automation and advanced agent workflows are planned extension points, not claimed as complete in this initial foundation.
