#!/usr/bin/env python3
"""
Step 3: Build the SQLite database shipped inside the Android app.

Inputs:
    build/entries.json        (scripts/parse_pdf.py)
    build/conjugations.json   (scripts/fetch_conjugations.py)
    extra_tabs/*.json|*.csv   (optional: your own tabs, e.g. etymology - see extra_tabs/README.md)

Output:
    build/dictionary.db  and a copy in ../android/app/src/main/assets/dictionary.db

Schema (see SCHEMA below):
    entries        one row per headword
    tabs           tab definitions: key, title, sort_order, format
    entry_tabs     tab content per entry (format: dict-json | conjugation-json | html | text)
    search_index   normalized search terms -> entry (headwords, conjugated forms,
                   expression phrases, English translations)
"""
import argparse
import csv
import html
import json
import re
import shutil
import sqlite3
import sys
import time
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from common import normalize  # noqa: E402
from fetch_conjugations import PERSONS, infinitive_key  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "build"
EXTRA = ROOT / "extra_tabs"
COMMON_VERBS = ROOT / "data" / "common_verbs.txt"
ANDROID_ASSET = ROOT.parent / "android" / "app" / "src" / "main" / "assets" / "dictionary.db"

SCHEMA = """
CREATE TABLE meta(
    key   TEXT PRIMARY KEY,
    value TEXT
);
CREATE TABLE entries(
    id        INTEGER PRIMARY KEY,
    headword  TEXT NOT NULL,
    norm      TEXT NOT NULL,     -- accent-folded headword (see common.normalize)
    homograph INTEGER,           -- 1,2,... when the same headword appears more than once
    pos       TEXT,              -- e.g. 'noun, adjective'
    summary   TEXT               -- short English gloss for result lists
);
CREATE INDEX ix_entries_norm ON entries(norm);

-- Tab definitions. Add a row here + rows in entry_tabs to get a new tab in the app.
CREATE TABLE tabs(
    key        TEXT PRIMARY KEY, -- 'translation', 'conjugation', 'etymology', ...
    title      TEXT NOT NULL,    -- label shown in the app
    sort_order INTEGER NOT NULL, -- left-to-right order of tabs
    format     TEXT NOT NULL     -- default content format:
                                 --   dict-json        structured translation (native renderer)
                                 --   conjugation-json verb tables (native renderer)
                                 --   html             simple HTML (<b>,<i>,<p>,<ul>,<li>,<br>,<a>, <h3>...)
                                 --   text             plain text
);
CREATE TABLE entry_tabs(
    entry_id INTEGER NOT NULL REFERENCES entries(id),
    tab_key  TEXT    NOT NULL REFERENCES tabs(key),
    format   TEXT,               -- optional per-row override of tabs.format
    content  TEXT    NOT NULL,
    PRIMARY KEY(entry_id, tab_key)
);

CREATE TABLE search_index(
    term     TEXT    NOT NULL,   -- normalized key (lowercase, no accents, ç->c, l·l->ll)
    entry_id INTEGER NOT NULL REFERENCES entries(id),
    kind     TEXT    NOT NULL,   -- headword | form | phrase | english
    display  TEXT,               -- original spelling of the matched term
    info     TEXT,               -- e.g. 'Indicatiu present (nosaltres)'
    rank     INTEGER NOT NULL    -- lower ranks first
);
CREATE INDEX ix_search_term ON search_index(term);

-- Verbs offered by the conjugation drill (non-pronominal, conjugation from Softcatalà)
CREATE TABLE drill_verbs(
    entry_id    INTEGER PRIMARY KEY REFERENCES entries(id),
    infinitive  TEXT NOT NULL,
    translation TEXT,               -- short English gloss, e.g. 'to go'
    common      INTEGER NOT NULL    -- 1 if listed in parser/data/common_verbs.txt
);
"""

RANK = {"headword": 0, "form": 10, "phrase": 20, "english": 30}

BUILTIN_TABS = [
    # key, title, sort_order, format
    ("translation", "Translation", 10, "dict-json"),
    ("conjugation", "Conjugation", 20, "conjugation-json"),
    ("definition_ca", "Definició", 40, "html"),
]


# --------------------------------------------------------------------------
def summary_of(entry, limit=90):
    parts = []
    for b in entry["blocks"]:
        for s in b["senses"]:
            if s.get("text"):
                parts.append(s["text"])
    text = "; ".join(parts)
    return text if len(text) <= limit else text[: limit - 1].rstrip() + "…"


