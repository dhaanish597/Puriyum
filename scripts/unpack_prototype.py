#!/usr/bin/env python3
"""Unpack Puriyum_prototype_screens.html into per-screen files under docs/prototype/.

Real structure of the bundle (verified against the file, not just the spec):

* The outer file has four ``<script type="__bundler/...">`` blocks:
  ``manifest`` (JSON ``{uuid: {mime, compressed, data}}``), ``ext_resources`` (empty list),
  ``page_order`` (JSON list of 28 uuids) and ``template`` (a JSON-encoded string holding the
  board page: one ``<section class="board"><h2>TITLE</h2><iframe src="about:blank#UUID">``
  per screen). The 28 manifest entries are all ``text/html`` and gzip compressed.
* Each decoded page is itself a bundle with the same four blocks. Its manifest holds
  five assets (a JS runtime, React, ReactDOM and two ``font/woff2`` files: Inter and
  Noto Sans Tamil). Its ``template`` (JSON-encoded string) holds the screen:
  ``<helmet>`` (font-face rules, which this script drops), an ``<x-dc>`` element with the
  screen markup (inline styles, ``sc-for`` / ``sc-if`` template tags, ``{{ path }}``
  bindings, ``sc-camel-*`` attributes), and a ``<script type="text/x-dc">`` that defines
  ``class Component extends DCLogic`` with ``state`` and ``renderVals()``.

To get static, offline-viewable HTML, this script evaluates ``renderVals()`` for the
default state with Node (required), then expands ``sc-for``, ``sc-if`` and
``{{ }}`` bindings in Python. Node is a prerequisite; without it the script exits with an error. Event handlers are dropped, so the files are static.
Fonts are not written out; pages fall back to system fonts (Inter, then Noto Sans Tamil,
then sans-serif are named in the styles).

Outputs per screen: ``NN-name.html`` (or ``EN-NN-name.html``) and a ``.txt`` summary
(visible strings in order, hex colours, sizes), plus ``INDEX.md``.

Usage: ``.venv/bin/python scripts/unpack_prototype.py``
"""
from __future__ import annotations

import base64
import collections
import gzip
import html
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "Puriyum_prototype_screens.html"
OUT_DIR = ROOT / "docs" / "prototype"

DESCRIPTIONS = {
    "01": "Welcome: logo, tagline, language choice (Tamil or English), Start setup, and a link for people who already have a voice model.",
    "02": "Privacy and consent (step 1 of 5): voice stays on the phone, who is setting up (myself, therapist, family) and a consent checkbox that enables Continue.",
    "03": "Choose phrases (step 2 of 5): category chips, a checklist of everyday phrases, own-phrase and family-only-word additions, and a picked count.",
    "04": "Record a phrase (step 3 of 5): the phrase to say (a medicine phrase here), Take 1 and Take 2 slots, and the listening state with Record again and Next phrase.",
    "05": "Learning on the phone (step 4 of 5): progress ring with percent, four learning steps with done marks, and an airplane-mode reassurance.",
    "06": "Speak (home): greeting, Offline ready badge, tap-to-speak button, a Said often shortcut list, All phrases link and the bottom navigation.",
    "07": "Did you mean?: candidate phrases tagged Strong match, Possible or Unlikely; the person must pick one (or none) before Say it.",
    "08": "Medicine check: safety confirmation for a critical phrase; audio plays only after Yes, say it, and No, go back never speaks.",
    "09": "Conversation (at the pharmacy): the spoken phrase, the other person's live caption, and quick replies (Yes, No, Please wait, Speak again).",
    "10": "Not sure, no guessing: the unsure gate screen; nothing was said aloud, with Say it again, Tap the board and New phrase actions.",
    "11": "Quick phrase board: category tabs and a grid of tappable phrases that speak directly, with CONFIRM marks on critical ones.",
    "12": "Therapist and family: PIN-locked caregiver view with learned counts, phrases needing practice, teach-a-phrase actions, a weekly chart and model transfer.",
    "13": "History: phrases said today with times and outcomes (Spoken, Confirmed, Stayed quiet, From board) and the 30-day auto-delete note.",
    "14": "Offline and privacy: no internet permission, what is stored on the phone, move model to another phone, and Delete everything.",
}

NODE_RUNNER = r"""
class DCLogic { constructor(p){ this.props = p || {}; this.state = {}; }
  setState(s){ this.state = Object.assign({}, this.state, typeof s === 'function' ? s(this.state) : s); } }
const src = require('fs').readFileSync(0, 'utf8');
const Component = new Function('DCLogic', src + '; return Component;')(DCLogic);
const c = new Component({});
const vals = c.renderVals();
process.stdout.write(JSON.stringify(vals, (k, v) => typeof v === 'function' ? null : v));
"""


