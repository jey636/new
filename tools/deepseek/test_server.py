import asyncio
import json
import os
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client
from server import ask_deepseek


class DeepSeekTests(unittest.TestCase):
    def test_request(self):
        with patch.dict(os.environ, {"DEEPSEEK_API_KEY": "test-only", "DEEPSEEK_MODEL": "example"}), \
             patch("server.http.client.HTTPSConnection") as connect:
            conn = connect.return_value
            response = conn.getresponse.return_value
            response.status = 200
            response.read.return_value = b'{"choices":[{"message":{"content":"OK"}}]}'
            self.assertEqual(ask_deepseek("只回复 OK"), "OK")
            self.assertEqual(connect.call_args.args, ("api.deepseek.com",))
            method, path, body, headers = conn.request.call_args.args
            self.assertEqual((method, path), ("POST", "/chat/completions"))
            self.assertEqual(json.loads(body)["messages"][0]["content"], "只回复 OK")
            self.assertEqual(json.loads(body)["model"], "example")
            self.assertEqual(headers["Authorization"], "Bearer test-only")
            for status in [302, 401, 429]:
                response.status = status
                with self.assertRaisesRegex(ValueError, str(status)):
                    ask_deepseek("check")
            self.assertEqual(conn.close.call_count, 4)

    def test_local_codex_transport(self):
        async def check():
            params = StdioServerParameters(command=sys.executable,
                args=[str(Path(__file__).with_name("server.py").resolve())],
                env={"DEEPSEEK_API_KEY": ""})
            async with stdio_client(params) as (reader, writer):
                async with ClientSession(reader, writer) as client:
                    await client.initialize()
                    self.assertEqual([t.name for t in (await client.list_tools()).tools], ["ask_deepseek"])
                    result = await client.call_tool("ask_deepseek", {"prompt": "check"})
                    self.assertTrue(result.isError)
                    self.assertIn("DEEPSEEK_API_KEY", result.content[0].text)
        asyncio.run(check())


if __name__ == "__main__":
    unittest.main()
