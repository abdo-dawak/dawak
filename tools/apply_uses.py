#!/usr/bin/env python3
"""Adds the active-ingredient uses table to the bundled drugs.db.

    python3 tools/apply_uses.py app/src/main/assets/drugs.db dawak_who_indications.csv

The table is keyed by the ingredient name, the same key `drug_ing` already uses, so one row serves
every product that carries that ingredient. The text describes the substance, never the brand.
Running it again replaces the rows instead of duplicating them.

After running it, bump DrugIndex.DB_VERSION, or a phone keeps its old copy of the index.
"""
import csv
import sqlite3
import sys

DDL = """
CREATE TABLE IF NOT EXISTS ing_use(
    name TEXT PRIMARY KEY,
    tier TEXT NOT NULL,
    en TEXT NOT NULL,
    ar TEXT NOT NULL,
    source TEXT NOT NULL
)
"""

SOURCE = 'WHO Model List of Essential Medicines, 24th list (2025), list.essentialmeds.org'


def main(db_path, csv_path):
    rows = list(csv.DictReader(open(csv_path, encoding='utf-8-sig')))
    con = sqlite3.connect(db_path)
    con.execute(DDL)
    known = {r[0] for r in con.execute('SELECT name FROM ing')}
    missing = [r['substance'] for r in rows if r['substance'] not in known]
    if missing:
        raise SystemExit('not an ingredient in this index: %r' % missing[:5])
    con.execute('DELETE FROM ing_use')
    con.executemany(
        'INSERT INTO ing_use(name, tier, en, ar, source) VALUES (?,?,?,?,?)',
        [(r['substance'], r['tier'].lower(), r['en'], r['ar'], SOURCE) for r in rows],
    )
    con.commit()
    n = con.execute('SELECT count(*) FROM ing_use').fetchone()[0]
    products = con.execute(
        'SELECT count(DISTINCT d.id) FROM drugs d'
        ' JOIN drug_ing di ON di.drug_id = d.id JOIN ing_use iu ON iu.name = di.name'
        ' WHERE d.id NOT IN (SELECT drug_id FROM clinical)'
    ).fetchone()[0]
    print('ing_use rows: %d' % n)
    print('products with no EDA indication that gain one: %d' % products)
    con.close()


if __name__ == '__main__':
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2])
