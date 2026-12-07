# Diccionari Català — Catalan–English learner's dictionary for Android

An offline Android dictionary for learning Catalan:

- **Accent-insensitive search** from an English keyboard — `cancer` → *càncer*, `aixo` → *això*,
  `collegi` / `col.legi` → *col·legi* (ç ↔ c, à ↔ a, l·l ↔ ll …)
- **Conjugated forms lead to the infinitive** — `anem`, `aniré`, `vam` → *anar*, `fet` → *fer*, `havia` → *haver*;
  compound forms work too (`vam anar`)
- **Tabs per word**: Translation, Conjugation (full tables, SpanishDict-style), Definició (Catalan
  definitions) — and any extra tabs you add through the database (e.g. Etymology)
- English → Catalan search (`dog` → *gos*) and expression search (`a l'abast`)

Data: [DACCO](http://www.catalandictionary.org) Catalan–English dictionary (PDF, CC BY-SA 2.5),
verb conjugations from the [Softcatalà conjugador](https://www.softcatala.org/conjugador-de-verbs/).

```
dict/
├── README.md        ← you are here
├── parser/          Python pipeline: PDF + Softcatalà → SQLite database   (details: parser/README.md)
└── android/         Android app (Kotlin, Jetpack Compose) that ships the database
```

> **A prebuilt database is included** at `android/app/src/main/assets/dictionary.db`
> (16,540 entries, 2,454 conjugated verbs). You can build the app right after cloning —
> skip straight to [step 3](#3-build-and-install-the-app). Rebuilding the database (step 2)
> is only needed if you change the scripts, refresh conjugations or add tabs.

---

## 1. Prerequisites

| for                    | you need |
|------------------------|----------|
| rebuilding the database (optional) | Python 3.10+ (macOS / Linux; on Windows use WSL or Git Bash), internet access for the first run |
| building the app       | [Android Studio](https://developer.android.com/studio) (bundles the JDK and Android SDK), or JDK 17 + Android SDK 35 + Gradle for command-line builds |

## 2. Rebuild the database (optional)

The repository already contains a ready-to-use database, so this step is optional.
Run it when you want to regenerate the data from the sources:

```bash
git clone <repo-url> dict
cd dict/parser
./rebuild.sh
```

`rebuild.sh` does everything, in order:

1. creates a Python virtualenv in `parser/.venv` and installs `requirements.txt` (first run only)
2. **parses the PDF** → `parser/build/entries.json` (16,540 entries, a few seconds)
3. **downloads verb conjugations** from Softcatalà → `parser/cache/softcatala/` → `parser/build/conjugations.json`
   - ~2,450 verbs; the **first run takes ~15 minutes**, later runs only fetch what's missing
4. **builds the SQLite database** → `parser/build/dictionary.db` and copies it to
   `android/app/src/main/assets/dictionary.db`, replacing the prebuilt one
   (commit it if you want the new version in git)
5. **runs smoke checks** (`anem → anar`, `collegi → col·legi`, …) — expect `11/11 checks passed`

Once the cache exists you can rebuild without network access:

```bash
./rebuild.sh --offline
```

## 3. Build and install the app

Works directly after cloning, using the prebuilt database.

**Android Studio:** *File → Open…* → select the `android/` folder → wait for Gradle sync →
press **Run** with a device/emulator connected.

**Command line** (the repo doesn't include the Gradle wrapper jar; create it once with a local Gradle install):

```bash
cd android
gradle wrapper              # once
./gradlew assembleDebug     # → app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug      # install on a connected device
```

## 4. Updating the data later

| you want to…                                   | do |
|------------------------------------------------|----|
| rebuild after changing scripts                 | `cd parser && ./rebuild.sh --offline` |
| refresh specific verbs from Softcatalà         | `.venv/bin/python scripts/fetch_conjugations.py anar fer` then `./rebuild.sh --offline` |
| re-download every conjugation                  | `.venv/bin/python scripts/fetch_conjugations.py --refresh` |
| add a tab (etymology, notes, …)                | put a JSON/CSV file in `parser/extra_tabs/` (see `parser/extra_tabs/README.md`), rebuild |
| try a search against the built database        | `.venv/bin/python scripts/check_db.py anem dog` |

After any rebuild, **reinstall the app** — it copies the new database from its assets on install/update.

## 5. Where to read more

- `parser/README.md` — how each pipeline step works, search ranking, database schema
- `parser/extra_tabs/README.md` — adding your own tabs via the database

## Licences

Dictionary content: DACCO, CC BY-SA 2.5. Conjugations: Softcatalà. Catalan definitions: Viccionari
(CC BY-SA 3.0). Keep these attributions if you redistribute the app or the database.
