#!/usr/bin/env python3
"""Adds ing.ar_short to the shipped index, non-destructively.

The column is empty on purpose until the cleaned CSV arrives: the card falls back to it only
where ing_use has nothing, so an empty column changes nothing on screen. Running it twice is safe.
"""
import sqlite3
import sys

path = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/drugs.db"
c = sqlite3.connect(path)
cols = [r[1] for r in c.execute("PRAGMA table_info(ing)")]
if "ar_short" not in cols:
    c.execute("ALTER TABLE ing ADD COLUMN ar_short TEXT")
    c.commit()
    print("added ing.ar_short")
else:
    print("ing.ar_short already there")
n = c.execute("SELECT count(*) FROM ing WHERE trim(coalesce(ar_short,'')) <> ''").fetchone()[0]
print("rows with text:", n, "of", c.execute("SELECT count(*) FROM ing").fetchone()[0])
