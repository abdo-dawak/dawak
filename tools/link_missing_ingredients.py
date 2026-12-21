#!/usr/bin/env python3
"""Link the products that have no ingredient row to an ingredient the index already carries.

6,742 products have no row in drug_ing, so the uses card cannot be built for them. The
composition string (drugs.sci) is the only thing those rows have to go on. This script reads it,
splits it on + and /, and matches each part against the 1,337 ingredient names:

  1. the part itself, after a small spelling table (SULPHATE/SULFATE, HCL/HYDROCHLORIDE),
  2. the part with its trailing salt or plant-part words dropped (ATROPINE SULPHATE -> ATROPINE),
  3. the base molecule with a salt suffix: the first word of the part, when every remaining word
     is a salt word and the ingredient is that same base with salt words after it
     (DICLOFENAC DIETHYLAMINE -> DICLOFENAC SODIUM).

A first-word match on its own is NOT enough: it mapped SODIUM FUSIDATE to SODIUM ACETATE,
MILK FORMULA STAGE 1 to MILK THISTLE and CARBAMIDE UREA to CARBAMIDE PEROXIDE. Every rule here
therefore keeps the molecule identical and only tolerates a different salt or a plant part.

A product whose substance is not in the index at all (DOMPERIDONE, NIFUROXAZIDE, ACECLOFENAC,
RACECADOTRIL, MESTEROLONE, MAGALDRATE, ...) is left unlinked: its card needs Arabic use text that
the data does not carry, and writing that text is the user's call, not this script's.

Usage: python3 tools/link_missing_ingredients.py app/src/main/assets/drugs.db [--dry-run]
"""
import collections
import re
import sqlite3
import sys

SALT = {
    'HYDROCHLORIDE', 'SULFATE', 'SULFIDE', 'ACETATE', 'CITRATE', 'TARTRATE', 'MALEATE', 'FUMARATE',
    'SUCCINATE', 'PHOSPHATE', 'NITRATE', 'BROMIDE', 'CHLORIDE', 'IODIDE', 'OXIDE', 'HYDROXIDE',
    'CARBONATE', 'BICARBONATE', 'LACTATE', 'GLUCONATE', 'BENZOATE', 'SALICYLATE', 'SODIUM',
    'POTASSIUM', 'CALCIUM', 'MAGNESIUM', 'ZINC', 'DIETHYLAMINE', 'EPOLAMINE', 'OLAMINE',
    'MONOHYDRATE', 'DIHYDRATE', 'TRIHYDRATE', 'ANHYDROUS', 'MESYLATE', 'BESYLATE', 'TOSYLATE',
    'OXALATE', 'PAMOATE', 'DECANOATE', 'ENANTATE', 'PROPIONATE', 'VALERATE', 'BUTYRATE',
    'CAPROATE', 'ACETONIDE', 'PIVOXIL', 'MEDOXOMIL', 'ALUM', 'SUBACETATE',
}
PLANT = {
    'EXTRACT', 'OIL', 'LEAF', 'LEAVES', 'ROOT', 'SEED', 'SEEDS', 'HERB', 'FLOWER', 'FLOWERS',
    'BARK', 'FRUIT', 'POWDER', 'FLUID', 'LIQUID', 'DRY', 'TINCTURE', 'AERIAL', 'PART', 'PARTS',
    'STEM', 'RHIZOME', 'BULB', 'GUM', 'RESIN', 'JUICE', 'PEEL', 'OLEORESIN',
}
# words that name a carrier or a group, never the molecule: a match that starts here is a guess
BLOCK = {
    'SODIUM', 'POTASSIUM', 'CALCIUM', 'MAGNESIUM', 'ZINC', 'IRON', 'FERROUS', 'FERRIC', 'COPPER',
    'MANGANESE', 'AMMONIUM', 'ALUMINIUM', 'ALUMINUM', 'LITHIUM', 'VITAMIN', 'ALCOHOL', 'WATER',
    'OIL', 'MILK', 'ETHYL', 'METHYL', 'PROPYL', 'BENZYL', 'SILVER', 'GOLD', 'BARIUM', 'IODINE',
    'CHLORINE', 'NITROGEN', 'OXYGEN', 'HYDROGEN', 'SULFUR', 'PHOSPHORUS', 'CARBON', 'EXTRACT',
    'PROTEIN', 'ENZYME', 'MULTIVITAMIN', 'MULTIVITAMINS', 'MINERAL', 'MINERALS', 'VITAMINS',
    'AMINO', 'HERBAL', 'NATURAL', 'PURE', 'STERILE', 'DRY', 'LIQUID', 'FLUID', 'POWDER',
    'GRANULES', 'AQUEOUS', 'CONCENTRATED', 'ACTIVATED', 'HYDROLYZED', 'STANDARDIZED', 'BOVINE',
    'HUMAN', 'PORCINE',
}


