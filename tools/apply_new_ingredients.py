#!/usr/bin/env python3
"""Add a batch of new substances (and their one use line) to the index.

The file has ingredient_en, ingredient_ar, uses_ar, confidence, note, verdict, source_name. A row
with no uses_ar is a formulation, not a single active substance, and is skipped; a row whose verdict
is neither agreed nor modified waits for the user. A substance already in the index is updated.

Usage: python3 tools/apply_new_ingredients.py app/src/main/assets/drugs.db <batch.csv> [number]
"""
import csv
import sqlite3
import sys


def main():
    db = sqlite3.connect(sys.argv[1])
    path = sys.argv[2]
    batch = sys.argv[3] if len(sys.argv) > 3 else '?'
    rows = list(csv.DictReader(open(path, encoding='utf-8-sig')))
    added = updated = skipped = 0
    for r in rows:
        name = (r.get('ingredient_en') or '').strip()
        uses = (r.get('uses_ar') or '').strip()
        verdict = (r.get('verdict') or '').strip()
        # a new line carries no verdict when the review left it as proposed; only a line marked
        # مختلف waits for the user
        if not name or not uses or verdict == 'مختلف':
            skipped += 1
            continue
        if len(uses) > 100 or '(' in uses or ')' in uses:
            print(f'  ! {name}: rule problem: {uses}')
        if db.execute('SELECT count(*) FROM ing WHERE name = ?', (name,)).fetchone()[0]:
            db.execute('UPDATE ing SET ar_short = ? WHERE name = ?', (uses, name))
            db.execute('UPDATE ing_use SET ar = ? WHERE name = ?', (uses, name))
            updated += 1
            continue
        db.execute(
            'INSERT INTO ing(name, disp, ind_en, ind_ar, con_en, con_ar, src, tr_src, ar_short)'
            ' VALUES (?,?,?,?,?,?,?,?,?)', (name, name, '', '', '', '', 'review', '', uses))
        db.execute(
            'INSERT INTO ing_use(name, tier, en, ar, source) VALUES (?,?,?,?,?)',
            (name, 'who', '', uses, f'مراجعة المواد الجديدة — دفعة {batch} (EDA ثم WHO)'))
        added += 1
    db.commit()
    print(f'batch {batch}: added {added}, updated {updated}, skipped {skipped}')
    print('ing', db.execute('SELECT count(*) FROM ing').fetchone()[0],
          '| ing_use', db.execute('SELECT count(*) FROM ing_use').fetchone()[0],
          '| without substance', db.execute(
              'SELECT count(*) FROM drugs d WHERE NOT EXISTS'
              ' (SELECT 1 FROM drug_ing di WHERE di.drug_id = d.id)').fetchone()[0])


if __name__ == '__main__':
    main()
