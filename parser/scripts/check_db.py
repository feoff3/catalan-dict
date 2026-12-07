#!/usr/bin/env python3
"""
Step 4 (optional): smoke-test the built database with the same search SQL the app uses.

    python scripts/check_db.py                 # run the built-in checks
    python scripts/check_db.py anem cancó go   # show top results for your own queries
"""
import sqlite3
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from common import normalize  # noqa: E402

DB = Path(__file__).resolve().parent.parent / "build" / "dictionary.db"

# Keep in sync with DictionaryDb.search() in the Android app
SEARCH_SQL = """
SELECT e.id, e.headword, e.homograph, e.pos, e.summary, s.kind, s.display, s.info,
       MIN(s.rank + CASE WHEN s.term = ?1 THEN 0 ELSE 100 END) AS score,
       length(s.term) AS tlen
FROM search_index s JOIN entries e ON e.id = s.entry_id
WHERE s.term >= ?1 AND s.term < ?2
GROUP BY e.id
ORDER BY score, tlen, e.norm, e.homograph
LIMIT {limit}
"""

# query -> headword expected as the first result
CHECKS = {
    "anem": "anar",
    "vaig": "anar",
    "cancer": "càncer",
    "aixo": "això",
    "collegi": "col·legi",
    "col.legi": "col·legi",
    "som": ("ser", "ésser"),
    "queixo": "queixar-se",
    "fet": "fet",
    "abast": "abast",
    "dog": "gos",
    "vam": "anar",
    "varem": "anar",
    "anire": "anar",
    "iran": ("Iran", "anar"),
    "havia": "haver",
    "hagues": "haver",
    "vam anar": "anar",
    "menjarem": "menjar",
}


def search(db, q, limit=8):
    n = normalize(q)
    rows = db.execute(SEARCH_SQL.format(limit=limit), (n, n + "\uffff")).fetchall()
    if not rows and " " in n:
        # same fallback as the app: 'vam anar' -> 'anar'
        return search(db, n.rsplit(" ", 1)[1], limit)
    return rows


def main():
    db = sqlite3.connect(DB)
    if len(sys.argv) > 1:
        for q in sys.argv[1:]:
            print(f"== {q}")
            for r in search(db, q):
                print(f"   {r[1]:20} {r[5]:9} {r[6] or '':20} {(r[7] or '')[:60]}")
        return

    print("tabs:", db.execute("SELECT key, title, format, (SELECT count(*) FROM entry_tabs WHERE tab_key=key) "
                              "FROM tabs ORDER BY sort_order").fetchall())
    failed = 0
    for q, want in CHECKS.items():
        rows = search(db, q, 3)
        got = rows[0][1] if rows else None
        ok = got in want if isinstance(want, tuple) else got == want
        failed += not ok
        print(f"  {'OK ' if ok else 'FAIL'} {q!r:12} -> {got!r}" + ("" if ok else f" (expected {want!r}; top: {[r[1] for r in rows]})"))
    common, total = db.execute("SELECT sum(common), count(*) FROM drill_verbs").fetchone()
    ok = common >= 100 and total >= 2000
    failed += not ok
    print(f"  {'OK ' if ok else 'FAIL'} drill verbs: {common} common / {total} total")
    print(f"{len(CHECKS) + 1 - failed}/{len(CHECKS) + 1} checks passed")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
