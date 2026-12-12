"""Store screenshots of Unfurling (see store_shots.py).

The journal is written into the database of the .test app with run-as (the same technique as uitest.seed), with the
date fixed by TIME, so the Day view always shows "Today, Nov 30" and the same checked habits. Nothing random and no
code in the app.
"""
import datetime
import sqlite3
import tempfile
import uuid
from pathlib import Path

TIME = '2026-11-30 10:00'
APP = 'dev.dkarski.unfurling.test'
TODAY = TIME[:10]
# name, icon key, done today
HABITS = [('Read', 'book-open', True), ('Take a walk', 'walk', True), ('Drink water', 'leaf-droplet', True),
          ('Stretch', 'frond', False), ('Rest', 'crozier', True)]


def journal(ui):
    ui.start(); ui.kill()  # creates the database of the current version
    tmp = Path(tempfile.mkdtemp())
    (tmp / 'h.db').write_bytes(ui.adb('exec-out', 'run-as', ui.APP, 'cat', 'databases/habits.db', raw=True))
    db = sqlite3.connect(tmp / 'h.db')
    db.execute('DELETE FROM entry'); db.execute('DELETE FROM habit')
    for i, (name, icon, done) in enumerate(HABITS):
        key = str(uuid.UUID(int=i + 1))
        db.execute('INSERT INTO habit (id, name, icon, position, archived, created_at, updated_at, position_updated_at) '
                   'VALUES (?,?,?,?,0,1,1,1)', (key, name, icon, i))
        if done:
            db.execute('INSERT INTO entry VALUES (?,?,1,1)', (key, TODAY))
    db.execute("UPDATE clock SET last_edit = CASE collection WHEN 'habits' THEN 1 ELSE 0 END, base_edit = 0")
    db.execute('DELETE FROM last_import'); db.execute('DELETE FROM appearance')
    db.commit(); db.close()
    ui._put(tmp / 'h.db', 'databases/habits.db')


def menu(ui):
    ui.tap('Menu')


SHOTS = [
    dict(name='01-journal', reset=dict(language='en'), prepare=journal, steps=[]),
    dict(name='02-menu', reset=dict(language='en'), prepare=journal, steps=[menu]),
    dict(name='03-empty', reset=dict(language='en'), steps=[]),
    dict(name='04-habits', reset=dict(language='en'), prepare=journal,
         steps=[menu, lambda ui: ui.tap('Manage habits')]),
    dict(name='05-data', reset=dict(language='en'), prepare=journal,
         steps=[menu, lambda ui: ui.tap('Settings'), lambda ui: ui.tap('Data')]),
]