def script_block(kind: str, src: str) -> str | None:
    pattern = r'<script type="%s"[^>]*>(.*?)</script>' % re.escape(kind)
    match = re.search(pattern, src, re.S)
    return match.group(1) if match else None


def decode_entry(entry: dict) -> str:
    raw = base64.b64decode(entry["data"])
    return (gzip.decompress(raw) if entry.get("compressed") else raw).decode("utf-8")


def board_titles(outer_template: str) -> dict[str, str]:
    """Map page uuid to its board title using the outer template's iframes."""
    titles = {}
    for match in re.finditer(r'<h2>(.*?)<\\?/h2><iframe src="about:blank#([0-9a-f-]+)"', outer_template):
        titles[match.group(2)] = html.unescape(match.group(1))
    return titles


def slugify(title: str) -> tuple[str, str]:
    """Return (file stem, plain number) such as ('EN-06-speak-home', '06')."""
    match = re.match(r"(EN )?(\d\d) (.*)", title)
    if not match:
        raise ValueError(f"Unexpected board title: {title!r}")
    prefix, number, name = match.groups()
    slug = re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-")
    return (f"EN-{number}-{slug}" if prefix else f"{number}-{slug}"), number


def evaluate_vals(dc_script: str) -> dict | None:
    if shutil.which("node") is None:
        raise SystemExit("error: Node.js is required (it evaluates each screen's renderVals()). Install node and re-run.")
    result = subprocess.run(
        ["node", "-e", NODE_RUNNER], input=dc_script, capture_output=True, text=True, check=False
    )
    if result.returncode != 0:
        print(f"  node failed: {result.stderr.strip()[:200]}", file=sys.stderr)
        return None
    return json.loads(result.stdout)


def lookup(path: str, scope: dict):
    value = scope
    for part in path.strip().split("."):
        if isinstance(value, dict) and part in value:
            value = value[part]
        else:
            return None
    return value


def find_close(text: str, tag: str, start: int) -> tuple[int, int]:
    """Locate the closing tag matching an opening tag whose content starts at ``start``."""
    depth = 1
    pattern = re.compile(r"<(/?)%s\b[^>]*>" % re.escape(tag))
    for match in pattern.finditer(text, start):
        depth += -1 if match.group(1) else 1
        if depth == 0:
            return match.start(), match.end()
    raise ValueError(f"Unclosed <{tag}>")


def render(text: str, scope: dict) -> str:
    """Expand sc-for, sc-if and {{ }} bindings against ``scope``."""
    out, pos = [], 0
    open_re = re.compile(r'<(sc-for|sc-if)\b([^>]*)>')
    while True:
        match = open_re.search(text, pos)
        if not match:
            break
        out.append(bind(text[pos:match.start()], scope))
        tag, attrs = match.group(1), match.group(2)
        close_start, close_end = find_close(text, tag, match.end())
        inner = text[match.end():close_start]
        if tag == "sc-if":
            cond = re.search(r'value="\{\{\s*([^}]+?)\s*\}\}"', attrs)
            if cond and lookup(cond.group(1), scope):
                out.append(render(inner, scope))
        else:
            items = re.search(r'list="\{\{\s*([^}]+?)\s*\}\}"', attrs)
            var = re.search(r'\bas="([^"]+)"', attrs)
            seq = lookup(items.group(1), scope) if items else None
            for item in seq or []:
                out.append(render(inner, {**scope, var.group(1): item}))
        pos = close_end
    out.append(bind(text[pos:], scope))
    return "".join(out)


def bind(fragment: str, scope: dict) -> str:
    """Resolve {{ path }} bindings. Attribute bindings bound to functions drop the attribute."""
    fragment = re.sub(r'\s+sc-camel-on-[\w-]+="\{\{[^}]*\}\}"', "", fragment)

    def sub(match: re.Match) -> str:
        value = lookup(match.group(1), scope)
        if value is None:
            return ""
        if isinstance(value, bool):
            return "true" if value else "false"
        return html.escape(str(value), quote=True)

    fragment = re.sub(r"\{\{\s*([^}]+?)\s*\}\}", sub, fragment)
    return fragment.replace("sc-camel-view-box=", "viewBox=")


