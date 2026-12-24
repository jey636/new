import json
import unittest
from email.message import Message
from io import BytesIO
from urllib.error import HTTPError
from design_sources import (LIMIT, NoRedirect, collect, fetch, post_id, read_json,
                            reference, repository_refs, serialize)


class SourcesTest(unittest.TestCase):
    def test_component_links(self):
        rows = list(repository_refs())
        links = {row["source"] for row in rows}
        self.assertEqual(len(rows), len(links))
        for link in links:
            self.assertRegex(link, r"^https://github\.com/[\w.-]+/[\w.-]+/blob/[a-f0-9]{40}/[\w./-]+$")
            self.assertNotIn("..", link.split("/"))
        for repo in ("dip/cmdk", "emilkowalski/sonner", "react-dropzone/react-dropzone", "barvian/number-flow"):
            self.assertTrue(any(url.startswith(f"https://github.com/{repo}/blob/") for url in links))

    def test_safe_route(self):
        self.assertEqual(post_id("https://x.com/example/status/123?ref=abc"), "123")
        for value in ("file:///x", "https://x.com@localhost/x/status/12", "https://x.com.fake/x/status/12",
                      "https://x.com/x/status/12%2f..", "https://x.com/x/status/１２", "123;echo"):
            with self.assertRaises(ValueError):
                post_id(value)
        with self.assertRaises(ValueError):
            fetch("//127.0.0.1/private")
        self.assertIsNone(NoRedirect().redirect_request(None, None, 302, "", {}, "http://localhost"))
        with self.assertRaises(ValueError):
            list(collect([str(i) for i in range(10, 17)], False))

    def test_bounded_json(self):
        for body, content in ((b"{}", "text/html"), (b'{"code":403}', "application/json"),
                              (b" " * (LIMIT + 1), "application/json")):
            response = BytesIO(body)
            response.headers = Message()
            response.headers["Content-Type"] = content
            with self.assertRaises(ValueError):
                read_json(response)

    def test_article_and_inert_output(self):
        item = {"id":"25", "text":"link", "article":{"title":"Title", "content":{"blocks":[
            {"text":"<img>  https://example.org \u202e\n::warning:: "}, {"text":"end"}]}}}
        ref = reference(item)
        self.assertEqual(ref["excerpt"], "Title <img> ::warning:: end")
        display = serialize(ref)
        self.assertNotIn("::", display)
        self.assertNotIn("<", display)
        self.assertEqual(json.loads(display), ref)
        self.assertIsNone(reference(dict(item, possibly_sensitive=True)))

    def test_public_reference_fallback(self):
        def request(route):
            if route.startswith("profile/"):
                raise HTTPError("", 404, "missing", {}, None)
            return {"status":{"id":route.split("/")[1], "text":"Reading design"}}
        result = list(collect([], True, request, lambda _: None))
        self.assertTrue(any(r.get("kind") == "post" for r in result))
        self.assertLessEqual(len(result), 8)

    def test_duplicates_and_rate_limit(self):
        calls = []
        def request(route):
            calls.append(route)
            if len(calls) == 1:
                return {"status":{"id":"25","text":"Hello"}}
            if len(calls) == 2:
                return {"results":[{"type":"thread","statuses":[{"id":"25","text":"task"},
                       {"id":"26","text":"focus"}, {"id":"27","text":"other"}]}]}
            raise HTTPError("", 429, "", {}, None)
        result = list(collect(["25","25"], True, request, lambda _: None))
        self.assertEqual([r.get("id") for r in result], ["25","26",None])
        self.assertEqual(result[-1]["status"], 429)
        self.assertEqual(len(calls), 3)


if __name__ == "__main__":
    unittest.main()
