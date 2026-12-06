from pathlib import Path
import os
import sys
from dotenv import load_dotenv, set_key

# In source mode keep .env beside the repository. In a packaged Windows build,
# keep it beside the executable so it survives PyInstaller's temporary folder.
if getattr(sys, "frozen", False):
    ROOT = Path(sys.executable).resolve().parent
else:
    ROOT = Path(__file__).resolve().parent.parent

ENV_PATH = ROOT / ".env"
load_dotenv(ENV_PATH)

DEFAULT_MODEL = os.getenv("OPENROUTER_MODEL", "openai/gpt-4o-mini")
APP_NAME = os.getenv("APP_NAME", "JARVIS MARK VI")

def get_api_key() -> str:
    load_dotenv(ENV_PATH, override=True)
    return os.getenv("OPENROUTER_API_KEY", "").strip()

def save_api_key(key: str) -> None:
    ENV_PATH.touch(exist_ok=True)
    set_key(str(ENV_PATH), "OPENROUTER_API_KEY", key.strip())
    load_dotenv(ENV_PATH, override=True)

def save_model(model: str) -> None:
    ENV_PATH.touch(exist_ok=True)
    set_key(str(ENV_PATH), "OPENROUTER_MODEL", model.strip())
    load_dotenv(ENV_PATH, override=True)
