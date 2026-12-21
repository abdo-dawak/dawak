#!/usr/bin/env python3
"""Apply one batch of the uses audit to the index.

The audit file has one row per ingredient: id, ingredient, ar_current, المشكلة, ar_fixed, verdict.
Only "متفق" and "معدّل" are applied; "مختلف" waits for the user, and a row with no verdict was
found correct and is left alone.

A corrected line is written to ing_use (the reviewed list the card reads first) and to
ing.ar_short (the fallback), and every product-level row that repeated the old line verbatim is
moved to the new one. A product-level line that says something different is left alone: those are
per-product decisions from earlier rounds, not copies of the substance line.

Usage: python3 tools/apply_uses_audit.py app/src/main/assets/drugs.db <batch.csv>
"""
import csv
import sys

SOURCE_SUFFIX = ' — مصحح في مراجعة استخدامات المواد (دفعة {batch})'
KEEP = {'متفق', 'معدّل'}


def main():
    db_path = sys.argv[1]
    csv_path = sys.argv[2]
    batch = csv_path.rsplit('batch-', 1)[-1].split('-')[0] if 'batch-' in csv_path else '1'
    import sqlite3
    db = sqlite3.connect(db_path)
    rows = list(csv.DictReader(open(csv_path, encoding='utf-8-sig')))

    applied, skipped, unknown = [], [], []
    overrides = 0
    for row in rows:
        verdict = (row.get('verdict') or '').strip()
        name = (row.get('ingredient') or '').strip()
        fixed = (row.get('ar_fixed') or '').strip()
        current = (row.get('ar_current') or '').strip()
        if not verdict:
            continue
        if verdict not in KEEP:
            skipped.append((name, verdict, current))
            continue
        if not fixed:
            skipped.append((name, verdict + ' (بلا نص)', current))
            continue
        if len(fixed) > 100:
            print(f'  ! {name}: {len(fixed)} characters, longer than the 100 rule')
        if '(' in fixed or ')' in fixed:
            print(f'  ! {name}: bracket in the corrected line')
        ing = db.execute('SELECT ar_short FROM ing WHERE name = ?', (name,)).fetchone()
        if ing is None:
            unknown.append(name)
            continue
        use = db.execute('SELECT ar, source FROM ing_use WHERE name = ?', (name,)).fetchone()
        if use is None:
            db.execute(
                'INSERT INTO ing_use(name, tier, en, ar, source) VALUES (?,?,?,?,?)',
                (name, 'who', '', fixed, 'مراجعة استخدامات المواد مقابل EDA وWHO' + SOURCE_SUFFIX.format(batch=batch)),
            )
        else:
            src = use[1] or ''
            if 'مراجعة استخدامات المواد' not in src:
                src = src + SOURCE_SUFFIX.format(batch=batch)
            db.execute('UPDATE ing_use SET ar = ?, source = ? WHERE name = ?', (fixed, src, name))
        db.execute('UPDATE ing SET ar_short = ? WHERE name = ?', (fixed, name))
        # a product row that only repeated the old substance line follows it; anything else stays
        if current:
            overrides += db.execute(
                'UPDATE drug_ing_use SET ar = ? WHERE name = ? AND ar = ?', (fixed, name, current)
            ).rowcount
        products = db.execute('SELECT count(*) FROM drug_ing WHERE name = ?', (name,)).fetchone()[0]
        applied.append((name, current, fixed, products, verdict))

    db.commit()
    applied.sort(key=lambda a: -a[3])
    print(f'batch {batch}: applied {len(applied)} lines, product rows moved {overrides}')
    print(f'skipped {len(skipped)}: ' + ', '.join(f'{n} ({v})' for n, v, _ in skipped))
    if unknown:
        print('not in the index: ' + ', '.join(unknown))
    print('top 5 by products affected:')
    for name, old, new, products, verdict in applied[:5]:
        print(f'  {name} ({products} products, {verdict})')
        print(f'    before: {old}')
        print(f'    after : {new}')


if __name__ == '__main__':
    main()
