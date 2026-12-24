"""Run the packaged reader against one pinned public book in temporary storage."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import urllib.request

REV = "21496c8717b52e5b1313b617a337fa0494eb84d0"
URL = f"https://raw.githubusercontent.com/GITenberg/Tractatus-Logico-Philosophicus_5740/{REV}/5740-pdf.pdf"
NAME = "逻辑哲学论.pdf"


def check():
    with urllib.request.urlopen(URL, timeout=35) as stream:
        data = stream.read(1315244)
    assert len(data) == 1315243 and data.startswith(b"%PDF")
    assert hashlib.sha256(data).hexdigest() == "dde024a6e3ae7a13e7ff785df4c59bdbe8fae5ecbdfe2350ab416b5be5eec328"
    print("BOOK_SHA256", hashlib.sha256(data).hexdigest(), flush=True)
    with tempfile.TemporaryDirectory() as temp:
        (Path(temp)/NAME).write_bytes(data)
        with subprocess.Popen([os.environ["GROW_EXE"], "--mcp", temp], stdin=subprocess.PIPE,
                              stdout=subprocess.PIPE) as server:
            serial = 0

            def send(method, params, notification=False):
                nonlocal serial
                request = dict(jsonrpc="2.0", method=method, params=params)
                if not notification:
                    serial += 1
                    request["id"] = serial
                server.stdin.write((json.dumps(request)+"\n").encode())
                server.stdin.flush()
                if not notification:
                    reply = json.loads(server.stdout.readline())
                    assert reply["id"] == serial and not reply["result"].get("isError")
                    return reply["result"]

            def call(tool, **args):
                result = send("tools/call", dict(name=tool, arguments=args))
                return json.loads(result["content"][0]["text"])

            try:
                send("initialize", {"protocolVersion": "2025-06-18", "capabilities": {},
                                    "clientInfo": {"name": "book-test", "version": "1.0"}})
                send("notifications/initialized", {}, notification=True)
                assert call("pdf_list")["files"] == [NAME]
                first = call("pdf_read", file=NAME, page=1)
                print("BOOK_PAGES", first["pages"], flush=True)
                for term in ("totality of facts", "Gesamtheit der Tatsachen",
                             "the sense of the world", "The limits of my language", "problems of life"):
                    start = 1
                    found = []
                    while start:
                        batch = call("pdf_search", file=NAME, query=term, page=start)
                        found.extend(batch["matches"])
                        start = batch["nextPage"]
                        assert start is None or start > batch["page"]
                    print("BOOK_HITS", term, found, flush=True)
                    for n in found[-2:]:
                        result = call("pdf_read", file=NAME, page=n)
                        text = " ".join(result["text"].split())
                        pos = text.casefold().find(term.casefold())
                        print("BOOK_TEXT", n, text[max(0,pos-105):pos+152], flush=True)
                    assert found == {"totality of facts": [27], "Gesamtheit der Tatsachen": [95],
                                     "the sense of the world": [89], "The limits of my language": [76],
                                     "problems of life": [91]}[term]
                    if term == "totality of facts":
                        actual = send("tools/call", dict(name="pdf_image", arguments=dict(file=NAME, page=found[-1])))
                        assert actual["content"][1]["data"].startswith("iVBOR")
            finally:
                server.stdin.close()
                server.wait(timeout=10)
        assert server.returncode == 0
    print("BOOK_OK")


if __name__ == "__main__":
    check()
