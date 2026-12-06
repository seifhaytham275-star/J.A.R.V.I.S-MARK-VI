import httpx
from jarvis.config import get_api_key

API_URL = "https://openrouter.ai/api/v1/chat/completions"

class OpenRouterError(RuntimeError):
    pass

def chat(messages: list[dict], model: str, temperature: float = 0.7) -> str:
    key = get_api_key()
    if not key:
        raise OpenRouterError("OpenRouter API key is not configured. Open Settings to add it.")
    headers = {
        "Authorization": f"Bearer {key}",
        "Content-Type": "application/json",
        "HTTP-Referer": "http://localhost",
        "X-Title": "JARVIS MARK VI",
    }
    payload = {"model": model, "messages": messages, "temperature": temperature}
    try:
        response = httpx.post(API_URL, headers=headers, json=payload, timeout=90)
        response.raise_for_status()
        data = response.json()
        return data["choices"][0]["message"]["content"] or ""
    except httpx.HTTPStatusError as exc:
        detail = exc.response.text[:700]
        raise OpenRouterError(f"OpenRouter returned {exc.response.status_code}: {detail}") from exc
    except (httpx.HTTPError, KeyError, IndexError, ValueError) as exc:
        raise OpenRouterError(f"Could not complete the AI request: {exc}") from exc
