"""Stage a clean repository from only the plug-in sources and workflow."""
from pathlib import Path
import shutil
import re

base = Path(__file__).resolve().parent
output = base / "dist" / "source"
workflow = Path(".github/workflows/grow-pdf.yml")
(output / workflow.parent).mkdir(parents=True, exist_ok=False)
for name in ("reader.py", "window.py", "test_reader.py", "test_public_book.py", "requirements.txt"):
    shutil.copyfile(base / name, output / name)
build = (base.parents[1] / workflow).read_text(encoding="utf-8")
build = build.split("      - name: Assemble standalone")[0]
build = re.sub(r"    paths: .*", "    branches: [main]", build)
build = build.replace("    defaults:\n      run:\n        working-directory: tools/grow-pdf\n", "")
build = build.replace("path: tools/grow-pdf/dist/GrowPDF/", "path: dist/GrowPDF/")
assert "tools/grow-pdf" not in build
(output / workflow).write_text(build + (base / "publish.yml.in").read_text(encoding="utf-8"), encoding="utf-8", newline="\n")
(output / ".gitignore").write_text("*.pdf\n*.PDF\n.venv/\n__pycache__/\ndist/\nbuild/\n*.spec\n*.zip\n", encoding="utf-8", newline="\n")
doc = (base / "README.md").read_text(encoding="utf-8").replace("向内生长 · PDF 摘读", "GrowPDF · 本地 PDF 摘读")
doc = re.sub(r"可从 \[构建记录\].*?30 天。", "[下载 Windows 便携包](https://github.com/jey636/grow-pdf/releases/latest/download/GrowPDF-Windows-x64.zip) · [正式发布与校验值](https://github.com/jey636/grow-pdf/releases/latest) · [测试结果](https://github.com/jey636/grow-pdf/actions/workflows/grow-pdf.yml)。", doc)
doc += "\n## 真实书页测试\n\n构建时用已打包的 MCP 服务读取 [《逻辑哲学论》公开德英对照本](https://www.gutenberg.org/ebooks/5740)，检查按页搜索、取文、图像渲染。测试书只保存在临时目录，发布包不含书籍。\n"
assert "jey636/new" not in doc
(output / "README.md").write_text(doc, encoding="utf-8", newline="\n")
