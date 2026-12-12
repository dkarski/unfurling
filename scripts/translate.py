#!/usr/bin/env python3
"""One source of truth for an Ink app's texts on Android (and on WEB when the app has a WEB repo), machine translation
and file generation. Lives in ink-app-template (scripts/); process: docs/i18n/LOCALIZATION.md.

The English texts live where the apps read them (APK values/strings.xml, WEB src/i18n/messages/en.json, if there is a
WEB repo next to the app: ../<app>-web, or INK_WEB). This tool joins them into one catalog, translates each text once, and writes the result back as values-*/strings.xml (APK)
and messages/<locale>.json (WEB). Standard library only.

  translate.py catalog              build docs/i18n/catalog.json from the current English texts of both platforms
  translate.py reuse                copy approved translations of identical texts from the sibling apps (no API)
  translate.py brief TAG [--out F]  the translator's brief: rules, glossary and the texts still missing or changed
  translate.py import TAG FILE.json store the translation (JSON {id: text}) made from that brief, validated
  translate.py generate [TAG...]    write the APK and WEB files for languages whose translation is complete (default: all)
  translate.py check [TAG...] [--quality]  validate stored translations; --quality lists suspicious ones (script, English left, length)
  translate.py status [--strict]    per language: translated, stale (English changed) and missing texts; --strict fails on stale
  translate.py lint                 is the app ready to be translated? (placeholders, en/pl parity, hard-coded text)

Catalog ids: the APK string name when the text exists in the APK, else "web:" + the first WEB key. A text is shared
when the English is identical after placeholders are normalized; the translation is then made once for both.
Stored translations: docs/i18n/translations/<tag>.json; "hashes" records the English each text was made from, so a
changed English text is translated again and nothing else is touched.
Translations are machine output and NOT linguistically reviewed.
"""
import argparse
import hashlib
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
I18N = ROOT / "docs/i18n"
TRANS = I18N / "translations"
CATALOG = I18N / "catalog.json"
LANGS = I18N / "languages.json"
GLOSSARY = I18N / "glossary.json"
APP = ROOT.name.replace("-apk-e", "")
WEB = Path(os.environ.get("INK_WEB") or os.environ.get("UNFURLING_WEB") or ROOT.parent / (APP + "-web"))
HAS_WEB = (WEB / "src/i18n/messages/en.json").exists()
SHORT_FILE = ROOT / "scripts/i18n_short_labels.txt"
SIBLINGS = sorted(p.name for p in ROOT.parent.glob("ink-*-apk-e") if p != ROOT) + ["ink-app-template"]
SPECIAL = {"he": "iw", "id": "in", "zh-Hans": "b+zh+Hans", "zh-Hant": "b+zh+Hant", "fil": "b+fil"}

# CLDR cardinal plural categories per language (languages without an entry use one + other).
_P = {
    ("other",): "id ms vi th lo my km zh-Hans zh-Hant ja ko",
    ("one", "few", "many", "other"): "pl ru uk be lt cs sk",
    ("one", "two", "few", "other"): "sl",
    ("one", "few", "other"): "hr sr ro bs",
    ("one", "two", "other"): "he",
    ("zero", "one", "other"): "lv",
    ("one", "many", "other"): "it pt es fr ca",
}
PLURALS = {tag: cats for cats, tags in _P.items() for tag in tags.split()}


def plural_categories(tag):
    return PLURALS.get(tag, ("one", "other"))


# ---------------------------------------------------------------- reading the sources

def android_unescape(s):
    out, i = [], 0
    while i < len(s):
        c = s[i]
        if c == "\\" and i + 1 < len(s):
            n = s[i + 1]
            if n == "u" and re.fullmatch(r"[0-9a-fA-F]{4}", s[i + 2:i + 6]):
                out.append(chr(int(s[i + 2:i + 6], 16)))
                i += 6
                continue
            out.append({"n": "\n", "t": "\t"}.get(n, n))
            i += 2
            continue
        out.append(c)
        i += 1
    text = "".join(out)
    return text[1:-1] if len(text) > 1 and text[0] == '"' and text[-1] == '"' else text