def build_document(title: str, template: str, vals: dict | None) -> str:
    """Return a standalone HTML document for one screen."""
    style_blocks = re.findall(r"<style>(.*?)</style>", template, re.S)
    kept_css = "\n".join(re.sub(r"@font-face\s*\{.*?\}", "", css, flags=re.S).strip() for css in style_blocks)
    body = re.search(r"<x-dc>(.*)</x-dc>", template, re.S).group(1)
    body = re.sub(r"<helmet>.*?</helmet>", "", body, flags=re.S)
    body = render(body, vals) if vals is not None else body
    lang = re.search(r'<html lang="(\w+)"', template)
    return (
        f'<!DOCTYPE html>\n<html lang="{lang.group(1) if lang else "en"}"><head>\n<meta charset="utf-8">\n'
        f"<title>{html.escape(title)}</title>\n<style>\n{kept_css}\n</style>\n</head>\n<body>\n"
        f"<!-- Static render of the default state of prototype board: {html.escape(title)} -->\n{body.strip()}\n</body></html>\n"
    )


def visible_strings(document: str) -> list[str]:
    body = re.search(r"<body>(.*)</body>", document, re.S).group(1)
    body = re.sub(r"<!--.*?-->|<script.*?</script>|<style.*?</style>", "", body, flags=re.S)
    parts = re.split(r"<[^>]+>", body)
    strings = [" ".join(html.unescape(p).split()) for p in parts]
    return [s for s in strings if s]


def summarize(title: str, document: str) -> str:
    strings = visible_strings(document)
    labels = [html.unescape(m) for m in re.findall(r'aria-label="([^"]*)"', document)]
    colours = collections.Counter(c.upper() for c in re.findall(r"#[0-9a-fA-F]{6}\b|#[0-9a-fA-F]{3}\b", document))
    styles = "; ".join(re.findall(r'style="([^"]*)"', document))

    def collect(prop: str) -> list[str]:
        values = re.findall(r"(?<![\w-])%s:\s*([^;\"]+)" % re.escape(prop), styles)
        counts = collections.Counter(v.strip() for v in values)
        return [f"{value} (x{count})" for value, count in sorted(counts.items(), key=lambda kv: (-kv[1], kv[0]))]

    lines = [f"Prototype board: {title}", "", "Visible strings, in document order:"]
    lines += [f"  {i + 1:>3}. {s}" for i, s in enumerate(strings)]
    lines += ["", "Accessibility labels (aria-label):"] + [f"  - {s}" for s in labels] if labels else []
    lines += ["", "Colours used (hex, count):"]
    lines += [f"  {c} x{n}" for c, n in colours.most_common()]
    for prop in ("font-size", "font-weight", "height", "width", "border-radius", "gap", "padding"):
        lines += ["", f"{prop} values:"] + [f"  {v}" for v in collect(prop)]
    return "\n".join(lines) + "\n"


def write_index(entries: list[tuple[str, str, str]]) -> None:
    lines = [
        "# Prototype screens",
        "",
        "Unpacked from `Puriyum_prototype_screens.html` by `scripts/unpack_prototype.py`.",
        "Each `.html` is a static render of the board's default state (no scripts, no fonts;",
        "system fonts are used). Each `.txt` lists visible strings, hex colours and sizes.",
        "Boards 01 to 14 are Tamil-first; the `EN-` files are the English UI versions.",
        "",
        "| Board | File | Summary | Description |",
        "|---|---|---|---|",
    ]
    for title, stem, number in entries:
        lines.append(f"| {title} | `{stem}.html` | `{stem}.txt` | {DESCRIPTIONS[number]} |")
    (OUT_DIR / "INDEX.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    source = SOURCE.read_text(encoding="utf-8")
    manifest = json.loads(script_block("__bundler/manifest", source))
    order = json.loads(script_block("__bundler/page_order", source))
    titles = board_titles(json.loads(script_block("__bundler/template", source)))
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    entries = []
    for uuid in order:
        title = titles[uuid]
        stem, number = slugify(title)
        page = decode_entry(manifest[uuid])
        template = json.loads(script_block("__bundler/template", page))
        dc_match = re.search(r'<script type="text/x-dc"[^>]*>(.*?)</script>', template, re.S)
        vals = evaluate_vals(dc_match.group(1)) if dc_match else None
        document = build_document(title, template, vals)
        leftovers = re.findall(r"\{\{[^}]*\}\}", document)
        if leftovers:
            print(f"  {stem}: unresolved bindings {leftovers[:3]}", file=sys.stderr)
        (OUT_DIR / f"{stem}.html").write_text(document, encoding="utf-8")
        (OUT_DIR / f"{stem}.txt").write_text(summarize(title, document), encoding="utf-8")
        entries.append((title, stem, number))
        print(f"{title} -> {stem}.html")
    write_index(entries)
    print(f"Wrote {len(entries)} screens and INDEX.md to {OUT_DIR}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
