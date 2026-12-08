# Diccionari Català — Catalan–English learner's dictionary for Android

An offline Android dictionary for learning Catalan:

- **Accent-insensitive search** from an English keyboard — `cancer` → *càncer*, `aixo` → *això*,
  `collegi` / `col.legi` → *col·legi* (ç ↔ c, à ↔ a, l·l ↔ ll …)
- **Conjugated forms lead to the infinitive** — `anem`, `aniré`, `vam` → *anar*, `fet` → *fer*, `havia` → *haver*;
  compound forms work too (`vam anar`)
- **Tabs per word**: Translation, Conjugation (full tables, SpanishDict-style), Definició (Catalan
  definitions) — and any extra tabs you add through the database (e.g. Etymology)
- English → Catalan search (`dog` → *gos*) and expression search (`a l'abast`)
- **Conjugation drill** (SpanishDict-style): tick the tenses to practise, then conjugate random verbs
  (“nosaltres · anar (to go) · Passat perifràstic” → `vam anar`) with instant feedback.
  Verb pool: ~130 common verbs (`parser/data/common_verbs.txt`) or all ~2,400 non-pronominal verbs

Data sources (see [Licences](#licences) and [LICENSES.md](LICENSES.md)):

- **[DACCO](http://www.catalandictionary.org)** — *Catalan to English for English Speakers*, the open-source
  Catalan–English dictionary (the PDF in `parser/`), **CC BY-SA 2.5**
- **[Softcatalà conjugador de verbs](https://www.softcatala.org/conjugador-de-verbs/)** — verb conjugations
  (Softcatalà dictionary data, **LGPL 2.1 / GPL 2**) and Catalan definitions from Viccionari (**CC BY-SA 3.0**)

```
dict/
├── README.md        ← you are here
├── docs/            GitHub Pages site: app page + privacy policy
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
| change the drill's "common verbs" list         | edit `parser/data/common_verbs.txt` (one infinitive per line), rebuild |
| try a search against the built database        | `.venv/bin/python scripts/check_db.py anem dog` |

After any rebuild, **reinstall the app** — it copies the new database from its assets on install/update.

## 5. Releasing to Google Play

App id: **`com.feoffapp.catalandict`** (permanent once uploaded). Target SDK 36.

### 5.1 Create the upload key (once)

Use the `keytool` bundled with Android Studio and keep the key **outside the repository**:

```bash
mkdir -p ~/keys
"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool" -genkeypair -v \
  -keystore ~/keys/catalandict-upload.jks -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

It asks for a keystore password and your name/organisation (any values are fine).
Alternatively: Android Studio → *Build → Generate Signed App Bundle / APK… → Create new…*.

**Back up the `.jks` file and its password** (e.g. in a password manager). Google Play keeps the real
app-signing key (Play App Signing); this is only the *upload* key. If it is lost, Play support can
reset it, but that takes days.

### 5.2 Tell Gradle about it (once)

```bash
cd android
cp keystore.properties.example keystore.properties   # git-ignored
# edit keystore.properties: storeFile=/Users/<you>/keys/catalandict-upload.jks, passwords, keyAlias=upload
```

Without `keystore.properties` release builds are produced **unsigned** (debug builds are unaffected).

### 5.3 Build the bundle

```bash
cd android
./gradlew bundleRelease     # → app/build/outputs/bundle/release/app-release.aab
```

(or Android Studio → *Build → Generate Signed App Bundle*). Upload the `.aab` in Play Console →
*Test and release → Testing → Internal testing* (or *Closed testing*) → *Create new release*.

Before every new upload, increase `versionCode` (and usually `versionName`) in `android/app/build.gradle.kts`.

### 5.4 Website & privacy policy (GitHub Pages)

`docs/` holds the public site: `index.html` (app page with attribution) and `privacy.html` (privacy
policy required by Google Play). Enable it once in GitHub → *Settings → Pages → Build and deployment →
Deploy from a branch → `main` / `docs`*. URLs:

- https://feoff3.github.io/catalan-dict/
- https://feoff3.github.io/catalan-dict/privacy.html  ← use this in Play Console

Store graphics live in `docs/graphics/` (`icon-512.png`, `icon-1024.png`, `feature-graphic.png`) and are
generated by `parser/.venv/bin/python parser/scripts/make_graphics.py` — edit that script to change them.

## 6. Where to read more

- `parser/README.md` — how each pipeline step works, search ranking, database schema
- `parser/extra_tabs/README.md` — adding your own tabs via the database
- `LICENSES.md` — full attribution and licence details

## Licences

This app is built on two open resources — please keep their attribution in any copy of the app or
database (the app shows it on the search screen):

- **DACCO** — *“DACCO: Catalan to English for English Speakers”* (2012-01), the PDF in `parser/`,
  by the DACCO team, <http://www.catalandictionary.org>. Licensed
  [CC BY-SA 2.5](http://creativecommons.org/licenses/by-sa/2.5/) as stated on the PDF's first page:
  attribution required; derived works may only be distributed under the same licence.
- **Softcatalà** — [Conjugador de verbs](https://www.softcatala.org/conjugador-de-verbs/). Conjugation
  tables come from the Softcatalà dictionary data, dual-licensed **LGPL v2.1 / GPL v2**; verb definitions
  come from [Viccionari](https://ca.wiktionary.org), **CC BY-SA 3.0**.

Details: [LICENSES.md](LICENSES.md).