def android_escape(s):
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return "\\" + s if s[:1] in ("@", "?") else s


def read_apk(path):
    """name -> text (unescaped) for strings and {quantity: text} for plurals, in file order."""
    out = {}
    for el in ET.parse(path).getroot():
        if el.get("translatable") == "false":
            continue
        if el.tag == "string":
            out[el.get("name")] = android_unescape("".join(el.itertext()))
        elif el.tag == "plurals":
            out[el.get("name")] = {i.get("quantity"): android_unescape("".join(i.itertext())) for i in el.iter("item")}
    return out


def flatten(tree, prefix=""):
    out = {}
    for k, v in tree.items():
        out.update(flatten(v, f"{prefix}{k}.") if isinstance(v, dict) else {f"{prefix}{k}": v})
    return out


def unflatten_like(model, flat, prefix=""):
    return {k: unflatten_like(v, flat, f"{prefix}{k}.") if isinstance(v, dict) else flat[f"{prefix}{k}"]
            for k, v in model.items()}


APK_PH = re.compile(r"%(?:(\d+)\$)?([sd])")
WEB_PH = re.compile(r"\{(\w+)\}")
ICU_HEAD = re.compile(r"\{(\w+),\s*plural,")
TAG = re.compile(r"</?[a-z]+>")


def tokenize_apk(text):
    """-> (canonical text with {1}.. in order of first appearance, [placeholder specs])."""
    seq, order = [], {}

    def sub(m):
        key = m.group(1) or f"#{len(order) + 1}"
        if key not in order:
            order[key] = len(order) + 1
            seq.append(m.group(0))
        return "{%d}" % order[key]
    return APK_PH.sub(sub, text.replace("%%", "\x00")).replace("\x00", "%"), seq


def tokenize_web(text):
    names = {}

    def sub(m):
        names.setdefault(m.group(1), len(names) + 1)
        return "{%d}" % names[m.group(1)]
    return WEB_PH.sub(sub, text), list(names)


def render_apk(canon, spec):
    """Canonical text -> Android text. Placeholders keep the form of the English source (%1$s or %s); a plain %s that
    the translation moved or repeated becomes positional."""
    text = canon.replace("%", "%%")

    def sub(m):
        n = int(m.group(1))
        original = spec[n - 1]
        if "$" in original or len(spec) == 1 and canon.count("{1}") == 1:
            return original
        return f"%{n}${original[-1]}"
    return re.sub(r"\{(\d+)\}", sub, text)


def render_web(canon, names):
    return re.sub(r"\{(\d+)\}", lambda m: "{%s}" % names[int(m.group(1)) - 1], canon)


def sha(text):
    return hashlib.sha256(text.encode()).hexdigest()[:16]


# ---------------------------------------------------------------- catalog

def short_keys():
    if not SHORT_FILE.exists():
        return set()
    return {l.split("#")[0].strip() for l in SHORT_FILE.read_text(encoding="utf-8").splitlines()} - {""}


