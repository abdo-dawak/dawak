#!/usr/bin/env python3
"""Load the per-product ingredient-use overrides into the shipped index.

The generic tables describe a substance; some products use a substance for something else
than the label the generic line came from (Coloverin D is an antiflatulent, but the only
DIMETHICONE label line in the data is a diaper-rash cream). This table answers per product,
and the card reads it before ing_use and ing.ar_short.

    python3 tools/load_drug_ing_use.py tools/drug_ing_use_overrides.csv

The CSV is the source of truth: drug_id, ingredient, ar_final (drug_class is kept in the file
for the reviewer and is not stored). Rerunning with a newer file replaces the table contents.
"""
import csv
import sqlite3
import sys
from pathlib import Path

DB = Path(__file__).resolve().parent.parent / "app/src/main/assets/drugs.db"


def main(argv):
    csv_path = Path(argv[1]) if len(argv) > 1 else Path(__file__).resolve().parent / "drug_ing_use_overrides.csv"
    rows = []
    for r in csv.DictReader(open(csv_path, encoding="utf-8-sig")):
        drug_id = int(r["drug_id"].strip())
        name = r["ingredient"].strip()
        # an empty ar_final is a decision, not a gap: this substance does not apply to this
        # product (a diaper-rash cream's dimethicone in an antiflatulent, for example), so the
        # card must not show the substance at all. It is stored as an empty line on purpose.
        ar = r["ar_final"].strip()
        if not name:
            raise SystemExit(f"missing ingredient for drug {drug_id}")
        if ar and ("(" in ar or ")" in ar):
            raise SystemExit(f"bracket left in drug {drug_id}: {ar}")
        rows.append((drug_id, name, ar))

    db = sqlite3.connect(DB)
    db.execute(
        "CREATE TABLE IF NOT EXISTS drug_ing_use("
        "drug_id INTEGER NOT NULL, name TEXT NOT NULL, ar TEXT NOT NULL, PRIMARY KEY(drug_id, name))"
    )
    db.execute("DELETE FROM drug_ing_use")
    db.executemany("INSERT INTO drug_ing_use(drug_id, name, ar) VALUES (?,?,?)", rows)

    missing = []
    for drug_id, name, _ in rows:
        has = db.execute("SELECT 1 FROM drug_ing WHERE drug_id = ? AND name = ?", (drug_id, name)).fetchone()
        if not has:
            missing.append((drug_id, name))
    db.commit()
    total = db.execute("SELECT count(*) FROM drug_ing_use").fetchone()[0]
    products = db.execute("SELECT count(DISTINCT drug_id) FROM drug_ing_use").fetchone()[0]
    print(f"loaded {total} rows for {products} products from {csv_path.name}")
    if missing:
        print("WARNING: not an ingredient of that product:", missing)
    blank = db.execute("SELECT count(*) FROM drug_ing_use WHERE ar = ''").fetchone()[0]
    print(f"of those, {blank} say the substance does not apply to that product")
    print("coloverin D (4887):", db.execute("SELECT name, ar FROM drug_ing_use WHERE drug_id = 4887").fetchall())
    print("coloverin A (4886):", db.execute("SELECT name, ar FROM drug_ing_use WHERE drug_id = 4886").fetchall())


if __name__ == "__main__":
    main(sys.argv)
