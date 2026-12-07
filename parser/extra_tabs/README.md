# Extra tabs

Every file in this folder becomes an extra tab in the app the next time you run
`./rebuild.sh` (or `scripts/build_db.py`). No app changes are needed: the app shows
whatever tabs the database contains, in `sort_order`.

Built-in tabs and their sort order: `translation` (10), `conjugation` (20), `definition_ca` (40).

Headwords are matched accent-insensitively (`canco` matches `cançó`). Unmatched headwords
are reported during the build.

## Option A — JSON

`extra_tabs/etymology.json`:

```json
{
  "key": "etymology",
  "title": "Etymology",
  "sort_order": 30,
  "format": "html",
  "entries": {
    "anar": "<p>From Latin <i>ambulare</i> “to walk”.</p>",
    "casa": "<p>From Latin <i>casa</i> “hut, cottage”.</p>"
  }
}
```

## Option B — CSV (easy to edit in a spreadsheet)

`extra_tabs/etymology.csv` with columns `headword,content`, plus an optional
`extra_tabs/etymology.tab.json` with `{"title": "Etymology", "sort_order": 30, "format": "html"}`.
Without the sidecar the title is the file name and the format is `html`.

## Formats the app can render

| format             | rendering                                                    |
|--------------------|--------------------------------------------------------------|
| `html`             | basic HTML: `<p> <b> <i> <br> <ul>/<ol>/<li> <a> <h1>-<h6> <small> <blockquote>` |
| `text`             | plain text                                                    |
| `dict-json`        | structured translation (used by the Translation tab)          |
| `conjugation-json` | verb tables (used by the Conjugation tab)                     |

## Or straight in SQL

```sql
INSERT INTO tabs(key, title, sort_order, format) VALUES ('etymology', 'Etymology', 30, 'html');
INSERT INTO entry_tabs(entry_id, tab_key, content)
  SELECT id, 'etymology', '<p>From Latin <i>ambulare</i>.</p>' FROM entries WHERE headword = 'anar';
```

(Changes made directly in SQL are lost on the next rebuild — prefer the files above.)

`examples/` holds a sample tab; copy it up one level to enable it.
