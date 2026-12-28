"""Ask a free Gemini model for JSON. The key is only ever sent as a header."""
import json
import sys
import time
import urllib.error
import urllib.request

URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
# All three have a free tier (checked 2026-12-29). Later ones are used if earlier ones fail.
MODELS = ["gemini-helium", "gemini-4-hydrogen", "gemini-3.5-flash-lite"]


class GeminiError(Exception):
    pass


def read_answer(response: dict) -> dict:
    if response.get("status") != "completed":
        raise GeminiError(f"status was {response.get('status')}")
    text = "".join(
        part.get("text", "")
        for step in response.get("steps", []) if step.get("type") == "model_output"
        for part in step.get("content", []) if part.get("type") == "text"
    )
    try:
        answer = json.loads(text)
    except ValueError as error:
        raise GeminiError("the answer was not JSON") from error
    if not isinstance(answer, dict):
        raise GeminiError("the answer was not an object")
    return answer


def ask_json(system: str, text: str, schema: dict, key: str) -> dict:
    last = "no model tried"
    for model in MODELS:
        body = {
            "model": model,
            "store": False,
            "system_instruction": system,
            "input": text,
            "response_format": {"type": "text", "mime_type": "application/json", "schema": schema},
        }
        for attempt in range(2):
            request = urllib.request.Request(
                URL, json.dumps(body).encode(),
                {"x-goog-api-key": key, "Content-Type": "application/json", "Api-Revision": "2026-05-20"})
            try:
                with urllib.request.urlopen(request, timeout=240) as response:
                    return read_answer(json.load(response))
            except urllib.error.HTTPError as error:
                last = f"{model}: HTTP {error.code}: {error.read(300).decode(errors='replace')}"
                retry = error.code == 429 or error.code >= 500
            except (OSError, ValueError, GeminiError) as error:
                last, retry = f"{model}: {type(error).__name__}: {error}", True
            print(f"gemini: {last}", file=sys.stderr)
            if not retry:
                break
            if attempt == 0:
                time.sleep(30)
    raise GeminiError(last)