def english_terms(text):
    """'to pill / to bobble (Br.) (colloq)' -> ['pill', 'bobble']"""
    text = re.sub(r"\([^)]*\)|\[[^\]]*\]", " ", text or "")
    out = []
    for alt in re.split(r"/|;|,", text):
        alt = alt.strip(" .!?…").lower()
        alt = re.sub(r"^(to|a|an|the)\s+", "", alt)
        if alt and len(alt) <= 40 and "..." not in alt:
            out.append(alt)
    return out


def form_alternatives(form):
    """Softcatalà packs alternatives into one cell:
    'aniré / iré'        -> [['aniré'], ['iré']]
    'vam (vàrem) anar'   -> [['vam', 'anar'], ['vàrem', 'anar']]
    'hauria (haguera) anat' -> [['hauria', 'anat'], ['haguera', 'anat']]"""
    out = []
    for alt in form.split("/"):
        words = alt.split()
        variants = [[]]
        for w in words:
            if w.startswith("(") and w.endswith(")") and variants[0]:
                # '(vàrem)' is an alternative to the previous word
                variants.append(variants[0][:-1] + [w.strip("()")])
            else:
                for v in variants:
                    v.append(w.strip("(),"))
        out.extend(v for v in variants if v)
    return out


def conj_index(conj, aux):
    """{normalized form: (display form, [info, ...])} for single-word forms of this verb.
    Auxiliary words of compound tenses ('vam' in 'vam anar', 'havia' in 'havia anat')
    are collected into `aux`: {normalized: [display, aux_verb, [info, ...]]}."""
    forms = defaultdict(lambda: ["", []])
    infinitive = normalize(conj["verb"])

    def add(target, word, info):
        n = normalize(word)
        if not n or n == infinitive:
            return
        target[n][0] = target[n][0] or word
        if info not in target[n][-1]:
            target[n][-1].append(info)

    for mood in conj["moods"]:
        mood_name = mood["id"].capitalize()
        for t in mood["tenses"]:
            periphrastic = "perifràstic" in t["name"]
            for person, cell in zip(PERSONS, t["forms"]):
                info = f"{mood_name} {t['name'].lower()} ({person})"
                for f in cell:
                    for words in form_alternatives(f["form"]):
                        if len(words) == 1:
                            add(forms, words[0], info)
                            continue
                        # compound: auxiliaries + main verb (participle/infinitive, indexed elsewhere)
                        for i, w in enumerate(words[:-1]):
                            if normalize(w) in ("haver", "havent"):
                                continue  # the infinitive/gerund of haver: a headword already
                            verb = "anar" if periphrastic and i == 0 else "haver"
                            key = normalize(w)
                            if key not in aux:
                                aux[key] = [w, verb, []]
                            add(aux, w, f"auxiliary · {mood_name} {t['name'].lower()} ({person}): {' '.join(words[:-1])} + verb")
    for np in conj["nonpersonal"]:
        for f in np["forms"]:
            for words in form_alternatives(f["form"]):
                if len(words) == 1:
                    add(forms, words[0], np["name"])
    return forms


def definition_html(conj):
    if not conj.get("definitions"):
        return None
    lis = []
    for d in conj["definitions"]:
        li = html.escape(d["text"])
        if d.get("examples"):
            li += "<br><i>" + "</i><br><i>".join(html.escape(x) for x in d["examples"]) + "</i>"
        lis.append(f"<li>{li}</li>")
    src = html.escape(conj["url"])
    return ("<ol>" + "".join(lis) + "</ol>"
            f"<p><small>Font: Viccionari via <a href=\"{src}\">Softcatalà</a> (CC BY-SA 3.0)</small></p>")


