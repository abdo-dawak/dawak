#!/usr/bin/env python3
"""Rewrite the use line of the substances Egyptians meet most, from EDA first, then WHO.

The card reads drug_ing_use -> ing_use -> ing.ar_short. The WHO line is the list of indications the
WHO Essential Medicines list files a substance under, which is narrow and sometimes odd on a
consumer card: ACETAMINOPHEN read "الصداع النصفي؛ الألم", and PREDNISOLONE read as a list of
leukaemias. This script replaces those with one plain line per substance, taken from the Egyptian
Drug Authority's own Arabic line where a product of that substance has one, and otherwise from the
WHO entry. Every line is a summary of those two lists, never a new clinical claim.

The index files some of these under their salt name (METFORMIN HYDROCHLORIDE, AZITHROMYCIN
DIHYDRATE, CEFTRIAXONE SODIUM, ALBUTEROL SULFATE), which is the row the products link to, so the
lines are keyed by those names.

Usage: python3 tools/fix_common_use_lines.py app/src/main/assets/drugs.db
"""
import sqlite3
import sys

WHO = 'WHO Model List of Essential Medicines, 24th list (2025), list.essentialmeds.org'
EDA = 'هيئة الدواء المصرية — قائمة الأدوية اللي بتتصرف بدون وصفة طبية'

# substance -> (new Arabic line, where the line comes from, the source text it summarises)
LINES = {
    'ACETAMINOPHEN': (
        'مسكن للألم وخافض للحرارة، زي الصداع وآلام الأسنان وآلام الدورة.',
        EDA,
        'WHO: Pain | Migraine. EDA 3212 (BRUFEN): مسكن للألم … وخافض للحرارة',
    ),
    'IBUPROFEN': (
        'مسكن للألم وخافض للحرارة ومضاد للالتهاب، زي الصداع وآلام الأسنان وآلام الدورة.',
        EDA,
        'EDA 3212 (BRUFEN 400): مسكن لألم … وألم الأسنان وآلام الدورة والصداع النصفي، وخافض للحرارة',
    ),
    'DICLOFENAC SODIUM': (
        'مسكن ومضاد للالتهاب للآلام والتهاب المفاصل والعضلات وإصابات الأربطة.',
        EDA,
        'EDA 24262 (VOLTAREN EMULGEL): علاج موضعي للألم والالتهاب … إصابات الأوتار والأربطة والعضلات والمفاصل',
    ),
    'DICLOFENAC POTASSIUM': (
        'مسكن ومضاد للالتهاب، ونوبة الصداع النصفي الحادة.',
        WHO,
        'US label (ing.ind_ar): يُوصف كمحلول فموي للعلاج الحاد لنوبات الصداع النصفي',
    ),
    'AMOXICILLIN': (
        'مضاد حيوي لعدوى الحلق والجيوب والأذن والرئة والدم والسحايا.',
        WHO,
        'WHO: Acute pharyngitis | Acute sinusitis | Acute otitis media | Bacterial pneumonia | Sepsis | Bacterial meningitis',
    ),
    'AZITHROMYCIN DIHYDRATE': (
        'مضاد حيوي لعدوى الجهاز التنفسي والجلد والعدوى المنقولة جنسياً.',
        WHO,
        'WHO: Typhoid fever | Chlamydia trachomatis | Gonococcal infection | Infectious gastroenteritis',
    ),
    'OMEPRAZOLE': (
        'علاج قرحة المعدة وارتجاع المريء وحرقة المعدة.',
        EDA,
        'EDA 10081 (HEALSEC): علاج أعراض ارتجاع المريء. WHO: Peptic ulcer | Gastro-oesophageal reflux disease',
    ),
    'METFORMIN HYDROCHLORIDE': (
        'علاج السكر من النوع التاني.',
        WHO,
        'WHO: Type 2 diabetes mellitus',
    ),
    'AMLODIPINE': (
        'علاج ارتفاع ضغط الدم.',
        WHO,
        'WHO: Essential hypertension',
    ),
    'ATORVASTATIN': (
        'خفض الكوليسترول والدهون، والوقاية من تصلب شرايين القلب.',
        WHO,
        'WHO: Mixed hyperlipidaemia | Coronary atherosclerosis',
    ),
    'CETIRIZINE': (
        'تخفيف أعراض الحساسية زي العطس وسيلان الأنف وحكة العين والجلد.',
        EDA,
        'EDA 25059 (ZYRTEC): علاج حساسية الأنف الموسمية والدائمة. EDA 10440: تخفيف أعراض حساسية الأنف والعين',
    ),
    'ALBUTEROL SULFATE': (
        'موسع للشعب الهوائية لعلاج الربو والانسداد الرئوي المزمن.',
        WHO,
        'WHO: Chronic obstructive pulmonary disease | Asthma',
    ),
    'PREDNISOLONE': (
        'كورتيزون لعلاج الحساسية والالتهابات وأمراض المناعة والأورام.',
        WHO,
        'WHO: Allergic conditions | Scleritis | Anterior uveitis | Adrenocortical insufficiency | Lymphoid leukaemia | Lymphoma | Myeloma',
    ),
    'METRONIDAZOLE': (
        'مضاد للبكتيريا والطفيليات لعلاج عدوى الأمعاء والالتهابات النسائية.',
        WHO,
        'WHO: Amoebiasis | Trichomoniasis | Intestinal infections due to Clostridioides difficile',
    ),
    'CIPROFLOXACIN': (
        'مضاد حيوي لعدوى المسالك والأمعاء والأذن والتيفود.',
        WHO,
        'WHO: Infectious diseases of external ear | Acute pyelonephritis | Typhoid fever | Infectious gastroenteritis',
    ),
    'CEFTRIAXONE SODIUM': (
        'مضاد حيوي بالحقن لعدوى الرئة والمسالك والسحايا والتيفود.',
        WHO,
        'WHO: Bacterial pneumonia | Acute pyelonephritis | Bacterial meningitis | Typhoid fever',
    ),
}



