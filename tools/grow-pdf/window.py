"""Standalone Tk viewer. Opening a directory never registers an MCP server."""
import sys
from pathlib import Path
from tkinter import Tk, StringVar, Text, PhotoImage, TclError, filedialog, ttk, messagebox
from reader import books, folder, run


def quote(value):
    return "'" + str(value).replace("'", "''") + "'"


def connection(root):
    args = [sys.executable]
    if not getattr(sys, "frozen", False):
        args.append(Path(__file__).with_name("reader.py").resolve())
    return "codex mcp add grow-pdf -- " + " ".join(quote(x) for x in [*args, "--mcp", root])


def start():
    win = Tk()
    win.title("向内生长  /  PDF 摘读")
    win.geometry("900x690")
    win.minsize(660, 470)
    win.option_add("*Font", ("Microsoft YaHei UI", 10))
    style = ttk.Style()
    style.configure("TButton", padding=(9, 5))
    main = ttk.Frame(win, padding=18)
    main.pack(fill="both", expand=True)
    main.columnconfigure(0, weight=1)
    main.rowconfigure(2, weight=1)
    chosen, page, keyword, status = (StringVar(win, s) for s in
        ("", "1", "", "选择一个只放参考资料的文件夹。读取和搜索均在本机进行。"))
    controls = []
    directory = None
    current = None
    last_search = None

    def bar(row):
        box = ttk.Frame(main)
        box.grid(row=row, column=0, sticky="ew", pady=(0, 12))
        return box

    top = bar(0)
    nav = bar(1)
    area = ttk.Frame(main)
    area.grid(row=2, column=0, sticky="nsew")
    view = Text(area, wrap="word", padx=22, pady=16, bg="#fffcf5", fg="#1a3443",
                relief="flat", spacing3=7, state="disabled", font=("Microsoft YaHei UI", 12))
    scroll = ttk.Scrollbar(area, command=view.yview)
    scroll.pack(side="right", fill="y")
    view.pack(fill="both", expand=True, side="left")
    view.configure(yscrollcommand=scroll.set)
    ttk.Label(main, textvariable=status, wraplength=610).grid(row=3, sticky="w", pady=(12, 0))
    foot = ttk.Frame(main)
    foot.grid(row=4, sticky="ew", pady=(10, 0))

    def fail(message):
        status.set(message)

    def clear():
        nonlocal current
        current = None
        view.configure(state="normal")
        view.delete("1.0", "end")
        view.preview = None
        view.configure(state="disabled")
        copy.configure(state="disabled")

    def choose():
        nonlocal directory, last_search
        path = filedialog.askdirectory(title="选择本机 PDF 文件夹")
        if not path:
            return
        try:
            selected = folder(path)
            files = books(selected)
        except Exception:
            return fail("无法访问，请选择本机资料子文件夹。")
        directory, last_search = selected, None
        clear()
        combo.configure(values=files)
        chosen.set(files[0] if files else "")
        for ctrl in controls:
            ctrl.configure(state="normal" if files else "disabled")
        if files:
            show(1)
        else:
            fail("这个文件夹里没有可读的 PDF。子文件夹和链接会被跳过。")

    def show(n=None, picture=False):
        nonlocal current
        clear()
        try:
            args = dict(file=chosen.get(), page=int(page.get()) if n is None else n)
            item = run(directory, "pdf_read", args)
            label = f"《{Path(args['file']).stem}》 · PDF 第 {item['page']} / {item['pages']} 页"
            page.set(str(item["page"]))
            body = item["text"]
            while item["nextOffset"] is not None and len(body) < 64000:
                item = run(directory, "pdf_read", dict(args, offset=item["nextOffset"]))
                body += item["text"]
            if picture or not body:
                _, png = run(directory, "pdf_image", args)
                preview = PhotoImage(data=png)
                if preview.width() > max(view.winfo_width(), 640):
                    preview = preview.subsample(2)
                view.configure(state="normal")
                view.preview = preview
                view.image_create("end", image=preview)
                status.set(label + (" · 原页预览" if body else " · 未提取到文字，显示原页，可截图发给模型"))
            else:
                view.configure(state="normal")
                view.insert("end", body)
                status.set(label + (" · 显示前 64000 字" if item["nextOffset"] else ""))
                copy.configure(state="normal")
            current = (args["file"], args["page"], item["pages"], label)
            view.yview_moveto(0)
        except Exception:
            fail("读取失败，请检查页码或选择未加密、未损坏的 PDF。")
        finally:
            view.configure(state="disabled")

    def step(delta):
        if current:
            show(max(1, min(current[2], current[1] + delta)))

    def find():
        nonlocal last_search
        key = (chosen.get(), keyword.get().strip())
        if not key[0] or not key[1]:
            return fail("请选择文档并填写关键词。")
        if last_search and last_search[0] == key:
            first = last_search[1]
        else:
            first = 1
        status.set(f"正在从第 {first} 页查找…")
        win.update_idletasks()
        try:
            data = run(directory, "pdf_search", dict(file=key[0], page=first, query=key[1]))
        except Exception:
            return fail("检索失败，请检查文档和关键词。")
        hits = data["matches"]
        following = hits[0]+1 if hits and hits[0] < data["pages"] else data["nextPage"]
        last_search = (key, following) if following else None
        if hits:
            show(hits[0])
        else:
            detail = f"其中 {len(data['noText'])} 页无可检索文字。" if data["noText"] else ""
            tip = "再次点击查下一批。" if following else "已到末页。"
            status.set(f"第 {first}–{(following or data['pages']+1)-1} 页未找到。{detail}{tip}")

    def put(value):
        win.clipboard_clear()
        win.clipboard_append(value)

    def excerpt():
        if not current:
            return
        try:
            value = view.get("sel.first", "sel.last")
        except TclError:
            value = view.get("1.0", "end-1c")
        put(current[3] + "\n" + value)
        status.set(f"已复制 {len(value)} 字及出处。粘贴前请核对隐私与页码。")

    def connect():
        if directory and messagebox.askokcancel("授权提示",
                "将复制一条 PowerShell 命令，暂不执行。运行后本机 Codex 可列出本目录的 PDF，"
                "读取的文件名、文字和图片可进入模型会话。请只选择愿意分享的资料。"):
            put(connection(directory))
            status.set("命令已复制。在装有 Codex CLI 的 PowerShell 中执行，重开本地会话。")

    ttk.Button(top, text="选择文件夹", command=choose).pack(side="left")
    combo = ttk.Combobox(top, textvariable=chosen, state="readonly")
    combo.pack(side="left", fill="x", expand=True, padx=(10, 0))
    combo.bind("<<ComboboxSelected>>", lambda _: show(1))
    def button(parent, label, fn):
        control = ttk.Button(parent, text=label, command=fn, state="disabled")
        control.pack(side="left", padx=(0, 5))
        controls.append(control)
        return control
    button(nav, "上一页", lambda: step(-1))
    box = ttk.Entry(nav, textvariable=page, width=5)
    box.pack(side="left", padx=4)
    box.bind("<Return>", lambda _: show() if chosen.get() else None)
    button(nav, "跳转", show)
    button(nav, "下一页", lambda: step(1))
    search = ttk.Entry(nav, textvariable=keyword, width=12)
    search.pack(side="left", expand=True, fill="x", padx=5)
    search.bind("<Return>", lambda _: find())
    button(nav, "查找下一处", find)
    button(foot, "查看原页", lambda: show(picture=True))
    button(foot, "查看文字", show)
    button(foot, "复制 Codex 接入命令", connect)
    copy = ttk.Button(foot, text="复制选段或本页（含页码）", command=excerpt, state="disabled")
    copy.pack(side="right")
    win.mainloop()