# --------------------------------------------------------------------------
def load_extra_tabs(by_headword):
    """Yield (tab_def, [(entry_id, format, content)]) for every file in extra_tabs/.

    JSON: {"key": "etymology", "title": "Etymology", "sort_order": 30, "format": "html",
           "entries": {"anar": "<p>From Latin ...</p>", ...}}
    CSV:  file name = tab key; columns headword,content  (format html, title = key capitalised)
          optional sidecar <key>.tab.json with {"title":..., "sort_order":..., "format":...}
    Headwords are matched accent-insensitively; unmatched ones are reported.
    """
    if not EXTRA.exists():
        return
    for p in sorted(EXTRA.iterdir()):
        if p.name.endswith(".tab.json") or p.suffix not in (".json", ".csv"):
            continue
        if p.suffix == ".json":
            spec = json.loads(p.read_text(encoding="utf-8"))
            rows = spec.get("entries", {}).items()
        else:
            spec = {"key": p.stem}
            side = p.with_name(p.stem + ".tab.json")
            if side.exists():
                spec.update(json.loads(side.read_text(encoding="utf-8")))
            with open(p, encoding="utf-8", newline="") as f:
                rows = [(r["headword"], r["content"]) for r in csv.DictReader(f)]
        key = spec["key"]
        tab = (key, spec.get("title", key.replace("_", " ").title()),
               int(spec.get("sort_order", 50)), spec.get("format", "html"))
        out, missing = [], []
        for hw, content in rows:
            ids = by_headword.get(normalize(hw))
            if not ids:
                missing.append(hw)
                continue
            for eid in ids:
                out.append((eid, None, content))
        if missing:
            print(f"  extra tab '{key}': {len(missing)} headwords not found, e.g. {missing[:5]}")
        yield tab, out


