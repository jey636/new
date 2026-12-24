import base64
import json
import os
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
import zlib
from unittest.mock import patch


def fixture():
    commands = b"BT /F1 16 Tf 16 108 Td (Grow Local Test) Tj ET"
    objs = [b"<< /Type /Catalog /Pages 2 0 R >>",
            b"<< /Type /Pages /Count 2 /Kids [3 0 R 4 0 R] >>",
            b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 240 160] /Contents 5 0 R "
            b"/Resources << /Font << /F1 6 0 R >> >> >>",
            b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 240 160] /Resources << >> >>",
            b"<< /Length %d >>\nstream\n" % len(commands) + commands + b"\nendstream",
            b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"]
    data = b"%PDF-1.4\n"
    idx = []
    for i, obj in enumerate(objs, 1):
        idx.append(len(data))
        data += b"%d 0 obj\n" % i + obj + b"\nendobj\n"
    pos = len(data)
    data += b"xref\n0 7\n0000000000 65535 f \n"
    for n in idx:
        data += b"%010d 00000 n \n" % n
    return data + b"trailer\n<< /Size 7 /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % pos


class Check(unittest.TestCase):
    def setUp(self):
        d = tempfile.TemporaryDirectory()
        self.addCleanup(d.cleanup)
        self.root = Path(d.name) / "摘读 资料"
        self.root.mkdir()
        self.name = "阅读 'sample'.PDF"
        (self.root/self.name).write_bytes(fixture())
        outside = self.root.parent/"outside.pdf"
        outside.write_bytes(fixture())
        os.link(outside, self.root/"link.pdf")
        (self.root/"bad.pdf").write_bytes(b"invalid")
        (self.root/"hidden").mkdir()
        (self.root/"hidden"/"book.pdf").write_bytes(fixture())

    def test_protocol(self):
        exe = os.environ.get("GROW_EXE")
        cmd = [exe] if exe else [sys.executable, "reader.py"]
        calls = [
            ("initialize", dict(protocolVersion="2025-06-18")),
            ("notifications/initialized", {}),
            ("tools/list", {}),
        ]
        for op, extra in [
            ("pdf_list", {}), ("pdf_read", dict(page=1)), ("pdf_read", dict(page=2)),
            ("pdf_image", dict(page=1)), ("pdf_search", dict(query="loCALtest")),
            ("pdf_image", dict(page=2)), ("pdf_read", dict(page=0)), ("pdf_read", dict(page=3)),
            ("pdf_read", dict(page=1, file="../outside.pdf")),
            ("pdf_read", dict(page=1, file="link.pdf")), ("pdf_read", dict(page=1, file="bad.pdf")),
            ("pdf_read", dict(page=1, file=str(self.root.parent/"outside.pdf"))),
            ("pdf_read", dict(page=1, file="hidden/book.pdf")),
            ("pdf_read", dict(page=1, file="fake.pdf:stream.pdf"))]:
            args = {} if op == "pdf_list" else {"file": self.name}
            args.update(extra)
            calls.append(("tools/call", dict(name=op, arguments=args)))
        requests = []
        for i, (method, params) in enumerate(calls):
            req = dict(jsonrpc="2.0", method=method, params=params)
            if i != 1:
                req["id"] = i
            requests.append(json.dumps(req, ensure_ascii=False))
        proc = subprocess.run(cmd+["--mcp", str(self.root)], timeout=60, check=True,
                              input=("\n".join(requests)+"\n").encode(), stdout=subprocess.PIPE)
        replies = [json.loads(line) for line in proc.stdout.splitlines()]
        self.assertEqual([v["id"] for v in replies], [0, *range(2, len(requests))])
        results = [v["result"] for v in replies]
        self.assertEqual(results[0]["protocolVersion"], "2025-06-18")
        self.assertEqual(len(results[1]["tools"]), 4)
        def read(i):
            return json.loads(results[i]["content"][0]["text"])
        self.assertEqual(set(read(2)["files"]), {self.name, "bad.pdf"})
        self.assertIn("Grow Local Test", read(3)["text"])
        self.assertTrue(read(4)["noText"])
        self.assertEqual(read(6)["matches"], [1])
        self.assertEqual(read(6)["noText"], [2])
        for i in (5, 7):
            png = base64.b64decode(results[i]["content"][1]["data"], validate=True)
            self.assertTrue(png.startswith(b"\x89PNG"))
            w, h = struct.unpack(">2I", png[16:24])
            raw = zlib.decompress(png[41:41+struct.unpack(">I", png[33:37])[0]])
            self.assertEqual(len(raw), (3*w+1)*h)
        for rejected in results[8:]:
            self.assertTrue(rejected["isError"])
            self.assertNotIn(str(self.root), str(rejected))
        print("MCP_OK read search unicode raster no_text traversal links malformed bounds")

    def test_window(self):
        import tkinter as tk
        from window import start, connection
        self.assertTrue(connection(self.root).startswith("codex mcp add grow-pdf -- "))
        def walk(widget):
            yield widget
            for c in widget.winfo_children():
                yield from walk(c)
        def simulate(win):
            try:
                controls = list(walk(win))
                buttons = {w.cget("text"):w for w in controls if w.winfo_class()=="TButton"}
                view = next(w for w in controls if isinstance(w, tk.Text))
                combo = next(w for w in controls if w.winfo_class()=="TCombobox")
                buttons["选择文件夹"].invoke()
                combo.set(self.name)
                combo.event_generate("<<ComboboxSelected>>")
                win.update()
                self.assertIn("Grow Local Test", view.get("1.0", "end"))
                buttons["复制选段或本页（含页码）"].invoke()
                self.assertIn("PDF 第 1 / 2 页", win.clipboard_get())
                buttons["下一页"].invoke()
                self.assertIsNotNone(view.preview)
                buttons["上一页"].invoke()
                self.assertIn("Grow Local Test", view.get("1.0", "end"))
                print("GUI_OK folder text quote clipboard image navigation")
            finally:
                win.destroy()
        with patch("tkinter.filedialog.askdirectory", return_value=str(self.root)), \
             patch.object(tk.Tk, "mainloop", simulate):
            start()


if __name__ == "__main__":
    unittest.main(verbosity=2)
