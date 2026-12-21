#!/usr/bin/env python3
"""Give the common substances the class a pharmacist would write on the box.

The class column is per product and came from the source as a dot-separated hierarchy
("ANTIBIOTIC.QUINOLONE"). Two things are fixed here, and only on products with one substance:
a class that names only one of the substance's jobs (ACETAMINOPHEN was "ANTIPYRETIC", which says
it brings fever down but not that it is a painkiller), and a class that belongs to a different
product (a single-substance metformin tablet filed under a combined secretagogue class, or a
class field that holds the product's own name).

Usage: python3 tools/fix_common_classes.py app/src/main/assets/drugs.db [--dry-run]
"""
import sqlite3
import sys

# substance -> (new class, the classes it replaces, why)
FIX = {
    'ACETAMINOPHEN': ('ANALGESIC / ANTIPYRETIC', None,
                      'a painkiller as well as a fever reducer'),
    'DICLOFENAC POTASSIUM': ('NSAID.ACETIC ACID DERIVATIVES', ['DICLOFENAC POTASSIUM 50 MG'],
                             'the class field held the product name'),
    'AZITHROMYCIN DIHYDRATE': ('ANTIBIOTIC.MACROLIDE', ['ANTIBIOTIC', 'MACROLIDE ANTIBIOTIC'],
                               'one macrolide class, not three spellings'),
    'ALBUTEROL SULFATE': ('BRONCHODILATOR', ['MUCOLYTIC WITH BRONCHODILATOR'],
                          'a single-substance inhaler is a bronchodilator'),
    'METRONIDAZOLE': ('ANTIPROTOZOAL.NITROIMIDAZOLE',
                      ['ANTIBIOTIC.MACROLIDE.COMBINED WITH NITROIMIDAZOLES', 'LUMINAL AMOEBICIDE',
                       'ANTIPROTOZOAL GEL'],
                      'a single-substance product carried combination and gel classes'),
    'METFORMIN HYDROCHLORIDE': ('ANTI-DIABETIC.BIGUANIDE',
                                ['ANTI-DIABETIC.COMBINED SECRETAGOGUES+SENSITIZERS',
                                 'ANTI-DIABETIC.SECRETAGOGUES.DPP-4 INHIBITORS'],
                                'a single-substance metformin tablet is a biguanide'),
}


def main():
    path = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/assets/drugs.db'
    dry = '--dry-run' in sys.argv
    db = sqlite3.connect(path)
    total = 0
    for name, (new, olds, why) in FIX.items():
        sql = ("UPDATE drugs SET cls = ? WHERE id IN (SELECT d.id FROM drugs d JOIN drug_ing di"
               " ON di.drug_id = d.id WHERE di.name = ?"
               " AND (SELECT count(*) FROM drug_ing x WHERE x.drug_id = d.id) = 1)")
        args = [new, name]
        if olds is not None:
            sql += " AND cls IN (" + ",".join("?" * len(olds)) + ")"
            args += olds
        rows = db.execute(
            "SELECT d.cls, count(*) FROM drugs d JOIN drug_ing di ON di.drug_id = d.id"
            " WHERE di.name = ? AND (SELECT count(*) FROM drug_ing x WHERE x.drug_id = d.id) = 1"
            " GROUP BY d.cls", (name,)).fetchall()
        n = 0 if dry else db.execute(sql, args).rowcount
        total += n
        print(f'== {name} -> {new}  ({n} products, {why})')
        for cls, k in rows:
            if cls != new:
                print(f'     was: {k} x {cls}')
    if not dry:
        db.commit()
    print(f'products reclassified: {total}')


if __name__ == '__main__':
    main()