def build_catalog():
    apk_en, apk_pl = read_apk(RES / "values/strings.xml"), read_apk(RES / "values-pl/strings.xml")
    web_en = flatten(json.loads((WEB / "src/i18n/messages/en.json").read_text(encoding="utf-8"))) if HAS_WEB else {}
    web_pl = flatten(json.loads((WEB / "src/i18n/messages/pl.json").read_text(encoding="utf-8"))) if HAS_WEB else {}
    short = short_keys()
    entries, by_text = {}, {}
    for key, en in apk_en.items():
        if isinstance(en, dict):
            canon = {q: tokenize_apk(t)[0] for q, t in en.items()}
            spec = tokenize_apk(en["other"])[1]
            entries[key] = {"id": key, "kind": "plurals", "apk": key, "web": [], "en": canon, "apkSpec": spec,
                            "pl": {q: tokenize_apk(t)[0] for q, t in apk_pl.get(key, {}).items()}}
            continue
        canon, spec = tokenize_apk(en)
        entries[key] = {"id": key, "kind": "string", "apk": key, "web": [], "en": canon, "pl": tokenize_apk(apk_pl[key])[0],
                        "apkSpec": spec, "short": key in short}
        by_text.setdefault((canon, entries[key]["pl"]), key)
    for key, en in web_en.items():
        if ICU_HEAD.search(en):
            entries["web:" + key] = {"id": "web:" + key, "kind": "icu", "apk": None, "web": [key], "en": en, "pl": web_pl[key]}
            continue
        canon, names = tokenize_web(en)
        pl_canon, pl_names = tokenize_web(web_pl[key])
        host = by_text.get((canon, pl_canon))
        if host:
            e = entries[host]
            if e.get("webArgs", names) == names and (not e["apk"] or len(e["apkSpec"]) == len(names)):
                e["web"].append(key)
                e.setdefault("webArgs", names)
            else:  # same text but different arguments: keep apart
                host = None
        if not host:
            nid = "web:" + key
            entries[nid] = {"id": nid, "kind": "string", "apk": None, "web": [key], "en": canon, "pl": pl_canon, "webArgs": names}
            by_text.setdefault((canon, pl_canon), nid)
    for e in entries.values():
        e["hash"] = sha(json.dumps(e["en"], sort_keys=True, ensure_ascii=False))
    return entries


