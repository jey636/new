"""Read selected public design references as inert text. No browser, cookies or packages."""
import argparse
import json
import re
import time
import unicodedata
from urllib.error import HTTPError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

HOST = "https://api.fxtwitter.com/2/"
LIMIT = 2_000_000
SOURCES = ("MaterialDesign", "AndroidDev", "WindowsDev", "todoist", "ticktick")
# Fallback for unavailable timelines. These IDs are never taken from linked pages.
DESIGN_POSTS = ("2117955432438469085", "2112245483464802700", "1976703326139072655")
COMPONENTS = [
  [
    "android/nowinandroid",
    "2982e63cb691ad49cd009aab43dc206fee6699c2",
    "core/designsystem/src/main/kotlin/com/google/samples/apps/nowinandroid/core/designsystem/component/Navigation.kt",
    "Apache-2.0"
  ],
  [
    "android/compose-samples",
    "924e1b5587f54f1a8b48c39aee0f30c2f503f97d",
    "Reply/app/src/main/java/com/example/reply/ui/components/ReplyEmailListItem.kt",
    "Apache-2.0"
  ],
  [
    "microsoft/WinUI-Gallery",
    "4b8855ba14c7c971feefae91abd5d2c86dfd9b5e",
    "WinUIGallery/Samples/CommandBar/CommandBarPage.xaml",
    "MIT"
  ],
  [
    "shadcn-ui/ui",
    "b37b8de86abf8da35698ac8a0249118959330ed6",
    "apps/v4/registry/new-york-v4/ui/chart.tsx",
    "MIT"
  ],
  [
    "shadcn-ui/ui",
    "b37b8de86abf8da35698ac8a0249118959330ed6",
    "apps/v4/registry/new-york-v4/ui/field.tsx",
    "MIT"
  ]
]
TOPICS = re.compile(r"design|theme|palette|layout|typography|contrast|widget|navigation|"
                    r"accessibility|shortcut|habit|task|focus|calendar|planner|reading|journal|"
                    r"设计|任务|待办|交互|阅读|日历|专注|主题", re.I)


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def post_id(value):
    if re.fullmatch(r"[0-9]{2,20}", value):
        return value
    link = urlsplit(value)
    if link.scheme != "https" or link.netloc not in (
        "x.com", "www.x.com", "twitter.com", "www.twitter.com", "fxtwitter.com"
    ):
        raise ValueError("Expected a public X post")
    match = re.fullmatch(r"/(?:[A-Za-z0-9_]{1,15}|i/web)/status/([0-9]{2,20})/?", link.path)
    if not match:
        raise ValueError("Expected a status ID")
    return match[1]


def read_json(response):
    if response.headers.get_content_type() != "application/json":
        raise ValueError("Expected JSON")
    data = response.read(LIMIT + 1)
    if len(data) > LIMIT:
        raise ValueError("Response exceeds byte limit")
    parsed = json.loads(data.decode("utf-8"))
    if not isinstance(parsed, dict) or parsed.get("code") != 200:
        raise ValueError("Unsuccessful API response")
    return parsed


def fetch(route):
    if not (re.fullmatch(r"status/[0-9]{2,20}", route) or
            route in {f"profile/{name}/statuses?count=12" for name in SOURCES}):
        raise ValueError("Unsupported route")
    request = Request(HOST + route, headers={"Accept": "application/json",
                      "User-Agent": "GrowDesignReview/1.0"})
    with build_opener(NoRedirect()).open(request, timeout=8) as response:
        return read_json(response)


def plain(text):
    if not isinstance(text, str):
        return ""
    text = re.sub(r"https?://\S+", " ", text)
    return " ".join("".join(" " if unicodedata.category(ch).startswith("C") else ch
                            for ch in text).split())


def reference(status, limit=360):
    if not isinstance(status, dict) or status.get("possibly_sensitive"):
        return None
    ident = status.get("id")
    if not isinstance(ident, str) or not re.fullmatch(r"[0-9]{2,20}", ident):
        return None
    article = status.get("article") or {}
    blocks = (article.get("content") or {}).get("blocks") or []
    paragraphs = [plain(b.get("text")) for b in blocks if isinstance(b, dict)]
    body = " ".join(filter(None, paragraphs)) or plain(article.get("preview_text")) or plain(status.get("text"))
    excerpt = " ".join(filter(None, [plain(article.get("title")), body]))
    if not excerpt:
        return None
    return {"id": ident, "kind": "article" if article else "post", "excerpt": excerpt[:limit]}


def articles(data, direct=None):
    results = [data.get("status")] if direct else data.get("results") or []
    for item in results:
        if not isinstance(item, dict):
            continue
        group = item.get("statuses", []) if item.get("type") == "thread" else [item]
        for status in group:
            ref = reference(status, 4000 if direct else 360)
            if ref and (ref["id"] == direct if direct else TOPICS.search(ref["excerpt"])):
                yield ref


def collect(links, profiles, request=fetch, delay=time.sleep):
    ids = list(dict.fromkeys(post_id(v) for v in links))
    if len(ids) > 6:
        raise ValueError("At most six posts per run")
    routes = [(f"status/{ident}", ident) for ident in ids]
    if profiles:
        routes += [(f"profile/{name}/statuses?count=12", None) for name in SOURCES]
        routes += [(f"status/{ident}", ident) for ident in DESIGN_POSTS if ident not in ids]
    seen = set()
    from_timeline = False
    for index, (route, direct) in enumerate(routes):
        if from_timeline and direct:
            break
        if index:
            delay(.45)
        try:
            count = 0
            for row in articles(request(route), direct):
                if row["id"] not in seen:
                    seen.add(row["id"])
                    if not direct:
                        from_timeline = True
                    yield {"source": route, **row}
                    count += 1
                    if count == 3:
                        break
            if not count:
                yield {"source": route, "status": "no matches"}
        except HTTPError as exc:
            exc.close()
            yield {"source": route, "status": exc.code}
            if exc.code == 429:
                break
        except (OSError, ValueError, TypeError, AttributeError, RecursionError) as exc:
            yield {"source": route, "status": type(exc).__name__}


def repository_refs():
    for repo, sha, filename, license_id in COMPONENTS:
        yield {"kind": "example", "license": license_id, "source":
               f"https://github.com/{repo}/blob/{sha}/{filename}"}


def serialize(row):
    # Escape markup and runner control tokens, even inside a JSON string.
    result = json.dumps(row, ensure_ascii=True)
    for c in "<>&#%":
        result = result.replace(c, "\\u%04x" % ord(c))
    return result.replace("::", "\\u003a\\u003a")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("posts", nargs="*", type=post_id)
    cli.add_argument("--design", action="store_true", help="Filter public designer and product feeds")
    args = cli.parse_args()
    if not args.posts and not args.design:
        cli.error("Provide public post URLs/IDs or --design")
    if args.design:
        for component in repository_refs():
            print(serialize(component))
    for result in collect(args.posts, args.design):
        print(serialize(result))
