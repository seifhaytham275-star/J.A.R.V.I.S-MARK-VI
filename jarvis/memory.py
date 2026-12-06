import sqlite3
from pathlib import Path

DB_PATH = Path.home() / ".jarvis_mark_vi" / "memory.sqlite3"

class MemoryStore:
    def __init__(self):
        DB_PATH.parent.mkdir(parents=True, exist_ok=True)
        with sqlite3.connect(DB_PATH) as db:
            db.execute("""CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at TEXT DEFAULT CURRENT_TIMESTAMP
            )""")
            db.execute("""CREATE TABLE IF NOT EXISTS notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                note TEXT NOT NULL UNIQUE,
                created_at TEXT DEFAULT CURRENT_TIMESTAMP
            )""")

    def add_message(self, role: str, content: str):
        with sqlite3.connect(DB_PATH) as db:
            db.execute("INSERT INTO messages(role, content) VALUES (?, ?)", (role, content))

    def recent_messages(self, limit: int = 16):
        with sqlite3.connect(DB_PATH) as db:
            rows = db.execute("SELECT role, content FROM messages ORDER BY id DESC LIMIT ?", (limit,)).fetchall()
        return [{"role": r, "content": c} for r, c in reversed(rows)]

    def add_note(self, note: str):
        with sqlite3.connect(DB_PATH) as db:
            db.execute("INSERT OR IGNORE INTO notes(note) VALUES (?)", (note.strip(),))

    def notes(self):
        with sqlite3.connect(DB_PATH) as db:
            return [row[0] for row in db.execute("SELECT note FROM notes ORDER BY id DESC LIMIT 30")]