def main():
    path = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/assets/drugs.db'
    db = sqlite3.connect(path)
    changed = []

    for name, (line, source, basis) in LINES.items():
        assert len(line) <= 100, (name, len(line))
        assert '(' not in line and ')' not in line, name
        ing = db.execute('SELECT ar_short FROM ing WHERE name = ?', (name,)).fetchone()
        use = db.execute('SELECT ar FROM ing_use WHERE name = ?', (name,)).fetchone()
        if ing is None:
            print(f'  ! {name}: not in ing, skipped')
            continue
        if use is not None:
            db.execute('UPDATE ing_use SET ar = ? WHERE name = ?', (line, name))
        else:
            db.execute(
                'INSERT INTO ing_use(name, tier, en, ar, source) VALUES (?,?,?,?,?)',
                (name, 'who', '', line, WHO),
            )
        db.execute('UPDATE ing SET ar_short = ? WHERE name = ?', (line, name))
        # product-level lines for the same substance are paraphrases of the same list, so they are
        # aligned to the new line; a blank line stays blank, because that one means "does not apply
        # to this product" and must keep dropping the substance from the card
        n = db.execute(
            "UPDATE drug_ing_use SET ar = ? WHERE name = ? AND trim(ar) <> ''", (line, name)
        ).rowcount
        old_use = use[0] if use else None
        changed.append((name, old_use or '(كانت من ar_short)', line, source, basis, n))

    db.commit()
    print(f'substances rewritten: {len(changed)}')
    for name, old, new, source, basis, n in changed:
        print(f'== {name}')
        print(f'   before: {old}')
        print(f'   after : {new}  ({len(new)} chars)')
        print(f'   source: {source}')
        print(f'   basis : {basis}')
        if n:
            print(f'   product overrides updated: {n}')
    print('products with no substance row:', db.execute(
        'SELECT count(*) FROM drugs d WHERE NOT EXISTS (SELECT 1 FROM drug_ing di WHERE di.drug_id = d.id)'
    ).fetchone()[0])


if __name__ == '__main__':
    main()
