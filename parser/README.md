# Catalan–English dictionary: data pipeline + Android app

> Quick start and build steps: see the [root README](../README.md). This file documents the pipeline internals.

```
dict/
├── parser/                         ← this folder: scripts that build the database
│   ├── Catalan_English_with_notes_for_English_Speakers.pdf   (DACCO, CC BY-SA 2.5)
│   ├── rebuild.sh                  ← run this to rebuild everything
│   ├── requirements.txt
│   ├── scripts/
│   │   ├── common.py               normalize() — accent folding shared by all steps
│   │   ├── parse_pdf.py            1. PDF  -> build/entries.json
│   │   ├── fetch_conjugations.py   2. Softcatalà -> cache/softcatala/*.html -> build/conjugations.json
│   │   ├── build_db.py             3. JSON + extra_tabs/ -> build/dictionary.db (+ copy into the app)
│   │   └── check_db.py             4. smoke tests using the app's search SQL
│   ├── extra_tabs/                 your own tabs (etymology, …) — see extra_tabs/README.md
│   ├── cache/softcatala/           downloaded conjugation pages (keep it: makes rebuilds offline & fast)
│   └── build/                      generated files
└── android/                        Kotlin + Jetpack Compose app (open this folder in Android Studio)
```

## Rebuilding the database

```bash
cd parser
./rebuild.sh            # parse PDF, download *missing* conjugations, build DB, run checks
./rebuild.sh --offline  # same but never touches the network
```

`build_db.py` copies the result to `android/app/src/main/assets/dictionary.db`, which is committed
to git as the prebuilt database — commit it again after a rebuild you want to keep. Rebuild the app
and reinstall — the app re-copies the database whenever the app is reinstalled/updated.

Individual steps:

```bash
.venv/bin/python scripts/parse_pdf.py                       # PDF -> build/entries.json
.venv/bin/python scripts/fetch_conjugations.py              # download missing verbs (resumable)
.venv/bin/python scripts/fetch_conjugations.py anar fer     # re-download specific verbs
.venv/bin/python scripts/fetch_conjugations.py --refresh    # re-download everything
.venv/bin/python scripts/fetch_conjugations.py --parse-only # re-parse cached HTML only
.venv/bin/python scripts/build_db.py
.venv/bin/python scripts/check_db.py anem cancer dog        # try queries against the DB
```

## How the pieces work

**PDF parsing.** The PDF has no tags, but its fonts encode the structure: Arial Bold 12 = headword,
6 pt = part of speech / gender / `[domain]` / "expression", 8 pt = sense number, 12 pt = translation,
Bold 10 = Catalan example, Italic 10 = English example, plain 10 = usage note. `parse_pdf.py` turns
that into a token stream and runs a small state machine over it.
Expressions are printed as one run ("a l'abast within reach"). When a gender label or sense number
separates the phrase from the translation the split is exact; otherwise a word-statistics
heuristic guesses it (`"split": "guess"` in the JSON — ~95% right on samples).

**Conjugations.** `fetch_conjugations.py` downloads `softcatala.org/conjugador-de-verbs/verb/<inf>/`
for every entry tagged `verb` (pronominal `queixar-se` → `queixar`), 3 parallel requests with a delay.
Pages are cached, so re-runs only fetch what's missing. Some verbs are filed under another spelling
(`jaure`→`jeure`, `ésser`→`ser`, `-aure`→`-eure`); see `ALIASES` / `ALIAS_RULES`. Verbs Softcatalà
doesn't know (e.g. `eradicar`, `fardar`) are generated from the cached verb with the longest common
ending and marked `generated_from` (the app labels them). Softcatalà's Catalan definition list is
kept as a "Definició" tab.

**Search.** `search_index` maps normalized terms → entries:
`headword` (rank 0), conjugated `form` → infinitive (10; cells like `aniré / iré` and
`vam (vàrem) anar` are split, auxiliaries map to their verb: `vam` → anar, `havia` → haver), expression `phrase` (20), `english`
translation (30); a non-exact (prefix) match adds 100. Normalization (`common.normalize` and
`Normalizer.kt` — keep them identical): lowercase, strip accents (à→a, ç→c, ï→i), `l·l`/`l.l`→`ll`,
curly → straight apostrophes.

## Database schema (extensible tabs)

| table          | purpose |
|----------------|---------|
| `entries`      | id, headword, norm, homograph, pos, summary |
| `tabs`         | **tab definitions**: key, title, sort_order, format |
| `entry_tabs`   | content of a tab for an entry: entry_id, tab_key, format (optional override), content |
| `search_index` | term, entry_id, kind, display, info, rank |
| `drill_verbs`  | verbs for the conjugation drill: entry_id, infinitive, translation, common (from `data/common_verbs.txt`) |
| `meta`         | build version, sources |

The app reads `tabs` + `entry_tabs` and shows a tab for every row, so a new tab (etymology, notes,
pronunciation…) needs only data. Formats: `dict-json`, `conjugation-json` (native renderers), `html`,
`text` (generic). See `extra_tabs/README.md`.

## Android app

Open `android/` in Android Studio (Ladybug or newer) and press Run. Kotlin + Jetpack Compose,
minSdk 26, no network permission — everything is offline from `assets/dictionary.db`.

- Search screen: type Catalan (accents optional) or English; results show *why* they matched
  ("“anem” is a form of anar · Indicatiu present (nosaltres)").
- Entry screen: tabs from the database — Translation, Conjugation (SpanishDict-style tables:
  tenses as columns, the form you searched highlighted), Definició, plus any extra tabs.

Command line build (needs a Gradle install once to create the wrapper): `gradle wrapper` then
`./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

## Licences

See [LICENSES.md](../LICENSES.md) for full attribution (DACCO CC BY-SA 2.5; Softcatalà LGPL 2.1 / GPL 2; Viccionari CC BY-SA 3.0).
