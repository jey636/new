"""Local stdio MCP tool for one explicitly supplied DeepSeek prompt."""
import http.client
import json
import os
import ssl

from mcp.server.fastmcp import FastMCP

server = FastMCP("DeepSeek")


@server.tool()
def ask_deepseek(prompt: str) -> str:
    """Send the supplied text to DeepSeek and return its answer. Each call uses API quota."""
    if not prompt.strip() or len(prompt) > 32000:
        raise ValueError("Provide between 1 and 32000 characters of task text.")
    key = os.environ.get("DEEPSEEK_API_KEY", "").strip()
    if not key:
        raise ValueError("Set DEEPSEEK_API_KEY in the local Codex environment.")
    payload = {
        "model": os.environ.get("DEEPSEEK_MODEL") or "deepseek-v4-flash",
        "messages": [{"role": "user", "content": prompt}],
        "max_tokens": 2048,
        "stream": False,
    }
    connection = http.client.HTTPSConnection("api.deepseek.com", timeout=90,
                                             context=ssl.create_default_context())
    try:
        connection.request("POST", "/chat/completions", json.dumps(payload).encode(),
                           {"Content-Type": "application/json", "Authorization": "Bearer " + key})
        response = connection.getresponse()
        if response.status != 200:
            raise ValueError(f"DeepSeek HTTP {response.status}. Check API key, model and balance.")
        result = json.loads(response.read(1048577))
        content = result["choices"][0]["message"]["content"]
        if not isinstance(content, str) or not content.strip():
            raise ValueError("DeepSeek returned no answer text.")
        return content
    except (KeyError, IndexError, TypeError, json.JSONDecodeError) as exc:
        raise ValueError("Unexpected DeepSeek response format.") from exc
    finally:
        connection.close()


if __name__ == "__main__":
    server.run(transport="stdio")
