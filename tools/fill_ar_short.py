#!/usr/bin/env python3
"""Fills ing.ar_short from the reviewed CSV, matched on the exact ingredient name.

Only the Arabic column is used. The flag and notes columns are the reviewers' working record and
never reach the app. Running it twice is safe: it overwrites the same column with the same text.
"""
import csv
import sqlite3
import sys

csv_path = sys.argv[1] if len(sys.argv) > 1 else "tools/ingredients_uses_ar.csv"
db_path = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/drugs.db"

rows = list(csv.DictReader(open(csv_path, encoding="utf-8-sig")))
c = sqlite3.connect(db_path)
names = {r[0] for r in c.execute("SELECT name FROM ing")}
filled = 0
for r in rows:
    name = (r.get("ingredient") or "").strip()
    ar = (r.get("ar_short") or "").strip()
    if not name or not ar or name not in names:
        continue
    c.execute("UPDATE ing SET ar_short = ? WHERE name = ?", (ar, name))
    filled += 1
c.commit()
total = c.execute("SELECT count(*) FROM ing WHERE trim(coalesce(ar_short,'')) <> ''").fetchone()[0]
print(f"csv rows: {len(rows)}, filled: {filled}, ing rows with text: {total}")
