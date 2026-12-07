#!/usr/bin/env python3
"""
Step 2: Download verb conjugations from Softcatalà's conjugator and parse them.

  * Raw pages are cached in cache/softcatala/<verb>.html (404s as <verb>.404),
    so the script is resumable and re-running it only fetches missing verbs.
  * Parsed tables are written to build/conjugations.json:
        { "<infinitive>": { "verb": ..., "url": ..., "moods": [...],
                            "nonpersonal": [...], "definitions": [...] } }

Usage:
    python scripts/fetch_conjugations.py                  # all verbs in build/entries.json
    python scripts/fetch_conjugations.py anar fer ser     # just these verbs (also refreshes them)
    python scripts/fetch_conjugations.py --parse-only     # re-parse cache, no network
    python scripts/fetch_conjugations.py --refresh        # ignore cache, re-download everything
"""
import argparse
import json
import re
import sys
import time
import urllib.parse
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

import requests
from bs4 import BeautifulSoup

ROOT = Path(__file__).resolve().parent.parent
ENTRIES = ROOT / "build" / "entries.json"
CACHE = ROOT / "cache" / "softcatala"
OUT = ROOT / "build" / "conjugations.json"
URL = "https://www.softcatala.org/conjugador-de-verbs/verb/{}/"
HEADERS = {"User-Agent": "Mozilla/5.0 (personal Catalan study dictionary builder)"}

PERSONS = ["jo", "tu", "ell/ella/vostè", "nosaltres", "vosaltres", "ells/elles/vostès"]
PRONOMINAL = re.compile(r"(-se|-se'n|-s'hi|'s|'se'n)$")

# Headwords tagged "verb" that are not conjugatable infinitives
NOT_INFINITIVES = {"apar", "filtratge"}

# Infinitives that Softcatalà files under another spelling
ALIASES = {"ésser": ["ser"], "esser": ["ser"], "jaure": ["jeure"], "caber": ["cabre"], "tindre": ["tenir"], "vindre": ["venir"]}
ALIAS_RULES = [(r"aure$", "eure"), (r"aldre$", "aler"), (r"eixer$", "éixer")]


def candidates(verb):
    out = [verb] + ALIASES.get(verb, [])
    for pat, rep in ALIAS_RULES:
        alt = re.sub(pat, rep, verb)
        if alt != verb and alt not in out:
            out.append(alt)
    return out


def infinitive_key(headword: str) -> str:
    """'abstenir-se' -> 'abstenir' (Softcatalà conjugates the base verb)."""
    return PRONOMINAL.sub("", headword.strip().lower())


def verbs_from_entries():
    entries = json.load(open(ENTRIES, encoding="utf-8"))
    keys = []
    for e in entries:
        if any(b.get("pos") == "verb" for b in e["blocks"]):
            k = infinitive_key(e["headword"])
            if re.fullmatch(r"[a-zàèéíïòóúüç·]+", k) and k not in keys and k not in NOT_INFINITIVES:
                keys.append(k)
    return keys


# --------------------------------------------------------------------------
# Download
# --------------------------------------------------------------------------
def cache_paths(verb):
    return CACHE / f"{verb}.html", CACHE / f"{verb}.404"


def fetch(verb, session, refresh=False, delay=0.3, retries=3):
    html_p, nf_p = cache_paths(verb)
    if not refresh and (html_p.exists() or nf_p.exists()):
        return verb, "cached"
    status = "404"
    for cand in candidates(verb):
        url = URL.format(urllib.parse.quote(cand))
        for attempt in range(retries):
            try:
                r = session.get(url, headers=HEADERS, timeout=30)
                time.sleep(delay)
                if r.status_code == 404 or (r.ok and 'id="indicatiu"' not in r.text):
                    break  # not found (Softcatalà also serves soft-404 pages with status 200)
                r.raise_for_status()
                html_p.write_text(r.text, encoding="utf-8")
                nf_p.unlink(missing_ok=True)
                return verb, "ok" if cand == verb else f"ok (as {cand})"
            except requests.RequestException as ex:
                status = f"error: {ex}"
                time.sleep(2 * (attempt + 1))
        else:
            return verb, status  # network errors: don't cache, retry next run
    nf_p.write_text("404")
    html_p.unlink(missing_ok=True)
    return verb, "404"


