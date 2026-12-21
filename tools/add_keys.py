#!/usr/bin/env python3
"""Adds the stable product key to a drugs.db before shipping it.

The key is what a favourite is stored against, so it must come from the product itself and not
from its row number: sha1(english name + NUL + arabic name + NUL + manufacturer)[:32].
Run: python3 tools/add_keys.py app/src/main/assets/drugs.db
"""
import hashlib
import sqlite3
import sys

path = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/assets/drugs.db'
con = sqlite3.connect(path)
cur = con.cursor()
cols = [r[1] for r in cur.execute('PRAGMA table_info(drugs)')]
if 'key' not in cols:
    cur.execute('ALTER TABLE drugs ADD COLUMN key TEXT')
rows = cur.execute('SELECT id, en, ar, mfr FROM drugs').fetchall()
upd = []
for i, en, ar, mfr in rows:
    raw = ((en or '') + '\u0000' + (ar or '') + '\u0000' + (mfr or '')).encode('utf-8')
    upd.append((hashlib.sha1(raw).hexdigest()[:32], i))
cur.executemany('UPDATE drugs SET key = ? WHERE id = ?', upd)
cur.execute('CREATE UNIQUE INDEX IF NOT EXISTS ix_drug_key ON drugs(key)')
con.commit()
print('keyed', len(upd), 'rows')
con.close()