def cmd_catalog(_):
    entries = build_catalog()
    CATALOG.write_text(json.dumps({"note": "Generated by scripts/translate.py catalog; do not edit.", "entries": list(entries.values())},
                                  ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    both = sum(1 for e in entries.values() if e["apk"] and e["web"])
    apk_only = sum(1 for e in entries.values() if e["apk"] and not e["web"])
    web_only = sum(1 for e in entries.values() if not e["apk"])
    print(f"{len(entries)} texts to translate: {both} shared, {apk_only} APK only, {web_only} WEB only")
    return 0


def load_catalog():
    if not CATALOG.exists():
        sys.exit("no catalog: run translate.py catalog")
    return {e["id"]: e for e in json.loads(CATALOG.read_text(encoding="utf-8"))["entries"]}


# ---------------------------------------------------------------- translations store and validation

def load_lang(tag):
    p = TRANS / f"{tag}.json"
    if p.exists():
        return json.loads(p.read_text(encoding="utf-8"))
    return {"tag": tag, "texts": {}, "hashes": {}, "provenance": {}}


def save_lang(data):
    TRANS.mkdir(parents=True, exist_ok=True)
    (TRANS / f"{data['tag']}.json").write_text(json.dumps(data, ensure_ascii=False, indent=1, sort_keys=True) + "\n", encoding="utf-8")


def icu_categories(text):
    cats = []
    for m in ICU_HEAD.finditer(text):
        depth, i, found = 1, m.end(), []
        while i < len(text) and depth:
            if text[i] == "{":
                depth += 1
            elif text[i] == "}":
                depth -= 1
            elif depth == 1:
                mm = re.match(r"\s*(=\d+|\w+)\s*\{", text[i:])
                if mm and (i == m.end() or text[i - 1] in " }"):
                    found.append(mm.group(1))
                    depth += 1
                    i += mm.end() - 1
            i += 1
        cats.append(found)
    return cats


def balanced(text):
    depth = 0
    for c in text:
        depth += (c == "{") - (c == "}")
        if depth < 0:
            return False
    return depth == 0


def problems(entry, tag, text):
    """Error strings for one translated text (str or {category: str})."""
    if entry["kind"] == "plurals":
        need = set(plural_categories(tag))
        if not isinstance(text, dict) or set(text) != need:
            return [f"plural categories {sorted(text) if isinstance(text, dict) else text} != {sorted(need)}"]
        return [f"{q}: {p}" for q, t in text.items() for p in problems({**entry, "kind": "string", "en": entry["en"]["other"]}, tag, t)]
    if not isinstance(text, str) or not text.strip():
        return ["empty"]
    out = []
    if entry["kind"] == "icu":
        if not balanced(text):
            out.append("unbalanced braces")
        args = lambda s: sorted(set(re.findall(r"\{(\w+)[,}]", s)))
        if args(text) != args(entry["en"]):
            out.append(f"ICU arguments {args(text)} != {args(entry['en'])}")
        allowed = set(plural_categories(tag)) | {"other"}
        for found in icu_categories(text):
            if "other" not in found:
                out.append("plural without 'other'")
            out += [f"plural category {c} not used by {tag}" for c in found if not c.startswith("=") and c not in allowed]
    else:
        if sorted(re.findall(r"\{\d+\}", text)) != sorted(re.findall(r"\{\d+\}", entry["en"])):
            out.append("placeholders differ from English")
    if sorted(TAG.findall(text)) != sorted(TAG.findall(entry["en"])):
        out.append("tags differ from English")
    if re.findall(r"_{3,}", text) != re.findall(r"_{3,}", entry["en"]):
        out.append("writing lines (____) differ from English")
    if entry["apk"] and entry["kind"] == "string" and text[:1] in ("@", "?"):
        out.append("starts with @ or ?")
    en = entry["en"]
    if entry.get("short") and len(text) > max(2 * len(en), len(en) + 10):
        out.append(f"long label ({len(text)} chars vs {len(en)})")
    return out


def needs_work(entries, data):
    return [i for i, e in entries.items() if i not in data["texts"] or data["hashes"].get(i) != e["hash"]]


# ---------------------------------------------------------------- reuse from sibling apps

def cmd_reuse(args):
    entries = load_catalog()
    langs = [l["tag"] for l in json.loads(LANGS.read_text(encoding="utf-8")) if l["tag"] not in ("en", "pl")]
    own = {i: e for i, e in entries.items() if e["kind"] == "string" and e["apk"]}
    total = 0
    for sib in SIBLINGS:
        base = ROOT.parent / sib / "app/src/main/res"
        if not (base / "values/strings.xml").exists():
            continue
        src_en = read_apk(base / "values/strings.xml")
        by_text = {}
        for k, v in src_en.items():
            if isinstance(v, str):
                by_text.setdefault(tokenize_apk(v)[0], []).append(k)
        for tag in langs:
            folder = "values-" + SPECIAL.get(tag, tag)
            path = base / folder / "strings.xml"
            if not path.exists():
                continue
            tr = read_apk(path)
            data = load_lang(tag)
            for i, e in own.items():
                if i in data["texts"] and data["hashes"].get(i) == e["hash"]:
                    continue
                for k in by_text.get(e["en"], []):
                    v = tr.get(k)
                    if isinstance(v, str) and v.strip() and not problems(e, tag, tokenize_apk(v)[0]):
                        data["texts"][i] = tokenize_apk(v)[0]
                        data["hashes"][i] = e["hash"]
                        data["provenance"][i] = f"reuse:{sib}/{k}"
                        total += 1
                        break
            save_lang(data)
    print(f"reused {total} translations from {', '.join(SIBLINGS)}")
    return 0


# ---------------------------------------------------------------- machine translation

def prompt_for(entries, tag, lang):
    glossary = json.loads(GLOSSARY.read_text(encoding="utf-8"))
    cats = plural_categories(tag)
    items = {}
    for i, e in entries:
        items[i] = {"en": e["en"], "pl_context": e["pl"], **({"max_chars": max(2 * len(e["en"]), len(e["en"]) + 10), "short_label": True} if e.get("short") else {}),
                    **({"kind": "plurals", "needs_categories": list(cats)} if e["kind"] == "plurals" else {}),
                    **({"kind": "icu_message"} if e["kind"] == "icu" else {})}
    app = glossary.get("app", {})
    about = f"{app.get('name', APP)}, {app['description']}" if app.get("description") else app.get("name", APP)
    return f"""Translate the user-interface texts of {about}, from English into {lang['englishName']} ({lang['nativeName']}, BCP 47 tag {tag}).

Rules:
- Return ONLY one JSON object: {{"<id>": "<translation>" , ...}} with exactly the ids you were given.
- Keep every placeholder token ({{1}}, {{2}}, ...) exactly. Keep tags such as <nw>...</nw> and runs of underscores exactly.
- Items of kind "icu_message" are ICU MessageFormat: keep every argument name and the structure `{{name, plural, ...}}`; write the plural branches with exactly the CLDR categories of {lang['englishName']}: {', '.join(cats)} (always including other); '#' is the number.
- Items of kind "plurals": the value is an object with exactly the keys {', '.join(cats)}; use {{1}} for the number.
- "pl_context" is the approved Polish version: use it to understand meaning, never translate from it.
- Short labels (button, tab, weekday initials) must stay short: respect max_chars.
- Names that stay as written: {', '.join(glossary['keep'])}.
- Use these terms consistently: {json.dumps(glossary['terms'], ensure_ascii=False)}
- Style: {' '.join(glossary['style'])}
- Write natural text for native speakers, correct script and punctuation for {lang['englishName']}.

Texts:
{json.dumps(items, ensure_ascii=False, indent=1)}"""


def cmd_brief(args):
    """Brief for whoever translates (a session or a subagent): rules, glossary and the texts still missing or changed."""
    entries = load_catalog()
    langs = {l["tag"]: l for l in json.loads(LANGS.read_text(encoding="utf-8"))}
    tag = args.tag
    todo = needs_work(entries, load_lang(tag))
    if not todo:
        print(f"{tag}: nothing to translate", file=sys.stderr)
        return 0
    text = prompt_for([(i, entries[i]) for i in todo], tag, langs[tag])
    if args.out:
        Path(args.out).write_text(text + "\n", encoding="utf-8")
        print(f"{tag}: brief for {len(todo)} texts in {args.out}")
    else:
        print(text)
    return 0


# ---------------------------------------------------------------- generating files

def apk_xml(tag, entries, data):
    en = (RES / "values/strings.xml").read_text(encoding="utf-8")
    lines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
    for el in ET.parse(RES / "values/strings.xml").getroot():
        name = el.get("name")
        if el.tag not in ("string", "plurals") or el.get("translatable") == "false" or name not in entries:
            continue
        e, text = entries[name], data["texts"][name]
        if el.tag == "plurals":
            lines.append(f'    <plurals name="{name}">')
            for q in ("zero", "one", "two", "few", "many", "other"):
                if q in text:
                    lines.append(f'        <item quantity="{q}">{android_escape(render_apk(text[q], e["apkSpec"]))}</item>')
            lines.append("    </plurals>")
        else:
            lines.append(f'    <string name="{name}">{android_escape(render_apk(text, e["apkSpec"]))}</string>')
    lines.append("</resources>")
    return "\n".join(lines) + "\n"


def register(entries, langs):
    """Offer every complete language: AppLanguage.kt, resourceConfigurations (APK) and routing.locales (WEB)."""
    if not any(TRANS.glob("*.json")):
        return  # nothing translated yet: leave the offered languages as they are
    done = [l for l in langs if l["tag"] in ("en", "pl") or not needs_work(entries, load_lang(l["tag"]))]
    kt = next((ROOT / "app/src/main/java").rglob("AppLanguage.kt"))
    text = kt.read_text(encoding="utf-8")

    def block(items):
        return "listOf(\n" + "".join(f'        AppLanguage("{l["tag"]}", "{l["nativeName"]}", "{l["englishName"]}"),\n' for l in items) + "    )"
    text = re.sub(r"(val system: List<AppLanguage> = )listOf\(.*?\n    \)", lambda m: m.group(1) + block([l for l in done if l["system"]]), text, flags=re.S)
    more = [l for l in done if not l["system"]]
    text = re.sub(r"(val more: List<AppLanguage> = )(?:emptyList\(\)|listOf\(.*?\n    \))", lambda m: m.group(1) + (block(more) if more else "emptyList()"), text, flags=re.S)
    kt.write_text(text, encoding="utf-8")
    gradle = ROOT / "app/build.gradle.kts"
    text = gradle.read_text(encoding="utf-8")
    pseudo = re.findall(r'"([a-z]{2}-r(?:XA|XB))"', "".join(re.findall(r"resourceConfigurations \+= listOf\(([^)]*)\)", text)))  # kept: debug pseudo-locales
    quals = ", ".join(f'"{q}"' for q in [SPECIAL.get(l["tag"], l["tag"]) for l in done] + pseudo)
    gradle.write_text(re.sub(r"resourceConfigurations \+= listOf\([^)]*\)", f"resourceConfigurations += listOf({quals})", text), encoding="utf-8")
    routing = WEB / "src/i18n/routing.ts"
    if HAS_WEB and routing.exists():
        r = re.sub(r"locales: \[[^\]]*\]", "locales: [\n" + "".join(f'    "{l["webLocale"]}",\n' for l in done) + "  ]", routing.read_text(encoding="utf-8"))
        routing.write_text(r, encoding="utf-8")
    print("offered languages:", ", ".join(l["tag"] for l in done))


def cmd_generate(args):
    entries = load_catalog()
    langs = {l["tag"]: l for l in json.loads(LANGS.read_text(encoding="utf-8"))}
    web_model = json.loads((WEB / "src/i18n/messages/en.json").read_text(encoding="utf-8")) if HAS_WEB else None
    for tag in args.tags or [t for t in langs if t not in ("en", "pl")]:
        if tag in ("en", "pl"):
            print(f"{tag}: hand-written and approved, not generated")
            continue
        data = load_lang(tag)
        todo = needs_work(entries, data)
        if todo:
            print(f"{tag}: {len(todo)} texts are not translated yet; skipped (first: {', '.join(todo[:5])})")
            continue
        folder = RES / ("values-" + SPECIAL.get(tag, tag))
        folder.mkdir(exist_ok=True)
        (folder / "strings.xml").write_text(apk_xml(tag, {i: e for i, e in entries.items() if e["apk"]}, data), encoding="utf-8")
        if not HAS_WEB:
            print(f"{tag}: wrote {folder.relative_to(ROOT)}/strings.xml")
            continue
        flat = {}
        for i, e in entries.items():
            for wk in e["web"]:
                t = data["texts"][i]
                flat[wk] = render_web(t, e["webArgs"]) if e["kind"] == "string" else t
        out = WEB / "src/i18n/messages" / f"{langs[tag]['webLocale']}.json"
        out.write_text(json.dumps(unflatten_like(web_model, flat), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"{tag}: wrote {folder.relative_to(ROOT)}/strings.xml and {out.name}")
    register(entries, list(langs.values()))
    return 0


SCRIPTS = {  # the letters a language is written in, for the "left in English / wrong script" check
    "ru uk be bg sr mk kk ky mn": "\u0400-\u04ff", "el": "\u0370-\u03ff\u1f00-\u1fff", "he": "\u0590-\u05ff",
    "fa ur": "\u0600-\u06ff\u0750-\u077f", "ne mr hi": "\u0900-\u097f", "pa": "\u0a00-\u0a7f", "gu": "\u0a80-\u0aff",
    "ta": "\u0b80-\u0bff", "te": "\u0c00-\u0c7f", "kn": "\u0c80-\u0cff", "ml": "\u0d00-\u0d7f", "si": "\u0d80-\u0dff",
    "th": "\u0e00-\u0e7f", "lo": "\u0e80-\u0eff", "my": "\u1000-\u109f", "km": "\u1780-\u17ff", "ka": "\u10a0-\u10ff\u1c90-\u1cbf",
    "zh-Hans zh-Hant": "\u4e00-\u9fff", "ja": "\u3040-\u30ff\u4e00-\u9fff", "ko": "\uac00-\ud7af\u1100-\u11ff",
}
SCRIPT_OF = {tag: rng for tags, rng in SCRIPTS.items() for tag in tags.split()}


def quality(entry, tag, text, keep):
    """Warnings, not errors: a translation can pass every technical check and still be wrong. These find the cheap cases:
    English left in a non-Latin language, a long text identical to the English, a length far from the English."""
    if entry["kind"] != "string":
        return []
    en = entry["en"]
    plain = lambda t: re.sub(r"\s+", " ", TAG.sub(" ", re.sub(r"\{\w+\}|_{3,}", " ", t))).strip()
    body, en_body = plain(text), plain(en)
    for word in keep:
        body = body.replace(word, " ")
    out = []
    rng = SCRIPT_OF.get(tag)
    if rng:
        own = len(re.findall(f"[{rng}]", body))
        latin = len(re.findall(r"[A-Za-z]", body))
        if latin >= 4 and latin > own:
            out.append(f"mostly Latin letters in a {tag} text (English left?)")
    if len(en_body) >= 12 and body == en_body and tag not in ("en",):
        out.append("identical to the English")
    if len(en_body) >= 25:
        ratio = len(body) / len(en_body)
        low = 0.15 if tag in ("zh-Hans", "zh-Hant", "ja", "ko") else 0.3
        if ratio > 3.0 or ratio < low:
            out.append(f"length {len(body)} vs English {len(en_body)}")
    return out


def cmd_check(args):
    entries = load_catalog()
    tags = args.tags or [p.stem for p in sorted(TRANS.glob("*.json"))]
    glossary = json.loads(GLOSSARY.read_text(encoding="utf-8")) if GLOSSARY.exists() else {}
    keep, verbatim = glossary.get("keep", []), set(glossary.get("verbatim", []))
    bad = warned = 0
    for tag in tags:
        data = load_lang(tag)
        for i, t in data["texts"].items():
            if i not in entries:
                continue
            for p in problems(entries[i], tag, t):
                print(f"ERROR {tag}/{i}: {p}")
                bad += 1
            if tag not in ("en", "pl") and i not in verbatim and data["provenance"].get(i, "").split(":")[0] != "approved":
                for w in quality(entries[i], tag, t, keep):
                    warned += 1
                    if args.quality:
                        print(f"WARN  {tag}/{i}: {w}")
    print(f"{len(tags)} languages checked: {bad} errors, {warned} quality warnings" + ("" if args.quality or not warned else " (--quality lists them)"))
    return 1 if bad else 0


def cmd_lint(_):
    """Is the app ready to be translated? Checks the English sources before any translation is made."""
    issues = []
    en, pl = RES / "values/strings.xml", RES / "values-pl/strings.xml"
    en_keys, pl_keys = read_apk(en), read_apk(pl) if pl.exists() else {}
    for key, text in en_keys.items():
        texts = text.values() if isinstance(text, dict) else [text]
        for t in texts:
            if len(re.findall(r"%(?!\d+\$)[sd]", t)) >= 2:
                issues.append(f"{key}: several unnumbered placeholders; use %1$s, %2$s so translations can reorder them")
            if len(t) > 300:
                issues.append(f"{key}: {len(t)} characters; long texts translate and fit worse (split or shorten?)")
    issues += [f"{k}: missing from values-pl (English and Polish go together)" for k in en_keys if k not in pl_keys]
    issues += [f"{k}: in values-pl but not in values" for k in pl_keys if k not in en_keys]
    short = short_keys()
    issues += [f"i18n_short_labels.txt: {k} is not a string" for k in sorted(short - set(en_keys))]
    java = ROOT / "app/src/main/java"
    for f in sorted(java.rglob("*.kt")) if java.exists() else []:
        for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            if re.search(r"""\b(?:Text|contentDescription\s*=)\s*\(?\s*"[A-Z][a-z]{2,}""", line) and "@Preview" not in line and "/debug/" not in str(f):
                issues.append(f"{f.relative_to(ROOT)}:{n}: hard-coded text? {line.strip()[:80]}")
    if HAS_WEB:
        web_en = flatten(json.loads((WEB / "src/i18n/messages/en.json").read_text(encoding="utf-8")))
        web_pl = flatten(json.loads((WEB / "src/i18n/messages/pl.json").read_text(encoding="utf-8")))
        issues += [f"web:{k}: missing from pl.json" for k in web_en if k not in web_pl]
        issues += [f"web:{k}: unbalanced braces" for k, t in web_en.items() if not balanced(t)]
    for i in issues:
        print("LINT", i)
    print(f"{len(issues)} issues")
    return 1 if issues else 0


def cmd_import(args):
    """Store translations made outside the API (e.g. by Claude in a session): a JSON file {id: text}. Same validation."""
    entries = load_catalog()
    got = json.loads(Path(args.file).read_text(encoding="utf-8"))
    data = load_lang(args.tag)
    bad = 0
    for i, text in got.items():
        if i not in entries:
            print(f"{args.tag}/{i}: unknown id")
            bad += 1
            continue
        errs = problems(entries[i], args.tag, text)
        if errs:
            print(f"{args.tag}/{i}: {'; '.join(errs)}")
            bad += 1
            continue
        data["texts"][i], data["hashes"][i], data["provenance"][i] = text, entries[i]["hash"], args.source
    save_lang(data)
    print(f"{args.tag}: {len(entries) - len(needs_work(entries, data))}/{len(entries)} translated, {bad} rejected")
    return 1 if bad else 0


def cmd_status(args):
    entries = load_catalog()
    stale_total = 0
    for l in json.loads(LANGS.read_text(encoding="utf-8")):
        if l["tag"] == "en":
            continue
        data = load_lang(l["tag"])
        todo = needs_work(entries, data)
        stale = [i for i in todo if i in data["texts"]]  # translated from an English text that has changed since
        missing = len(todo) - len(stale)
        stale_total += len(stale)
        src = {}
        for p in data["provenance"].values():
            src[p.split(":")[0]] = src.get(p.split(":")[0], 0) + 1
        print(f"{l['tag']:8} {len(entries) - len(todo):4}/{len(entries)}  stale {len(stale):3}  missing {missing:3}  {src or ''}")
    if args.strict and stale_total:
        print(f"{stale_total} translations are out of date: run translate.py brief TAG for the language, then import")
        return 1
    return 0


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    for name, fn in (("catalog", cmd_catalog), ("reuse", cmd_reuse), ("lint", cmd_lint)):
        sub.add_parser(name).set_defaults(fn=fn)
    st = sub.add_parser("status")
    st.add_argument("--strict", action="store_true")
    st.set_defaults(fn=cmd_status)
    for name, fn in (("generate", cmd_generate), ("check", cmd_check)):
        p = sub.add_parser(name)
        p.add_argument("tags", nargs="*")
        if name == "check":
            p.add_argument("--quality", action="store_true")
        p.set_defaults(fn=fn)
    brief = sub.add_parser("brief")
    brief.add_argument("tag")
    brief.add_argument("--out")
    brief.set_defaults(fn=cmd_brief)
    imp = sub.add_parser("import")
    imp.add_argument("tag")
    imp.add_argument("file")
    imp.add_argument("--source", default="mt:claude-session")
    imp.set_defaults(fn=cmd_import)
    args = ap.parse_args()
    return args.fn(args)


if __name__ == "__main__":
    sys.exit(main())