# --------------------------------------------------------------------------
# Parse
# --------------------------------------------------------------------------
def parse_cell(td):
    """'anem, anam<span class="variant"> (bal.)</span>' ->
    [{"form": "anem"}, {"form": "anam", "variant": "bal."}]"""
    forms = []
    # Walk children: text nodes carry forms, span.variant annotates the previous one
    buf = ""
    items = []
    for node in td.children:
        if getattr(node, "name", None) == "span" and "variant" in (node.get("class") or []):
            items.append(("text", buf))
            buf = ""
            items.append(("variant", node.get_text(" ", strip=True).strip("() ")))
        else:
            buf += node.get_text(" ") if hasattr(node, "get_text") else str(node)
    items.append(("text", buf))
    for kind, val in items:
        if kind == "text":
            for part in val.split(","):
                part = re.sub(r"\s+", " ", part.replace("\xa0", " ")).strip()
                if part:
                    forms.append({"form": part})
        elif kind == "variant" and forms:
            forms[-1]["variant"] = val
    return forms


def parse_page(verb, html):
    soup = BeautifulSoup(html, "html.parser")
    data = {"verb": verb, "url": URL.format(urllib.parse.quote(verb)), "moods": [],
            "nonpersonal": [], "definitions": []}
    h3 = soup.select_one("#conjugador-verb-caixa h3")
    if h3:
        data["verb"] = h3.get_text(strip=True)
    canon = soup.find("link", rel="canonical")
    if canon and canon.get("href"):
        data["url"] = canon["href"]
    for mood_id in ("indicatiu", "subjuntiu", "imperatiu"):
        div = soup.find("div", id=mood_id)
        if not div:
            continue
        mood = {"id": mood_id, "title": div.find("h4").get_text(strip=True), "tenses": []}
        for panel in div.select("div.panel"):
            name = panel.select_one(".panel-heading").get_text(strip=True)
            rows = [parse_cell(td) for td in panel.select("table td")]
            mood["tenses"].append({"name": name, "persons": PERSONS[:len(rows)], "forms": rows})
        data["moods"].append(mood)
    np_div = soup.find("div", id="nopersonals")
    if np_div:
        for tr in np_div.select("table tr"):
            th, td = tr.find("th"), tr.find("td")
            if th and td:
                data["nonpersonal"].append({"name": th.get_text(strip=True), "forms": parse_cell(td)})
    def_div = soup.find("div", id="definicions")
    if def_div and def_div.find("ol"):
        for li in def_div.find("ol").find_all("li", recursive=False):
            txt = li.get_text(" ", strip=True)
            nxt = li.find_next_sibling()
            examples = []
            if nxt is not None and nxt.name == "dl":
                examples = [dd.get_text(" ", strip=True) for dd in nxt.find_all("dd")]
            data["definitions"].append({"text": txt, "examples": examples} if examples else {"text": txt})
    return data


def parse_cache(verbs=None):
    out = {}
    files = sorted(CACHE.glob("*.html"))
    for p in files:
        verb = p.stem
        if verbs is not None and verb not in verbs:
            continue
        try:
            out[verb] = parse_page(verb, p.read_text(encoding="utf-8"))
        except Exception as ex:  # keep going, report
            print(f"  parse error {verb}: {ex}", file=sys.stderr)
    return out


# --------------------------------------------------------------------------
# Fallback for verbs Softcatalà doesn't have: derive from a model verb
# --------------------------------------------------------------------------
def common_suffix(a, b):
    n = 0
    while n < min(len(a), len(b)) and a[-1 - n] == b[-1 - n]:
        n += 1
    return n