def norm_part(part):
    q = ' '.join(re.sub(r'[()]', ' ', part).split()).upper()
    return re.sub(r'\bSULPH', 'SULF', q)


def candidates_for(part, ing_names, by_first):
    p = norm_part(part)
    if not p:
        return []
    if p in ing_names:
        return [p]
    words = p.split(' ')
    while len(words) > 1 and (words[-1] in SALT or words[-1] in PLANT):
        words = words[:-1]
        cand = ' '.join(words)
        if cand in ing_names and cand not in BLOCK:
            return [cand]
    base = p.split(' ')[0]
    rest = p.split(' ')[1:]
    if len(base) < 5 or base in BLOCK or not rest:
        return []
    if not all(t in SALT for t in rest):
        return []
    cands = [
        n for n in by_first.get(base, [])
        if n == base or (n.startswith(base + ' ') and all(t in SALT for t in n.split(' ')[1:]))
    ]
    if not cands:
        return []
    if base in cands:
        return [base]
    return sorted(cands, key=lambda n: (len(n), n))


def main():
    path = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/assets/drugs.db'
    dry = '--dry-run' in sys.argv
    db = sqlite3.connect(path)
    ing_names = {r[0] for r in db.execute('SELECT name FROM ing')}
    by_first = collections.defaultdict(list)
    for n in ing_names:
        by_first[n.split(' ')[0]].append(n)
    rows = list(db.execute(
        "SELECT d.id, d.sci FROM drugs d WHERE trim(coalesce(d.sci,'')) <> ''"
        " AND NOT EXISTS (SELECT 1 FROM drug_ing di WHERE di.drug_id = d.id)"
    ))
    linked, mapping, unmatched = [], collections.Counter(), collections.Counter()
    for drug_id, sci in rows:
        parts = [x for x in re.split(r'[+/]', sci) if x.strip()]
        got = []
        for pos, part in enumerate(parts):
            cands = candidates_for(part, ing_names, by_first)
            if cands:
                got.append((drug_id, cands[0], pos))
                mapping[(norm_part(part), cands[0])] += 1
            else:
                unmatched[norm_part(part)] += 1
        if got:
            linked.extend(got)
    if not dry:
        db.executemany('INSERT INTO drug_ing(drug_id, name, pos) VALUES (?,?,?)', linked)
        db.commit()
    drugs = len({r[0] for r in linked})
    print(f'products with no ingredient row: {len(rows)}')
    print(f'linked products: {drugs} ({len(linked)} ingredient rows)')
    print(f'distinct mappings: {len(mapping)}')
    for (part, name), n in mapping.most_common():
        print(f'  {n:4d}  {part} -> {name}')
    left = list(db.execute(
        "SELECT count(*) FROM drugs d WHERE NOT EXISTS (SELECT 1 FROM drug_ing di WHERE di.drug_id = d.id)"
    ))[0][0]
    print(f'products still without an ingredient row: {left}')
    print('top unlinked substances:')
    for part, n in unmatched.most_common(25):
        print(f'  {n:4d}  {part}')


if __name__ == '__main__':
    main()