# --------------------------------------------------------------------------
def build(out_path, copy_to_android=True):
    entries = json.load(open(BUILD / "entries.json", encoding="utf-8"))
    conj_path = BUILD / "conjugations.json"
    conjugations = json.load(open(conj_path, encoding="utf-8")) if conj_path.exists() else {}
    if not conjugations:
        print("WARNING: no conjugations found - run scripts/fetch_conjugations.py first")

    tmp = out_path.with_suffix(".tmp")
    tmp.unlink(missing_ok=True)
    db = sqlite3.connect(tmp)
    db.executescript(SCHEMA)
    db.executemany("INSERT INTO tabs VALUES (?,?,?,?)", BUILTIN_TABS)

    search = []   # (term, entry_id, kind, display, info, rank)
    by_headword = defaultdict(list)
    verb_entries = defaultdict(list)   # infinitive key -> entry ids
    n_conj = n_def = 0

    for e in entries:
        eid = e["id"]
        pos = ", ".join(dict.fromkeys(b["pos"] for b in e["blocks"] if b["pos"]))
        db.execute("INSERT INTO entries VALUES (?,?,?,?,?,?)",
                   (eid, e["headword"], e["norm"], e.get("homograph"), pos, summary_of(e)))
        content = {"blocks": e["blocks"]}
        if e.get("notes"):
            content["notes"] = e["notes"]
        db.execute("INSERT INTO entry_tabs VALUES (?,?,?,?)",
                   (eid, "translation", None, json.dumps(content, ensure_ascii=False, separators=(",", ":"))))

        by_headword[e["norm"]].append(eid)
        search.append((e["norm"], eid, "headword", e["headword"], None, RANK["headword"]))
        # pronominal verbs are also found without the clitic: 'queixar-se' <- 'queixar'
        if "verb" in pos:
            key = infinitive_key(e["headword"])
            verb_entries[key].append(eid)
            if normalize(key) != e["norm"]:
                search.append((normalize(key), eid, "headword", e["headword"], None, RANK["headword"] + 1))

        seen_terms = set()
        for b in e["blocks"]:
            for s in b["senses"]:
                for t in english_terms(s.get("text")):
                    if t not in seen_terms:
                        seen_terms.add(t)
                        search.append((normalize(t), eid, "english", s["text"], None, RANK["english"]))
            for x in b.get("expressions", []):
                if x.get("phrase"):
                    search.append((normalize(x["phrase"]), eid, "phrase", x["phrase"],
                                   x.get("text"), RANK["phrase"]))

    # conjugations: tab + definition tab + inflected forms -> infinitive
    form_rows = {}   # (term, entry_id) -> [display, [info, ...]]
    aux = {}         # auxiliary words of compound tenses: term -> [display, aux_verb, [info]]
    for key, eids in verb_entries.items():
        conj = conjugations.get(key)
        if not conj:
            continue
        # compact payload for the app: persons are fixed (6 rows), definitions have their own tab
        slim = {k: v for k, v in conj.items() if k != "definitions"}
        slim["moods"] = [{**m, "tenses": [{"name": t["name"], "forms": t["forms"]} for t in m["tenses"]]}
                         for m in conj["moods"]]
        payload = json.dumps(slim, ensure_ascii=False, separators=(",", ":"))
        dhtml = definition_html(conj)
        for eid in eids:
            db.execute("INSERT INTO entry_tabs VALUES (?,?,?,?)", (eid, "conjugation", None, payload))
            n_conj += 1
            if dhtml:
                db.execute("INSERT INTO entry_tabs VALUES (?,?,?,?)", (eid, "definition_ca", None, dhtml))
                n_def += 1
        for norm_form, (display, infos) in conj_index(conj, aux).items():
            for eid in eids:
                row = form_rows.setdefault((norm_form, eid), [display, []])
                row[1].extend(i for i in infos if i not in row[1])

    # 'vam' (vam anar) -> anar, 'havia' (havia anat) -> haver
    for norm_form, (display, verb, infos) in aux.items():
        for eid in verb_entries.get(verb, []):
            row = form_rows.setdefault((norm_form, eid), [display, []])
            row[1].extend(i for i in sorted(infos, key=len)[:2] if i not in row[1])
    for (norm_form, eid), (display, infos) in form_rows.items():
        search.append((norm_form, eid, "form", display, "; ".join(infos[:4]), RANK["form"]))

    # conjugation drill: plain (non-pronominal) verbs with real Softcatalà tables
    common = set()
    if COMMON_VERBS.exists():
        for line in COMMON_VERBS.read_text(encoding="utf-8").splitlines():
            line = line.split("#", 1)[0].strip()
            if line:
                common.add(normalize(line))
    by_id = {e["id"]: e for e in entries}
    drill, seen_common = [], set()
    for key, eids in verb_entries.items():
        conj = conjugations.get(key)
        if not conj or conj.get("generated_from"):
            continue
        for eid in eids:
            e = by_id[eid]
            if infinitive_key(e["headword"]) != e["headword"].lower():
                continue  # pronominal: queixar-se, ...
            verb_block = next(b for b in e["blocks"] if b["pos"] == "verb")
            gloss = next((s["text"] for s in verb_block["senses"] if s.get("text")), "")
            gloss = re.split(r"\s+/\s+", gloss)[0][:40]
            is_common = e["norm"] in common and e["norm"] not in seen_common
            if is_common:
                seen_common.add(e["norm"])
            drill.append((eid, e["headword"], gloss, int(is_common)))
    db.executemany("INSERT INTO drill_verbs VALUES (?,?,?,?)", drill)
    missing_common = sorted(common - seen_common)
    print(f"  drill: {len(drill)} verbs, {len(seen_common)} common"
          + (f" (not found: {', '.join(missing_common)})" if missing_common else ""))

    # user-defined tabs
    for tab, rows in load_extra_tabs(by_headword):
        db.execute("INSERT OR REPLACE INTO tabs VALUES (?,?,?,?)", tab)
        db.executemany("INSERT OR REPLACE INTO entry_tabs VALUES (?,?,?,?)",
                       [(eid, tab[0], fmt, c) for eid, fmt, c in rows])
        print(f"  extra tab '{tab[0]}': {len(rows)} entries")

    # dedupe search rows (keep best rank per term/entry/kind)
    best = {}
    for row in search:
        k = (row[0], row[1], row[2])
        if not row[0]:
            continue
        if k not in best or row[5] < best[k][5]:
            best[k] = row
    db.executemany("INSERT INTO search_index VALUES (?,?,?,?,?,?)", best.values())

    version = time.strftime("%Y%m%d%H%M")
    db.executemany("INSERT INTO meta VALUES (?,?)", [
        ("version", version),
        ("source", "DACCO Catalan-English dictionary (CC BY-SA 2.5); conjugations: Softcatalà"),
    ])
    db.execute(f"PRAGMA user_version = {int(version[2:10])}")
    db.commit()
    db.execute("VACUUM")
    db.close()
    tmp.replace(out_path)

    print(f"Built {out_path}: {len(entries)} entries, {n_conj} conjugation tabs, "
          f"{n_def} definition tabs, {len(best)} search terms, "
          f"{out_path.stat().st_size / 1e6:.1f} MB")
    if copy_to_android and ANDROID_ASSET.parent.parent.exists():
        ANDROID_ASSET.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(out_path, ANDROID_ASSET)
        print(f"Copied to {ANDROID_ASSET}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("-o", "--out", default=str(BUILD / "dictionary.db"))
    ap.add_argument("--no-copy", action="store_true", help="don't copy into the Android assets folder")
    args = ap.parse_args()
    build(Path(args.out), copy_to_android=not args.no_copy)


if __name__ == "__main__":
    main()