def generate_from_model(verb, conj, min_suffix=4):
    """Conjugate `verb` like the known verb sharing the longest ending
    (eradicar <- educar-like '-icar' verb, deconstruir <- construir).
    Only the last word of each form is changed, so auxiliaries stay intact."""
    best = max(conj, key=lambda m: (common_suffix(verb, m), -len(m)), default=None)
    if best is None or common_suffix(verb, best) < min(min_suffix, len(best)):
        return None
    n = common_suffix(verb, best)
    mp, tp = best[: len(best) - n], verb[: len(verb) - n]

    def tr(form):
        words = form.split(" ")
        if not words[-1].startswith(mp):
            return None
        words[-1] = tp + words[-1][len(mp):]
        return " ".join(words)

    def tr_cell(cell):
        out = []
        for f in cell:
            nf = tr(f["form"])
            if nf is None:
                return None
            out.append({**f, "form": nf})
        return out

    src = conj[best]
    data = {"verb": verb, "url": None, "generated_from": best, "moods": [], "nonpersonal": [], "definitions": []}
    for mood in src["moods"]:
        tenses = []
        for t in mood["tenses"]:
            rows = [tr_cell(c) for c in t["forms"]]
            if any(r is None for r in rows):
                return None
            tenses.append({**t, "forms": rows})
        data["moods"].append({**mood, "tenses": tenses})
    for np in src["nonpersonal"]:
        forms = tr_cell(np["forms"])
        if forms is None:
            return None
        data["nonpersonal"].append({**np, "forms": forms})
    return data


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("verbs", nargs="*", help="specific infinitives to (re)fetch")
    ap.add_argument("--parse-only", action="store_true", help="don't download, just parse the cache")
    ap.add_argument("--refresh", action="store_true", help="re-download even if cached")
    ap.add_argument("--workers", type=int, default=3)
    ap.add_argument("--delay", type=float, default=0.3, help="seconds to wait after each request per worker")
    args = ap.parse_args()

    CACHE.mkdir(parents=True, exist_ok=True)
    verbs = [infinitive_key(v) for v in args.verbs] or verbs_from_entries()
    refresh = args.refresh or bool(args.verbs)

    if not args.parse_only:
        todo = [v for v in verbs if refresh or not any(p.exists() for p in cache_paths(v))]
        print(f"{len(verbs)} verbs, {len(todo)} to download")
        stats = {}
        with requests.Session() as s, ThreadPoolExecutor(args.workers) as pool:
            futs = [pool.submit(fetch, v, s, refresh, args.delay) for v in todo]
            for i, f in enumerate(as_completed(futs), 1):
                verb, status = f.result()
                key = status.split(":")[0]
                stats[key] = stats.get(key, 0) + 1
                if key not in ("ok", "cached"):
                    print(f"  {verb}: {status}")
                if i % 100 == 0:
                    print(f"  {i}/{len(todo)} {stats}", flush=True)
        print("download:", stats)

    conj = parse_cache()
    generated = []
    if ENTRIES.exists():
        for v in verbs_from_entries():
            if v not in conj:
                g = generate_from_model(v, {k: c for k, c in conj.items() if not c.get("generated_from")})
                if g:
                    conj[v] = g
                    generated.append(f"{v} (like {g['generated_from']})")
    if generated:
        print(f"Generated {len(generated)} conjugations from model verbs: {', '.join(generated)}")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(conj, f, ensure_ascii=False)
    missing = [v for v in verbs_from_entries() if v not in conj] if ENTRIES.exists() else []
    print(f"Parsed {len(conj)} conjugations -> {OUT}  (missing from Softcatalà: {len(missing)})")
    if missing:
        (ROOT / "build" / "missing_conjugations.txt").write_text("\n".join(missing) + "\n")


if __name__ == "__main__":
    main()
