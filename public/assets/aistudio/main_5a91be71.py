# -*- coding: utf-8 -*-
"""
DARK X INBOX BOT — Complete All-in-One
Userbot (Telethon) + Control Panel (python-telegram-bot)
SQLite Database — Single File
"""

import os
import json
import time
import uuid
import threading
import asyncio
import logging
import sqlite3
import io
import hashlib
import requests
from datetime import datetime, timedelta, timezone

import deepseek as ds
import ecosia_client as eco

from telethon import TelegramClient, events
from telethon.tl.types import User as TelethonUser
from telethon.errors import (
    PhoneCodeExpiredError,
    PhoneCodeInvalidError,
    SessionPasswordNeededError,
    FloodWaitError,
)

from telegram import Update, InlineKeyboardButton, InlineKeyboardMarkup
from telegram.ext import (
    Application,
    CommandHandler,
    MessageHandler,
    CallbackQueryHandler,
    filters,
    ContextTypes,
)

# ============================================================
#  CONFIGURATION — enter your details here
# ============================================================
API_ID        = 37412910           # Telegram API ID (integer)
API_HASH      = "450acf906c12d5f57ec3b565d9411f1c"          # Telegram API Hash
BOT_TOKEN     = "8919108580:AAE-UObCXQkaMtgvMP5otSwikRMKditO2Uw"          # Control Panel Bot Token
ADMIN_ID      = 8007254305           # your Telegram User ID (integer)
DEFAULT_MODEL = "ds_web"    # Default AI model
PAUSE_MINUTES = 20          # minutes the AI stays paused after an admin reply

# ── Voice Transcription (ChatGPT Transcribe API) ──────────────
# Bearer token from your ChatGPT session (HAR capture).
# When it expires, replace it here — no restart needed if you use env var:
#   export CHATGPT_BEARER_TOKEN="eyJ..."
CHATGPT_BEARER_TOKEN = os.getenv(
    "CHATGPT_BEARER_TOKEN",
    "eyJhbGciOiJSUzI1NiIsImtpZCI6IlNsdFlQZ2haN1I1UkFHZzM0em00eF9fc0FrVzAyd2VXT0t6SFlCc2tZNkUiLCJ0eXAiOiJKV1QifQ.eyJhdWQiOlsiaHR0cHM6Ly9hcGkub3BlbmFpLmNvbS92MSJdLCJjbGllbnRfaWQiOiJhcHBfWDh6WTZ2VzJwUTl0UjNkRTduSzFqTDVnSCIsImh0dHBzOi8vYXBpLm9wZW5haS5jb20vYXV0aCI6eyJhbXIiOlsidXJuOm9wZW5haTphbXI6Z29vZ2xlIl0sImNoYXRncHRfbG9naW5fZmluYWxpemVyX2F1dGhfc2Vzc2lvbl9pZCI6ImF1dGhzZXNzX1dVSkt4dWNTRkczSzNhQzNnbjhwSm9ibiIsImNoYXRncHRfbG9naW5fZmluYWxpemVyX2ludml0ZV9pbnRlbnRfYm91bmQiOnRydWUsImlzX3NpZ251cCI6dHJ1ZSwidXNlcl9pZCI6InVzZXIteFJwRDJHS3NzanhTazQyWkZzTEVTemxZIiwiY2hhdGdwdF9hY2NvdW50X3VzZXJfaWQiOiJ1c2VyLXhScEQyR0tzc2p4U2s0MlpGc0xFU3psWV9fZjI1N2UxMjYtMjk5OC00NmUyLWJlODgtNmJjNWU5ODU4MGFhIiwiY2hhdGdwdF9hY2NvdW50X2lkIjoiZjI1N2UxMjYtMjk5OC00NmUyLWJlODgtNmJjNWU5ODU4MGFhIiwiY2hhdGdwdF91c2VyX2lkIjoidXNlci14UnBEMkdLc3NqeFNrNDJaRnNMRVN6bFkiLCJjaGF0Z3B0X3BsYW5fdHlwZSI6ImZyZWUiLCJjaGF0Z3B0X2RhdGFfcmVzaWRlbmN5Ijoibm9fY29uc3RyYWludCIsImNoYXRncHRfY29tcHV0ZV9yZXNpZGVuY3kiOiJub19jb25zdHJhaW50In0sImh0dHBzOi8vYXBpLm9wZW5haS5jb20vcHJvZmlsZSI6eyJlbWFpbCI6ImRhcmt4ZmFoaW0yMDI2QGdtYWlsLmNvbSIsImVtYWlsX3ZlcmlmaWVkIjp0cnVlLCJuYW1lIjoiRmFoaW0ifSwiaXNzIjoiaHR0cHM6Ly9hdXRoLm9wZW5haS5jb20iLCJwd2RfYXV0aF90aW1lIjoxNzk0MjExNDE2ODI1LCJzY3AiOlsib3BlbmlkIiwiZW1haWwiLCJwcm9maWxlIiwib2ZmbGluZV9hY2Nlc3MiLCJtb2RlbC5yZXF1ZXN0IiwibW9kZWwucmVhZCIsIm9yZ2FuaXphdGlvbi5yZWFkIiwib3JnYW5pemF0aW9uLndyaXRlIl0sInNlc3Npb25faWQiOiJhdXRoc2Vzc19XVUpLeHVjU0ZHM0szYUMzZ244cEpvYm4iLCJzbCI6dHJ1ZSwic3ViIjoiZ29vZ2xlLW9hdXRoMnwxMTQ2MDA1NzI0MzIxMTU5MTY2ODgiLCJpYXQiOjE3OTQyMTE0MjAsImV4cCI6MTc5NTA3NTQyMCwianRpIjoiYjViZmM3YzE1YWIwNDkxOGIwZjEyZjdhYjA1Nzk1OGUiLCJuYmYiOjE3OTQyMTE0MjB9.t325lKk6kY9ghAbFEI16p2cG_Ub_dmi85eLTCdIZ8keuF8-x8rbH0WAY_nqfY1B6JkKS-n_1rdr9fdFToYpZ5oNa8OeIY_jfMkheTz7EDEez5R4iJPOSDo9FqSIEG7MOIWnob3omT68qpXQ-sAueAyp-IQniyI49ZG333qgZRCZIS3-wMcp3Igs-rJjfHt8y07NCE0zUr9AdzQ7j5F4F9u2A57ktDneVvG8WhRUpU11OrDXKvCHMaCIfR3JdhoWrEkm3tuXjGrYllCF2JyUTWjx_s8UeDYrXVGFtdM7XqNlCiUHDNJT_AeuCfPrV413F5WHif1IbznRY7zqH7KKRcQ"
)
CHATGPT_OAI_DID        = os.getenv("CHATGPT_OAI_DID",        "6fe7f7d3-3208-448c-b694-050f49d023d7")
CHATGPT_ACCOUNT_ID     = os.getenv("CHATGPT_ACCOUNT_ID",     "f257e126-2998-46e2-be88-6bc5e98580aa")
TIMEZONE      = "Asia/Dhaka"  # the day (stats, daily auto-clear) changes at midnight here; "" = server time
DB_PATH       = "darkxib.db"  # SQLite database path
SESSION_NAME  = "session"   # Telethon session file name

# ============================================================
#  VOICE TRANSCRIPTION — ChatGPT Transcribe API
# ============================================================
_TRANSCRIBE_URL = "https://chatgpt.com/backend-api/transcribe"

def transcribe_voice_sync(file_bytes: bytes, filename: str = "voice.ogg") -> str | None:
    """
    Send an audio file to ChatGPT's transcribe endpoint and return the transcript text.
    Runs synchronously — call via asyncio.to_thread() from async context.
    Returns the transcript string on success, None on any failure.
    """
    try:
        boundary = f"----chatgpt-upload-{uuid.uuid4().hex}"
        # Build multipart body manually to match the exact format ChatGPT expects
        body = (
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            f"Content-Type: audio/ogg\r\n"
            f"\r\n"
        ).encode() + file_bytes + f"\r\n--{boundary}--\r\n".encode()

        headers = {
            "Authorization":        f"Bearer {CHATGPT_BEARER_TOKEN}",
            "oai-did":              CHATGPT_OAI_DID,
            "oai-device-id":        CHATGPT_OAI_DID,
            "chatgpt-account-id":   CHATGPT_ACCOUNT_ID,
            "oai-language":         "en-US",
            "Content-Type":         f"multipart/form-data; boundary={boundary}",
            "User-Agent":           "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 "
                                    "(KHTML, like Gecko) Chrome/154.0.0.0 Mobile Safari/537.36",
            "Origin":               "https://chatgpt.com",
            "Referer":              "https://chatgpt.com/",
            "Accept":               "*/*",
        }

        resp = requests.post(_TRANSCRIBE_URL, data=body, headers=headers, timeout=30)
        if resp.status_code == 200:
            data = resp.json()
            text = (data.get("text") or "").strip()
            if text:
                log.info(f"Voice transcribed: {len(text)} chars")
                return text
            log.warning("Transcribe API returned empty text")
            return None
        else:
            log.warning(f"Transcribe API error: HTTP {resp.status_code} — {resp.text[:200]}")
            return None
    except Exception as e:
        log.error(f"transcribe_voice_sync error: {e}")
        return None

# ============================================================
#  LOGGING
# ============================================================
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s"
)
log = logging.getLogger("darkx")

# ============================================================
#  SYSTEM PROMPT
# ============================================================
SYSTEM_PROMPT_FILE        = os.path.join(os.path.dirname(os.path.abspath(__file__)), "system_prompt.txt")
SYSTEM_PROMPT_BACKUP_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "system_prompt.bak.txt")
FALLBACK_SYSTEM_PROMPT    = (
    "You are an AI assistant answering a Telegram inbox. "
    "Always reply in the same language the user writes in."
)
_sp_cache = {"mtime": None, "text": FALLBACK_SYSTEM_PROMPT}

def get_system_prompt() -> str:
    """The ONE system prompt shared by every model.

    Read from system_prompt.txt (next to main.py) and re-read automatically
    whenever the file changes - no restart needed. Edit it by hand or from the
    bot: Settings -> System Prompt -> Replace (send a .txt file).
    """
    try:
        mtime = os.path.getmtime(SYSTEM_PROMPT_FILE)
        if mtime != _sp_cache["mtime"]:
            with open(SYSTEM_PROMPT_FILE, "r", encoding="utf-8-sig") as f:
                text = f.read().strip()
            if text:
                _sp_cache["text"] = text
                log.info(f"System prompt loaded from file ({len(text)} chars)")
            else:
                log.error("system_prompt.txt is empty - keeping the previous prompt")
            _sp_cache["mtime"] = mtime
        return _sp_cache["text"]
    except FileNotFoundError:
        if _sp_cache["mtime"] != "missing":
            log.error("system_prompt.txt NOT FOUND next to main.py - using a tiny fallback prompt!")
            _sp_cache["mtime"] = "missing"
        return FALLBACK_SYSTEM_PROMPT
    except Exception as e:
        log.error(f"Could not read system_prompt.txt: {e}")
        return _sp_cache["text"]

# ============================================================
#  TIME (bot timezone)
# ============================================================
try:
    from zoneinfo import ZoneInfo
    _TZ = ZoneInfo(TIMEZONE) if TIMEZONE else None
except Exception:
    # zoneinfo/tzdata missing -> fixed UTC+6 for Asia/Dhaka, otherwise server time
    _TZ = timezone(timedelta(hours=6)) if TIMEZONE == "Asia/Dhaka" else None

def now_local():
    """Current time in the bot timezone (naive datetime, same format as stored in the DB)."""
    return datetime.now(_TZ).replace(tzinfo=None) if _TZ else datetime.now()

# ============================================================
#  HTML ESCAPE HELPER — keeps user-controlled content safe
# ============================================================
def he(text):
    """Escape HTML special chars to prevent injection in admin panel."""
    if not text:
        return text
    return (
        str(text)
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )

# ============================================================
#  DATABASE SETUP
# ============================================================
def get_db():
    conn = sqlite3.connect(DB_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn

def init_db():
    conn = get_db()
    c = conn.cursor()

    c.execute("""
        CREATE TABLE IF NOT EXISTS users (
            user_id     INTEGER PRIMARY KEY,
            first_name  TEXT,
            last_name   TEXT,
            username    TEXT,
            first_seen  TEXT,
            last_seen   TEXT,
            total_msgs  INTEGER DEFAULT 0,
            ai_status   TEXT DEFAULT 'active',
            pause_until TEXT
        )
    """)

    c.execute("""
        CREATE TABLE IF NOT EXISTS messages (
            id        INTEGER PRIMARY KEY AUTOINCREMENT,
            user_id   INTEGER,
            role      TEXT,
            content   TEXT,
            timestamp TEXT
        )
    """)

    c.execute("""
        CREATE TABLE IF NOT EXISTS daily_stats (
            date          TEXT PRIMARY KEY,
            total_users   INTEGER DEFAULT 0,
            ai_replies    INTEGER DEFAULT 0,
            admin_replies INTEGER DEFAULT 0,
            skipped       INTEGER DEFAULT 0
        )
    """)

    c.execute("""
        CREATE TABLE IF NOT EXISTS system_log (
            id        INTEGER PRIMARY KEY AUTOINCREMENT,
            event     TEXT,
            detail    TEXT,
            timestamp TEXT
        )
    """)

    c.execute("""
        CREATE TABLE IF NOT EXISTS settings (
            key   TEXT PRIMARY KEY,
            value TEXT
        )
    """)

    # DeepSeek (Web) chat sessions - the conversation itself lives on DeepSeek's server,
    # we only remember which chat belongs to which user.
    c.execute("""
        CREATE TABLE IF NOT EXISTS ds_sessions (
            user_id     INTEGER PRIMARY KEY,
            session_id  TEXT,
            parent_id   INTEGER,
            synced_id   INTEGER DEFAULT 0,
            prompt_hash TEXT,
            updated_at  TEXT
        )
    """)

    # Default settings
    for _k in ("ds_thinking", "ds_search", "ds_files", "daily_clear", "voice_transcript"):
        c.execute("INSERT OR IGNORE INTO settings VALUES (?, 'off')", (_k,))
    for _k in ("last_clear_date", "last_clear_info"):
        c.execute("INSERT OR IGNORE INTO settings VALUES (?, '')", (_k,))
    c.execute("INSERT OR IGNORE INTO settings VALUES ('reply_lock', 'off')")
    c.execute(f"INSERT OR IGNORE INTO settings VALUES ('current_model', '{DEFAULT_MODEL}')")

    conn.commit()
    conn.close()
    log.info("Database initialized.")

# DB thread-safe lock
_db_lock = threading.Lock()

def db_exec(sql, params=()):
    with _db_lock:
        conn = get_db()
        c = conn.cursor()
        c.execute(sql, params)
        conn.commit()
        conn.close()

def db_one(sql, params=()):
    with _db_lock:
        conn = get_db()
        c = conn.cursor()
        c.execute(sql, params)
        row = c.fetchone()
        conn.close()
        return row

def db_all(sql, params=()):
    with _db_lock:
        conn = get_db()
        c = conn.cursor()
        c.execute(sql, params)
        rows = c.fetchall()
        conn.close()
        return rows

# ============================================================
#  SETTINGS HELPERS
# ============================================================
def get_setting(key):
    row = db_one("SELECT value FROM settings WHERE key=?", (key,))
    return row["value"] if row else None

def set_setting(key, value):
    db_exec("INSERT OR REPLACE INTO settings VALUES (?,?)", (key, value))

# ============================================================
#  STATS HELPERS
# ============================================================
def today_str():
    return now_local().strftime("%Y-%m-%d")

def ensure_today_stats():
    db_exec(
        "INSERT OR IGNORE INTO daily_stats (date) VALUES (?)",
        (today_str(),)
    )

def inc_stat(col):
    ensure_today_stats()
    db_exec(f"UPDATE daily_stats SET {col}={col}+1 WHERE date=?", (today_str(),))

def get_today_stats():
    ensure_today_stats()
    return db_one("SELECT * FROM daily_stats WHERE date=?", (today_str(),))

# ============================================================
#  SYSTEM LOG HELPERS
# ============================================================
def add_log(event, detail=""):
    ts = now_local().strftime("%Y-%m-%d %H:%M:%S")
    db_exec(
        "INSERT INTO system_log (event, detail, timestamp) VALUES (?,?,?)",
        (event, detail, ts)
    )

def get_logs(limit=20):
    return db_all(
        "SELECT * FROM system_log ORDER BY id DESC LIMIT ?",
        (limit,)
    )

# ============================================================
#  USER HELPERS
# ============================================================
def save_or_update_user(user_id, first_name, last_name, username):
    now = now_local().strftime("%Y-%m-%d %H:%M:%S")
    existing = db_one("SELECT * FROM users WHERE user_id=?", (user_id,))
    if existing:
        db_exec(
            """UPDATE users SET
               first_name=?, last_name=?, username=?,
               last_seen=?, total_msgs=total_msgs+1
               WHERE user_id=?""",
            (first_name, last_name, username, now, user_id)
        )
    else:
        db_exec(
            """INSERT INTO users
               (user_id, first_name, last_name, username, first_seen, last_seen, total_msgs)
               VALUES (?,?,?,?,?,?,1)""",
            (user_id, first_name, last_name, username, now, now)
        )
        # Track unique user in daily stats
        ensure_today_stats()
        db_exec(
            "UPDATE daily_stats SET total_users=total_users+1 WHERE date=?",
            (today_str(),)
        )

def get_user(user_id):
    return db_one("SELECT * FROM users WHERE user_id=?", (user_id,))

def get_ai_status(user_id):
    """Returns 'active' or 'paused'. Auto-resumes if expired."""
    row = db_one("SELECT ai_status, pause_until FROM users WHERE user_id=?", (user_id,))
    if not row:
        return "active"
    if row["ai_status"] == "paused" and row["pause_until"]:
        try:
            until = datetime.strptime(row["pause_until"], "%Y-%m-%d %H:%M:%S")
            if now_local() >= until:
                db_exec(
                    "UPDATE users SET ai_status='active', pause_until=NULL WHERE user_id=?",
                    (user_id,)
                )
                add_log("AI_RESUME", f"user_id={user_id} (Auto - expired)")
                return "active"
        except Exception:
            pass
    return row["ai_status"] if row else "active"

def pause_user(user_id, minutes=None, manual=False):
    """Pause the AI for one user.
    - timed pause (default): after an admin reply, auto-resumes after `minutes`
    - manual=True: paused until the admin presses Resume (never auto-resumes)"""
    if manual:
        until = None
    else:
        if minutes is None:
            minutes = PAUSE_MINUTES
        until = (now_local() + timedelta(minutes=minutes)).strftime("%Y-%m-%d %H:%M:%S")
    db_exec(
        "UPDATE users SET ai_status='paused', pause_until=? WHERE user_id=?",
        (until, user_id)
    )
    user = get_user(user_id)
    name = user["username"] if user and user["username"] else str(user_id)
    add_log("AI_PAUSE", f"@{name} — " + ("Manual (until resumed)" if manual else "Admin replied"))

def is_manually_paused(user_id):
    row = db_one("SELECT ai_status, pause_until FROM users WHERE user_id=?", (user_id,))
    return bool(row and row["ai_status"] == "paused" and not row["pause_until"])

def resume_user(user_id):
    db_exec(
        "UPDATE users SET ai_status='active', pause_until=NULL WHERE user_id=?",
        (user_id,)
    )
    user = get_user(user_id)
    name = user["username"] if user and user["username"] else str(user_id)
    add_log("AI_RESUME", f"@{name} (Manual)")

def count_active_today():
    """Distinct users who messaged today (same rule as the Users list)."""
    row = db_one("SELECT COUNT(*) AS n FROM users WHERE DATE(last_seen) = ?", (today_str(),))
    return row["n"] if row else 0

def get_today_users():
    """Users who messaged today"""
    today = today_str()
    return db_all(
        """SELECT u.* FROM users u
           WHERE DATE(u.last_seen) = ?
           ORDER BY u.last_seen DESC""",
        (today,)
    )

def get_paused_count():
    rows = db_all("SELECT user_id, pause_until FROM users WHERE ai_status='paused'")
    count = 0
    for r in rows:
        if not r["pause_until"]:
            count += 1            # manual pause: stays until the admin resumes
            continue
        try:
            until = datetime.strptime(r["pause_until"], "%Y-%m-%d %H:%M:%S")
            if now_local() < until:
                count += 1
        except Exception:
            pass
    return count

# ============================================================
#  MESSAGE / MEMORY HELPERS
# ============================================================
MEM_LIMIT = 150  # max messages per user = 75 rounds (user+assistant)

def save_message(user_id, role, content):
    ts = now_local().strftime("%Y-%m-%d %H:%M:%S")
    db_exec(
        "INSERT INTO messages (user_id, role, content, timestamp) VALUES (?,?,?,?)",
        (user_id, role, content, ts)
    )

def trim_memory(user_id):
    # trim once — called after both messages are saved
    db_exec(
        """DELETE FROM messages WHERE user_id=? AND id NOT IN (
               SELECT id FROM messages WHERE user_id=? ORDER BY id DESC LIMIT ?
           )""",
        (user_id, user_id, MEM_LIMIT)
    )

def _user_info_block(user_id):
    """[USER INFO] block (name + username + user_id) put after the system prompt."""
    user = get_user(user_id)
    if user:
        name_parts = []
        if user["first_name"]:
            name_parts.append(user["first_name"])
        if user["last_name"]:
            name_parts.append(user["last_name"])
        full_name = " ".join(name_parts) if name_parts else "Unknown"
        uname = f"@{user['username']}" if user["username"] else "N/A"
        return (
            f"[USER INFO]\n"
            f"Name: {full_name}\n"
            f"Username: {uname}\n"
            f"User ID: {user_id}"
        )
    return (
        f"[USER INFO]\n"
        f"Name: Unknown\n"
        f"Username: N/A\n"
        f"User ID: {user_id}"
    )

def get_memory(user_id):
    """
    Returns list of dicts for AI call.
    Format: system prompt → user info block → conversation history
    """
    user = get_user(user_id)
    rows = db_all(
        "SELECT role, content FROM messages WHERE user_id=? ORDER BY id ASC",
        (user_id,)
    )

    user_info_block = _user_info_block(user_id)

    messages = [
        {"role": "user", "content": get_system_prompt() + "\n\n" + user_info_block},
        {"role": "assistant", "content": "Understood. I will follow all rules and assist accordingly."},
    ]

    for r in rows:
        messages.append({"role": r["role"], "content": r["content"]})

    return messages

def clear_memory(user_id):
    db_exec("DELETE FROM messages WHERE user_id=?", (user_id,))
    user = get_user(user_id)
    name = user["username"] if user and user["username"] else str(user_id)
    add_log("MEMORY_CLEAR", f"@{name}")

def get_last_messages(user_id, limit=10):
    return db_all(
        "SELECT role, content, timestamp FROM messages WHERE user_id=? ORDER BY id DESC LIMIT ?",
        (user_id, limit)
    )

# ============================================================
#  AI MODELS
# ============================================================

# --- Firebase token for Multi-Search ---
FIREBASE_KEY = "AIzaSyA27E7jUV8osRY7NzwP2fZwGoTkp5gJhZw"
SEARCH_URL   = "https://ai-multi-search-backend-321697147922.europe-west6.run.app/ask"
FB_HEADERS   = {
    "User-Agent": "Dalvik/2.1.0 (Linux; U; Android 16; 2311DRK48G)",
    "Content-Type": "application/json",
    "X-Android-Package": "com.lmtechstudio.aimultisearch",
    "X-Android-Cert": "5D08264B44E0E53FBCCC70B4F016474CC6C5AB5C",
    "X-Client-Version": "Android/Fallback/X23001000/FirebaseCore-Android",
    "X-Firebase-GMPID": "1:321697147922:android:26e6fb8e30dcc23dfffccb",
    "X-Firebase-Client": "H4sIAAAAAAAA_6tWykhNLCpJSk0sKVayio7VUSpLLSrOzM9TslIyUqoFAFyivEQfAAAA",
}
SEARCH_CFG = {}
_fb_tok, _fb_tok_exp, _fb_lock = None, 0, threading.Lock()

def _get_fb_token():
    global _fb_tok, _fb_tok_exp
    with _fb_lock:
        if _fb_tok and time.time() < _fb_tok_exp - 60:
            return _fb_tok
        try:
            r = requests.post(
                "https://www.googleapis.com/identitytoolkit/v3/relyingparty/signupNewUser",
                params={"key": FIREBASE_KEY},
                data=json.dumps({"clientType": "CLIENT_TYPE_ANDROID"}),
                headers=FB_HEADERS,
                timeout=30,
            )
            r.raise_for_status()
            d = r.json()
            if "idToken" not in d:
                raise RuntimeError(f"Firebase token missing idToken: {d}")
            _fb_tok = "Bearer " + d["idToken"]
            _fb_tok_exp = time.time() + int(d.get("expiresIn", 3600))
            return _fb_tok
        except Exception as e:
            log.error(f"Firebase token error: {e}")
            raise RuntimeError(f"Firebase authentication failed: {e}")


# --- DeepAI ---
DEEPAI_URL = "https://api.deepai.org/hacking_is_a_serious_crime"
DEEPAI_KEY = "tryit-71209460785-0d83ccc5af9bd7a408f4328b46b4d79egfr"
_deepai_sessions = {}  # user_id -> session uuid
_DEEPAI_SESSION_LIMIT = 500

def _call_deepai(user_id, messages, text):
    # Prevent a memory leak: drop old entries when the session dict grows
    if len(_deepai_sessions) >= _DEEPAI_SESSION_LIMIT and user_id not in _deepai_sessions:
        # delete the oldest half
        keys = list(_deepai_sessions.keys())
        for k in keys[:len(keys)//2]:
            del _deepai_sessions[k]
    sid = _deepai_sessions.setdefault(user_id, str(uuid.uuid4()))
    r = requests.post(
        DEEPAI_URL,
        data={
            "chat_style": "chat",
            "chatHistory": json.dumps(messages),
            "model": "standard",
            "session_uuid": sid,
            "enabled_tools": json.dumps(["image_generator", "image_editor"]),
        },
        headers={
            "User-Agent": "Mozilla/5.0",
            "Accept": "*/*",
            "api-key": DEEPAI_KEY,
            "Origin": "https://deepai.org",
        },
        timeout=90,
    )
    try:
        d = r.json()
        return d.get("output") or d.get("response") or d.get("text") or r.text
    except Exception:
        return r.text

# --- Multi-Search ---
def _call_multisearch(user_id, messages, provider):
    cfg = SEARCH_CFG[provider]
    # skip the first two (system prompt + assistant ack),
    # skip the last one too, because it is sent separately as "User question:"
    real_history = messages[2:-1] if len(messages) > 3 else []
    context_str = "\n".join(
        [f"{m['role'].upper()}: {m['content']}" for m in real_history
         if m["role"] in ("user", "assistant")][-20:]
    )
    current_question = messages[-1]["content"] if messages else ""
    prompt = (
        get_system_prompt() + "\n\n" +
        ("Conversation context:\n" + context_str + "\n\n" if context_str else "") +
        "No tables. No pipe characters.\n\nUser question:\n" +
        current_question
    )
    r = requests.post(
        SEARCH_URL,
        data=json.dumps({
            "provider": provider,
            "prompt": prompt,
            "plan": "ULTRA",
            "app_version": cfg["app_version"],
        }),
        headers={
            "User-Agent": "okhttp/4.12.0",
            "Accept-Encoding": "gzip",
            "authorization": _get_fb_token(),
            "x-plan": "ULTRA",
            "x-app-version": cfg["app_version"],
            "x-search-id": cfg["search_id"],
            "x-search-expected": "2",
            "content-type": "application/json; charset=utf-8",
        },
        timeout=90,
    )
    d = r.json()
    if d.get("ok"):
        return d.get("answer", "")
    raise RuntimeError(d.get("message", "MultiSearch error"))

# --- AI Chat Bot ---
AICHAT_URL = "https://us-central1-ai-chat-bot-bf47e.cloudfunctions.net/chat_function_android"
AICHAT_HEADERS = {
    "content-type": "application/json; charset=utf-8",
    "accept-encoding": "gzip",
    "user-agent": "Dalvik/2.1.0 (Linux; U; Android 14; SM-X910N Build/UQ1A.240205.07241537)",
    "firebase-instance-id-token": "abc1234:deadbeefdeadbeefdeadbeefdeadbeef",
    "X-Android-Package": "com.open.ai.chat.bot.ask.questions",
    "X-Android-Cert": "085878EDBA0200080CA6CD94242C6ADBE21F28BA",
}

def _call_aichat(messages, model):
    last_err = ""
    for fmt in (1, 2):
        payload = (
            {"data": {"messages": messages, "model": model}}
            if fmt == 1
            else {"model": model, "messages": messages}
        )
        try:
            r = requests.post(AICHAT_URL, json=payload, headers=AICHAT_HEADERS, timeout=90)
        except requests.exceptions.ConnectionError:
            raise RuntimeError("Cannot connect to the AI Chat server")
        except requests.exceptions.Timeout:
            raise RuntimeError("AI Chat server timed out")
        if r.status_code != 200:
            last_err = f"HTTP {r.status_code}"
            continue
        d = r.json()
        result = d.get("result", d)
        try:
            return result["choices"][0]["message"]["content"]
        except Exception:
            last_err = f"Unexpected response: {str(d)[:100]}"
            continue
    raise RuntimeError(f"AI Chat ({model}) failed: {last_err}")

# --- Model map ---
MODELS = [
    ("ds_web",    "⚡ DARK X Pro"),
    ("ecosia",    "🌿 DARK X Lite"),
    ("deepai",    "🧠 DARK X Think"),
    ("gpt4o",     "🔥 Blaze"),
    ("gpt4omini", "💨 Swift"),
    ("o1",        "🎯 Apex"),
    ("o1mini",    "🎯 Apex Lite"),
    ("haiku",     "🌙 Luna"),
    ("sonnet",    "👑 Nova"),
]
MODEL_MAP = dict(MODELS)

AICHAT_MODEL_IDS = {
    "gpt4o":     "gpt-4o",
    "gpt4omini": "gpt-4o-mini",
    "o1":        "o1",
    "o1mini":    "o1-mini",

    "haiku":     "claude-3-5-haiku-latest",
    "sonnet":    "claude-3-5-sonnet-latest",
}

# ============================================================
#  PER-USER LOCK  (one AI call at a time per user -> memory stays in order)
# ============================================================
_USER_LOCKS = {}
_USER_LOCKS_GUARD = threading.Lock()

def _user_lock(user_id):
    with _USER_LOCKS_GUARD:
        lk = _USER_LOCKS.get(user_id)
        if lk is None:
            lk = _USER_LOCKS[user_id] = threading.RLock()
        return lk

# ============================================================
#  🔵 DEEPSEEK (WEB) — session handling
#  DeepSeek remembers the conversation on ITS server. We only store, per user:
#    session_id  – which DeepSeek chat belongs to the user
#    parent_id   – last message id of that chat
#    synced_id   – last local message DeepSeek has already seen (messages saved
#                  while the AI was paused / by the admin / by another model are
#                  sent along with the next question so DeepSeek stays in sync)
#    prompt_hash – which system prompt that chat was started with
# ============================================================
DS_SEED_ROWS    = 20     # recent messages carried into a NEW DeepSeek chat
DS_MISSED_ROWS  = 30     # max unseen messages sent along with a follow-up
DS_ROW_CHARS    = 1500   # each carried message is cut to this many chars
DS_MAX_FILE_MB  = 15     # biggest customer file we upload to DeepSeek
DS_MAX_FILES    = 10     # files/photos per message (a Telegram album holds up to 10)
ALBUM_WAIT      = 1.5    # seconds to wait for the other photos of an album
DS_DEFAULT_FILE_PROMPT = (
    "The user sent one or more files or images without any message. Look at all of them "
    "and reply naturally, as you would to a normal message in this chat, in the user's language."
)

def _files_note(names, caption=""):
    """Readable memory/log note for files a customer sent."""
    if len(names) == 1:
        note = f"[User sent a file: {names[0]}]"
    else:
        note = f"[User sent {len(names)} files: {', '.join(names)}]"
    return note + (f" {caption}" if caption else "")

def _prompt_hash(text):
    return hashlib.sha1(text.encode("utf-8")).hexdigest()[:12]

def get_ds_session(user_id):
    return db_one("SELECT * FROM ds_sessions WHERE user_id=?", (user_id,))

def _rows_text(rows):
    out = []
    for r in rows:
        who = "USER" if r["role"] == "user" else "ASSISTANT"
        out.append(f"{who}: {(r['content'] or '')[:DS_ROW_CHARS]}")
    return "\n".join(out)

def _ds_first_prompt(user_id, system_prompt, text):
    """First message of a NEW DeepSeek chat: system prompt + user info + recent history."""
    rows = db_all(
        "SELECT role, content FROM messages WHERE user_id=? ORDER BY id DESC LIMIT ?",
        (user_id, DS_SEED_ROWS)
    )
    rows = list(reversed(rows))
    parts = [system_prompt, _user_info_block(user_id)]
    if rows:
        parts.append(
            "[Earlier conversation with this user - context only, do not repeat it]\n"
            + _rows_text(rows) + "\n[End of earlier conversation]"
        )
    parts.append(text)
    return "\n\n".join(parts)

def _ds_followup_prompt(user_id, synced_id, text):
    """Follow-up in an existing chat: add anything DeepSeek has not seen yet."""
    rows = db_all(
        "SELECT role, content FROM messages WHERE user_id=? AND id>? ORDER BY id ASC",
        (user_id, synced_id or 0)
    )
    rows = rows[-DS_MISSED_ROWS:]
    if not rows:
        return text
    return (
        "[Messages in this chat that you have not seen yet - context only]\n"
        + _rows_text(rows) + "\n[End]\n\n" + text
    )

def _call_ds_web(user_id, text, files=None):
    """Returns (reply_text, state_to_commit). Raises RuntimeError on failure."""
    thinking = get_setting("ds_thinking") == "on"
    search   = get_setting("ds_search")   == "on"
    sp       = get_system_prompt()
    phash    = _prompt_hash(sp)

    row   = get_ds_session(user_id)
    fresh = (row is None) or (not row["session_id"]) or (row["prompt_hash"] != phash)

    # system prompt was changed -> the old DeepSeek chat is obsolete, remove it
    if row and row["session_id"] and row["prompt_hash"] != phash:
        threading.Thread(target=ds.delete_ds_session, args=(row["session_id"],), daemon=True).start()

    file_ids = []
    if files:
        from concurrent.futures import ThreadPoolExecutor
        with ThreadPoolExecutor(max_workers=min(3, len(files))) as pool:
            uploaded = list(pool.map(lambda f: ds.upload_file_to_deepseek(f[0], f[1]), files))
        file_ids = [fid for fid in uploaded if fid]
        if len(file_ids) < len(files):
            log.warning(f"DeepSeek: {len(files) - len(file_ids)} of {len(files)} files could not be uploaded "
                        f"({ds.LAST_UPLOAD_ERROR or 'unknown'})")
        if not file_ids:
            raise RuntimeError(f"DeepSeek file upload failed ({ds.LAST_UPLOAD_ERROR or 'unknown'})")

    def run(new_chat):
        if new_chat:
            prompt = _ds_first_prompt(user_id, sp, text)
            sid, pid = None, None
        else:
            prompt = _ds_followup_prompt(user_id, row["synced_id"], text)
            sid, pid = row["session_id"], row["parent_id"]
        return ds.deepseek_chat(prompt, sid, pid, thinking, search, file_ids)

    res = run(fresh)
    if res["error"] and not fresh:
        # the stored chat is unusable (deleted on the website, expired ...) -> start a new one
        log.warning(f"DeepSeek chat for user {user_id} failed ({res['error']}) - starting a new chat")
        res = run(True)
    if res["error"]:
        raise RuntimeError(f"DeepSeek: {res['error']}")

    reply = (res["text"] or "").strip()
    if not reply:
        raise RuntimeError("DeepSeek: empty reply")
    return reply, {
        "sid":   res["ds_session_id"],
        "pid":   res["parent_message_id"],
        "phash": phash,
    }

def _ds_commit(user_id, st):
    """Remember the DeepSeek chat after a successful turn."""
    if st["pid"] is None:
        # without the last message id DeepSeek could not continue this chat -> next time start fresh
        db_exec("DELETE FROM ds_sessions WHERE user_id=?", (user_id,))
        return
    row = db_one("SELECT MAX(id) AS m FROM messages WHERE user_id=?", (user_id,))
    last_id = (row["m"] if row and row["m"] else 0)
    db_exec(
        """INSERT OR REPLACE INTO ds_sessions
           (user_id, session_id, parent_id, synced_id, prompt_hash, updated_at)
           VALUES (?,?,?,?,?,?)""",
        (user_id, st["sid"], st["pid"], last_id, st["phash"],
         now_local().strftime("%Y-%m-%d %H:%M:%S"))
    )

def clear_ds_session(user_id):
    """Delete the user's DeepSeek chat (server + local record).
    Returns a short HTML note for the admin ('' if the user had no DeepSeek chat)."""
    with _user_lock(user_id):
        row = get_ds_session(user_id)
        if not row:
            return ""
        ok = bool(row["session_id"]) and ds.delete_ds_session(row["session_id"])
        db_exec("DELETE FROM ds_sessions WHERE user_id=?", (user_id,))
        add_log("DS_SESSION_CLEAR", f"user_id={user_id} server_deleted={ok}")
    if ok:
        return "\n⚡ DARK X Pro chat deleted ✅"
    return ("\n⚠️ DARK X Pro chat could not be deleted on the server "
            "(it may stay in your DARK X Pro history), but it will never be used again.")

# ============================================================
#  🧹 CLEAR ALL MEMORY  +  DAILY AUTO-CLEAR
# ============================================================
def clear_all_memory():
    """Delete the memory of EVERY user: stored messages + their DeepSeek chats.
    Afterwards no model remembers anything. Returns a summary dict."""
    from concurrent.futures import ThreadPoolExecutor

    total_msgs = (db_one("SELECT COUNT(*) AS n FROM messages") or {"n": 0})["n"]
    ids = {r["user_id"] for r in db_all("SELECT DISTINCT user_id FROM messages")}
    ids |= {r["user_id"] for r in db_all("SELECT user_id FROM ds_sessions")}

    def one(uid):
        with _user_lock(uid):                        # never in the middle of an AI call
            row = get_ds_session(uid)
            deleted = None
            if row:
                deleted = bool(row["session_id"]) and ds.delete_ds_session(row["session_id"])
                db_exec("DELETE FROM ds_sessions WHERE user_id=?", (uid,))
            db_exec("DELETE FROM messages WHERE user_id=?", (uid,))
            return deleted

    with ThreadPoolExecutor(max_workers=4) as pool:
        results = list(pool.map(one, ids))

    summary = {
        "users":     len(ids),
        "messages":  total_msgs,
        "ds_ok":     sum(1 for r in results if r is True),
        "ds_failed": sum(1 for r in results if r is False),
    }
    add_log("MEMORY_CLEAR_ALL",
            f"users={summary['users']} messages={summary['messages']} "
            f"deepseek_deleted={summary['ds_ok']} deepseek_failed={summary['ds_failed']}")
    return summary

def summary_text(summary):
    txt = (
        f"👥 Users cleared: <b>{summary['users']}</b>\n"
        f"💬 Messages deleted: <b>{summary['messages']}</b>\n"
        f"⚡ DARK X Pro chats deleted: <b>{summary['ds_ok']}</b>"
    )
    if summary["ds_failed"]:
        txt += f"\n⚠️ DARK X Pro chats that could not be deleted on the server: <b>{summary['ds_failed']}</b> (they will never be used again)"
    return txt

def _daily_clear_check():
    """Called every ~30 s. When Daily Auto-Clear is ON and the date has changed since the
    last clear, wipe everyone's memory. Returns the summary dict if it ran, else None."""
    if get_setting("daily_clear") != "on":
        return None
    today = today_str()
    last = get_setting("last_clear_date") or ""
    if last == today:
        return None
    if not last:                       # just switched on -> wait for the next date change
        set_setting("last_clear_date", today)
        return None
    summary = clear_all_memory()
    set_setting("last_clear_date", today)
    set_setting(
        "last_clear_info",
        f"{now_local().strftime('%d %b %Y — %I:%M %p')} · {summary['users']} users, {summary['messages']} messages"
    )
    return summary

# ============================================================
#  MAIN AI CALL
# ============================================================
def call_ai(user_id, text):
    """Text message -> AI reply (or None on failure)."""
    with _user_lock(user_id):
        return _call_ai_locked(user_id, text, None)

def call_ai_files(user_id, caption, files):
    """Customer sent one or several photos/files [(bytes, name), ...]
    (DeepSeek (Web) only) -> AI reply (or None)."""
    with _user_lock(user_id):
        return _call_ai_locked(user_id, caption, list(files))

def call_ai_file(user_id, caption, raw, filename):
    return call_ai_files(user_id, caption, [(raw, filename)])

def _call_ai_locked(user_id, text, files):
    """
    1. Memory load from DB
    2. Call the selected model (all models use the same system prompt)
    3. Save user message + reply to DB
    4. Return reply text
    """
    model_key = get_setting("current_model") or DEFAULT_MODEL
    if files and model_key != "ds_web":
        return None

    if files:
        saved_user_text = _files_note([f[1] for f in files], text)
        ds_text = text or DS_DEFAULT_FILE_PROMPT
    else:
        saved_user_text = text
        ds_text = text

    messages = get_memory(user_id)

    # Add current message to messages list for API (not saved to the DB yet)
    messages.append({"role": "user", "content": ds_text})

    reply = None
    last_err = None
    ds_state = None

    for attempt in range(2):
        try:
            if model_key == "ds_web":
                reply, ds_state = _call_ds_web(user_id, ds_text, files)
            elif model_key == "ecosia":
                reply = eco.chat_messages(messages)
            elif model_key == "deepai":
                reply = _call_deepai(user_id, messages, text)
            elif model_key in AICHAT_MODEL_IDS:
                reply = _call_aichat(messages, AICHAT_MODEL_IDS[model_key])
            else:
                raise ValueError(f"Unknown model: {model_key}")
            break
        except Exception as e:
            last_err = str(e)
            log.error(f"AI call attempt {attempt+1} failed: {e}")
            if attempt == 0:
                time.sleep(2)

    if reply is None:
        add_log("ERROR", f"user_id={user_id} — {last_err}")
        return None

    # Empty string reply filter — Telegram does not allow empty messages
    if not reply or not reply.strip():
        add_log("ERROR", f"user_id={user_id} — AI returned empty reply")
        return None

    reply = reply.strip()

    # save both messages (user + assistant) only when the AI succeeded
    save_message(user_id, "user", saved_user_text)
    save_message(user_id, "assistant", reply)
    trim_memory(user_id)  # trim once, after both saves
    if ds_state:
        _ds_commit(user_id, ds_state)
    return reply

# ============================================================
#  AUTO-RESUME BACKGROUND TASK
# ============================================================
async def auto_resume_task():
    """Every minute: checks paused users and auto-resumes the expired ones"""
    while True:
        try:
            rows = db_all(
                "SELECT user_id, pause_until FROM users WHERE ai_status='paused'"
            )
            now = now_local()
            for row in rows:
                if row["pause_until"]:
                    try:
                        until = datetime.strptime(row["pause_until"], "%Y-%m-%d %H:%M:%S")
                        if now >= until:
                            db_exec(
                                "UPDATE users SET ai_status='active', pause_until=NULL WHERE user_id=?",
                                (row["user_id"],)
                            )
                            user = get_user(row["user_id"])
                            name = user["username"] if user and user["username"] else str(row["user_id"])
                            add_log("AI_RESUME", f"@{name} (Auto)")
                            log.info(f"Auto-resumed user {row['user_id']}")
                    except Exception as e:
                        log.error(f"Auto-resume error: {e}")
        except Exception as e:
            log.error(f"Auto-resume task error: {e}")
        await asyncio.sleep(60)

_panel_bot = None   # control-panel bot instance (set at startup) — used to notify the admin

async def daily_clear_task():
    """Every 30 s: run the Daily Auto-Clear check (does nothing unless it is switched ON)."""
    while True:
        try:
            summary = await asyncio.to_thread(_daily_clear_check)
            if summary and _panel_bot:
                await _panel_bot.send_message(
                    ADMIN_ID,
                    "🧹 <b>Daily auto-clear done</b>\n\n" + summary_text(summary),
                    parse_mode="HTML",
                )
        except Exception as e:
            log.error(f"Daily auto-clear error: {e}")
        await asyncio.sleep(30)

# ============================================================
#  USERBOT (TELETHON)
# ============================================================
userbot = TelegramClient(SESSION_NAME, API_ID, API_HASH)

# ============================================================
#  LOGIN STATE
# ============================================================
# tracks the admin state for the login flow
# state: None / 'waiting_phone' / 'waiting_otp' / 'waiting_2fa'
_login_state  = {"state": None, "phone": None, "phone_code_hash": None, "code_sent_at": None}
_userbot_ready = False  # whether the userbot is logged in

_ALBUMS = {}   # (chat_id, grouped_id) -> [events] while an album is being collected

def _dm_file_info(event):
    """(kind, filename, size_bytes) for a photo / plain document, else None.
    Voice notes, audio, video, stickers and GIFs are not sent to DeepSeek."""
    try:
        if event.photo:
            return ("photo", "image.jpg", (event.file.size if event.file else 0) or 0)
        if event.document and not (
            event.voice or event.audio or event.video or event.video_note
            or event.sticker or event.gif
        ):
            f = event.file
            name = (f.name if f and f.name else None) or ("file" + ((f.ext if f else "") or ""))
            return ("document", name, (f.size if f else 0) or 0)
    except Exception:
        pass
    return None

@userbot.on(events.NewMessage(incoming=True, func=lambda e: e.is_private))
async def on_incoming_dm(event):
    """Runs whenever someone sends a DM"""
    try:
        sender = await event.get_sender()
        if not isinstance(sender, TelethonUser):
            return
        if sender.bot:
            return

        user_id   = sender.id
        first_name = sender.first_name or ""
        last_name  = sender.last_name or None
        username   = sender.username or None
        text       = event.raw_text or ""

        # ── Voice / audio message → transcribe if the setting is ON ──────────
        is_voice = bool(event.voice or event.audio)
        if is_voice and get_setting("voice_transcript") == "on":
            try:
                voice_bytes = await event.download_media(file=bytes)
                transcript = await asyncio.to_thread(
                    transcribe_voice_sync, voice_bytes, "voice.ogg"
                )
                if transcript:
                    text = f"[🎙️ Voice message]: {transcript}"
                    log.info(f"Voice note from {user_id} transcribed: {repr(text[:80])}")
                else:
                    # transcription failed — skip silently (don't reply gibberish)
                    add_log("SKIP", f"Voice transcription failed — user_id={user_id}")
                    return
            except Exception as _ve:
                log.error(f"Voice download/transcribe error: {_ve}")
                add_log("SKIP", f"Voice error — user_id={user_id}")
                return

        # Photo / file from the customer: only handled when the selected model is
        # DeepSeek (Web) and its File Upload switch is ON. Otherwise it is ignored
        # exactly as before (a caption, if any, is still answered as normal text).
        file_info = _dm_file_info(event)
        use_file = bool(
            file_info
            and (get_setting("current_model") or DEFAULT_MODEL) == "ds_web"
            and get_setting("ds_files") == "on"
        )

        if not text.strip() and not use_file:
            return

        # Album (several photos sent together): Telegram delivers one event per photo.
        # The first one waits a moment, collects the others and answers ONCE for all.
        events_list = [event]
        grouped = getattr(event, "grouped_id", None) if use_file else None
        if grouped:
            key = (event.chat_id, grouped)
            if key in _ALBUMS:
                _ALBUMS[key].append(event)      # part of an album that is already being collected
                return
            _ALBUMS[key] = [event]
            await asyncio.sleep(ALBUM_WAIT)
            events_list = _ALBUMS.pop(key)

        items = []                               # [(event, (kind, name, size))]
        if use_file:
            items = [(e, _dm_file_info(e)) for e in events_list]
            items = [(e, fi) for e, fi in items if fi][:DS_MAX_FILES]
            n_photos = sum(1 for _, fi in items if fi[0] == "photo")
            used = set()
            named = []
            for idx, (e, fi) in enumerate(items, 1):
                name = fi[1]
                if fi[0] == "photo" and n_photos > 1:
                    name = f"image_{idx}.jpg"
                if name in used:
                    base, dot, ext = name.rpartition(".")
                    name = f"{base or name}_{idx}{dot}{ext}" if dot else f"{name}_{idx}"
                used.add(name)
                named.append((e, name, fi[2]))
            items = named                        # [(event, name, size)]
            # caption: any non-empty caption of the album (identical ones merged)
            caps = [(e.raw_text or "").strip() for e in events_list if (e.raw_text or "").strip()]
            text = "\n".join(dict.fromkeys(caps))

        # 1. Save the user first — in every case
        save_or_update_user(user_id, first_name, last_name, username)

        # 2. Reply Lock check
        if get_setting("reply_lock") == "on":
            # Reply Lock ON থাকলেও memory-তে save হবে — শুধু reply যাবে না
            if text.strip():
                save_message(user_id, "user", text)
            elif use_file:
                save_message(user_id, "user", _files_note([n for _, n, _ in items], ""))
            inc_stat("skipped")
            add_log("SKIP", f"Reply Lock ON — user_id={user_id}")
            return

        # 3. AI Status check
        status = get_ai_status(user_id)
        if status == "paused":
            # Even while paused, keep the user's message in memory — the AI understands the context when it resumes
            if use_file:
                save_message(user_id, "user", _files_note([n for _, n, _ in items], text.strip()))
            elif text.strip():
                save_message(user_id, "user", text)
            add_log("SKIP", f"AI Paused — user_id={user_id}")
            return

        # 4. Typing action
        async with userbot.action(event.chat_id, "typing"):
            # 5. AI call (in thread to not block event loop)
            if use_file:
                files = []
                for e, name, size in items:
                    size_mb = (size or 0) / (1024 * 1024)
                    if size_mb > DS_MAX_FILE_MB:
                        add_log("SKIP", f"File too big ({size_mb:.1f} MB) — user_id={user_id}")
                        continue
                    files.append((await e.download_media(file=bytes), name))
                if files:
                    reply = await asyncio.to_thread(call_ai_files, user_id, text.strip(), files)
                else:
                    reply = None
            else:
                reply = await asyncio.to_thread(call_ai, user_id, text)

        if reply is None:
            return

        # 6. Send reply — Telegram max 4096 chars per message
        MAX_LEN = 4096
        if len(reply) <= MAX_LEN:
            await event.reply(reply)
        else:
            # send long replies in chunks
            chunks = [reply[i:i+MAX_LEN] for i in range(0, len(reply), MAX_LEN)]
            first = True
            for chunk in chunks:
                if first:
                    await event.reply(chunk)
                    first = False
                else:
                    await userbot.send_message(event.chat_id, chunk)

        # 7. Stats
        inc_stat("ai_replies")

    except Exception as e:
        log.error(f"on_incoming_dm error: {e}")
        add_log("ERROR", f"Incoming DM — {str(e)[:200]}")


@userbot.on(events.NewMessage(outgoing=True, func=lambda e: e.is_private))
async def on_outgoing_dm(event):
    """When the admin messages or replies to someone — pauses the AI for that user"""
    try:
        me = await userbot.get_me()

        if event.is_reply:
            # ── Admin replied to someone's message ──
            replied = await event.get_reply_message()
            if replied is None:
                return

            sender = await replied.get_sender()
            if not isinstance(sender, TelethonUser):
                return
            if sender.bot:
                return

            user_id = sender.id

            # replying to your own message does not pause anything
            if user_id == me.id:
                return

        else:
            # ── Admin sent a new message ──
            # chat_id = user_id of the person who got the message
            user_id = event.chat_id

            # messaging yourself does not pause anything
            if user_id == me.id:
                return

            # get the user info from chat_id
            try:
                target = await userbot.get_entity(user_id)
            except Exception:
                return

            if not isinstance(target, TelethonUser):
                return
            if target.bot:
                return

        # Save the admin's reply to memory — the AI understands the context when it resumes
        admin_text = event.raw_text or ""

        # ── Admin voice note → transcribe and save with prefix ──────────────
        is_admin_voice = bool(event.voice or event.audio)
        if is_admin_voice and get_setting("voice_transcript") == "on":
            try:
                voice_bytes = await event.download_media(file=bytes)
                transcript = await asyncio.to_thread(
                    transcribe_voice_sync, voice_bytes, "voice.ogg"
                )
                if transcript:
                    admin_text = f"[👤 Admin voice]: {transcript}"
                    log.info(f"Admin voice transcribed for user {user_id}: {repr(admin_text[:80])}")
                else:
                    add_log("SKIP", f"Admin voice transcription failed — user_id={user_id}")
                    # transcribe fail হলে কিছু save হবে না
                    admin_text = ""
            except Exception as _ave:
                log.error(f"Admin voice download/transcribe error: {_ave}")
                admin_text = ""
        elif is_admin_voice and get_setting("voice_transcript") != "on":
            # voice_transcript OFF থাকলে admin voice সম্পূর্ণ skip
            admin_text = ""

        # Admin text-এ prefix যোগ করো (voice ইতিমধ্যে prefix পেয়েছে উপরে)
        if admin_text.strip() and not admin_text.startswith("[👤 Admin voice]"):
            admin_text = f"[👤 Admin]: {admin_text}"

        if admin_text.strip():
            save_message(user_id, "assistant", admin_text)

        # Pause AI for this user (a manual pause stays until the admin resumes)
        if is_manually_paused(user_id):
            log.info(f"Admin messaged user {user_id} — AI stays paused (manual pause)")
        else:
            pause_user(user_id, PAUSE_MINUTES)
            log.info(f"Admin messaged user {user_id} — AI paused for {PAUSE_MINUTES} min")

        # Stats
        inc_stat("admin_replies")

    except Exception as e:
        log.error(f"on_outgoing_dm error: {e}")

# ============================================================
#  CONTROL PANEL BOT — KEYBOARDS
# ============================================================
def kb_main():
    return InlineKeyboardMarkup([
        [
            InlineKeyboardButton("▣  Rᴇᴘʟʏ Lᴏᴄᴋ", callback_data="menu:lock"),
            InlineKeyboardButton("▪  Sᴛᴀᴛs",        callback_data="menu:stats"),
        ],
        [
            InlineKeyboardButton("◎  Usᴇʀs",         callback_data="menu:users"),
            InlineKeyboardButton("▸  Lᴏɢs",          callback_data="menu:logs"),
        ],
        [
            InlineKeyboardButton("◆  Usᴇʀ Sᴇᴀʀᴄʜ",  callback_data="menu:search"),
            InlineKeyboardButton("⚙  Sᴇᴛᴛɪɴɢs",     callback_data="menu:settings"),
        ],
        [InlineKeyboardButton("✖  Mᴇᴍᴏʀʏ",          callback_data="menu:memory")],
    ])

def kb_memory():
    on = get_setting("daily_clear") == "on"
    return InlineKeyboardMarkup([
        [InlineKeyboardButton(f"◉  Dᴀɪʟʏ Aᴜᴛᴏ-Cʟᴇᴀʀ: {'ON  ✓' if on else 'OFF  ✘'}", callback_data="mem:toggle")],
        [InlineKeyboardButton("✖  Cʟᴇᴀʀ ALL Mᴇᴍᴏʀʏ", callback_data="mem:clearall")],
        [InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main")],
    ])

def text_memory():
    on = get_setting("daily_clear") == "on"
    last = get_setting("last_clear_info") or "never"
    users_n = (db_one("SELECT COUNT(DISTINCT user_id) AS n FROM messages") or {"n": 0})["n"]
    msgs_n  = (db_one("SELECT COUNT(*) AS n FROM messages") or {"n": 0})["n"]
    tz = TIMEZONE or "server time"
    return (
        "✖  <b>Mᴇᴍᴏʀʏ Mᴀɴᴀɢᴇʀ</b>\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Dᴀɪʟʏ Aᴜᴛᴏ-Cʟᴇᴀʀ</b>: <code>{'ON  ✓' if on else 'OFF  ✘'}</code>\n"
        f"•  <b>Lᴀsᴛ ᴄʟᴇᴀʀᴇᴅ</b>:     <code>{he(last)}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Sᴛᴏʀᴇᴅ ᴜsᴇʀs</b>:    <code>{users_n}</code>\n"
        f"•  <b>Tᴏᴛᴀʟ ᴍsɢs</b>:      <code>{msgs_n}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n\n"
        f"▸ ON → ᴍɪᴅɴɪɢʜᴛ ({he(tz)}) ᴀʟʟ ᴜsᴇʀ ᴍᴇᴍᴏʀʏ ᴅᴇʟᴇᴛᴇᴅ\n"
        "▸ OFF → ɴᴏᴛʜɪɴɢ ᴅᴇʟᴇᴛᴇᴅ ᴀᴜᴛᴏᴍᴀᴛɪᴄᴀʟʟʏ\n\n"
        "✖  <b>Cʟᴇᴀʀ ALL</b> — ᴅᴇʟᴇᴛᴇs ᴇᴠᴇʀʏᴛʜɪɴɢ ɪᴍᴍᴇᴅɪᴀᴛᴇʟʏ"
    )

def kb_lock():
    lock = get_setting("reply_lock")
    return InlineKeyboardMarkup([
        [
            InlineKeyboardButton(
                "▣  Lᴏᴄᴋ ON  ✓" if lock == "on" else "▣  Lᴏᴄᴋ ON",
                callback_data="lock:on"
            ),
            InlineKeyboardButton(
                "▢  Lᴏᴄᴋ OFF  ✓" if lock == "off" else "▢  Lᴏᴄᴋ OFF",
                callback_data="lock:off"
            ),
        ],
        [InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main")],
    ])

def kb_back():
    return InlineKeyboardMarkup([
        [InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main")]
    ])

_users_page = 0          # page the admin is looking at (so Back returns to it)

def kb_user_detail(user_id, ai_status):
    btns = []
    if ai_status == "paused":
        btns.append([
            InlineKeyboardButton("▶  Rᴇsᴜᴍᴇ Nᴏᴡ",   callback_data=f"user:resume:{user_id}"),
            InlineKeyboardButton("✖  Cʟᴇᴀʀ Mᴇᴍ",     callback_data=f"user:clear:{user_id}"),
        ])
    else:
        btns.append([
            InlineKeyboardButton("❙❙  Pᴀᴜsᴇ AI",      callback_data=f"user:pause:{user_id}"),
            InlineKeyboardButton("✖  Cʟᴇᴀʀ Mᴇᴍ",     callback_data=f"user:clear:{user_id}"),
        ])
    btns.append([
        InlineKeyboardButton("▫  Lᴀsᴛ 10 Msɢs",      callback_data=f"user:msgs:{user_id}"),
        InlineKeyboardButton("↲  Bᴀᴄᴋ",               callback_data=f"users:page:{_users_page}"),
    ])
    return InlineKeyboardMarkup(btns)

def kb_settings():
    current = get_setting("current_model") or DEFAULT_MODEL
    rows = []
    model_list = list(MODELS)
    for i in range(0, len(model_list), 2):
        pair = model_list[i:i+2]
        row_btns = []
        for key, name in pair:
            label = f"▪  {name}  ✓" if key == current else f"▫  {name}"
            row_btns.append(InlineKeyboardButton(label, callback_data=f"model:{key}"))
        rows.append(row_btns)
    vt_on = get_setting("voice_transcript") == "on"
    vt_label = f"◉  Vᴏɪᴄᴇ Tʀᴀɴsᴄʀɪᴘᴛ: {'ON  ✓' if vt_on else 'OFF  ✘'}"
    rows.append([InlineKeyboardButton(vt_label, callback_data="toggle:voice_transcript")])
    rows.append([
        InlineKeyboardButton("⚙  Mᴏᴅᴇʟ Sᴇᴛᴛɪɴɢs", callback_data="menu:dsopts"),
        InlineKeyboardButton("▸  Sʏsᴛᴇᴍ Pʀᴏᴍᴘᴛ",   callback_data="menu:sysprompt"),
    ])
    rows.append([InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main")])
    return InlineKeyboardMarkup(rows)

def _onoff(key):
    return get_setting(key) == "on"

def kb_dsopts():
    def lbl(icon, name, key):
        s = "ON  ✓" if _onoff(key) else "OFF  ✘"
        return f"{icon}  {name}: {s}"
    return InlineKeyboardMarkup([
        [InlineKeyboardButton(lbl("◈", "Tʜɪɴᴋɪɴɢ",    "ds_thinking"), callback_data="ds:toggle:thinking")],
        [InlineKeyboardButton(lbl("⊕", "Wᴇʙ Sᴇᴀʀᴄʜ",  "ds_search"),   callback_data="ds:toggle:search")],
        [InlineKeyboardButton(lbl("▴", "Fɪʟᴇ Uᴘʟᴏᴀᴅ", "ds_files"),    callback_data="ds:toggle:files")],
        [InlineKeyboardButton("↲  Sᴇᴛᴛɪɴɢs", callback_data="menu:settings")],
    ])

def text_dsopts():
    cur = get_setting("current_model") or DEFAULT_MODEL
    active = "✅ selected now" if cur == "ds_web" else f"⚠️ not selected (current: {he(MODEL_MAP.get(cur, cur))})"
    return (
        "⚙  <b>⚡ Dᴀʀᴋ X Pʀᴏ Oᴘᴛɪᴏɴs</b>\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Mᴏᴅᴇʟ</b>: <code>{MODEL_MAP.get("ds_web", "⚡ DARK X Pro")} — {active}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n\n"
        "◈  <b>Tʜɪɴᴋɪɴɢ</b> — ᴛʜɪɴᴋs ʙᴇꜰᴏʀᴇ ᴀɴsᴡᴇʀɪɴɢ\n"
        "⊕  <b>Wᴇʙ Sᴇᴀʀᴄʜ</b> — ᴍᴀʏ sᴇᴀʀᴄʜ ᴛʜᴇ ᴡᴇʙ\n"
        "▴  <b>Fɪʟᴇ Uᴘʟᴏᴀᴅ</b> — ᴘʜᴏᴛᴏs/ꜰɪʟᴇs ꜰʀᴏᴍ ᴜsᴇʀs\n\n"
        f"<i>▸ ᴀᴘᴘʟɪᴇs ᴏɴʟʏ ᴡʜᴇɴ {MODEL_MAP.get('ds_web', '⚡ DARK X Pro')} ɪs sᴇʟᴇᴄᴛᴇᴅ</i>"
    )

def kb_sysprompt():
    return InlineKeyboardMarkup([
        [
            InlineKeyboardButton("◉  Vɪᴇᴡ",     callback_data="sp:view"),
            InlineKeyboardButton("▸  Rᴇᴘʟᴀᴄᴇ",  callback_data="sp:replace"),
        ],
        [InlineKeyboardButton("↻  Rᴇsᴛᴏʀᴇ Pʀᴇᴠɪᴏᴜs", callback_data="sp:restore")],
        [InlineKeyboardButton("↲  Sᴇᴛᴛɪɴɢs",          callback_data="menu:settings")],
    ])

def text_sysprompt():
    sp = get_system_prompt()
    try:
        mt = datetime.fromtimestamp(os.path.getmtime(SYSTEM_PROMPT_FILE), _TZ).strftime("%d %b %Y — %I:%M %p")
    except Exception:
        mt = "file missing ⚠️"
    has_bak = os.path.exists(SYSTEM_PROMPT_BACKUP_FILE)
    return (
        "▸  <b>Sʏsᴛᴇᴍ Pʀᴏᴍᴘᴛ</b>\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Lᴇɴɢᴛʜ</b>:          <code>{len(sp)} chars</code>\n"
        f"•  <b>Lᴀsᴛ ᴄʜᴀɴɢᴇᴅ</b>:   <code>{mt}</code>\n"
        f"•  <b>Bᴀᴄᴋᴜᴘ sᴀᴠᴇᴅ</b>:   <code>{'✓ yes' if has_bak else '✘ no'}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n\n"
        "▸ Oɴᴇ ᴘʀᴏᴍᴘᴛ ꜰᴏʀ <b>ᴀʟʟ</b> ᴍᴏᴅᴇʟs\n\n"
        "◉  <b>Vɪᴇᴡ</b> — sᴇɴᴅs ᴄᴜʀʀᴇɴᴛ ᴘʀᴏᴍᴘᴛ ᴀs .ᴛxᴛ\n"
        "▸  <b>Rᴇᴘʟᴀᴄᴇ</b> — sᴇɴᴅ ᴀ ɴᴇᴡ .ᴛxᴛ ꜰɪʟᴇ\n"
        "↻  <b>Rᴇsᴛᴏʀᴇ</b> — sᴡᴀᴘ ʙᴀᴄᴋ ᴛᴏ ᴘʀᴇᴠɪᴏᴜs"
    )

USERS_PER_PAGE = 10

def users_page_count(total):
    return max(1, (total + USERS_PER_PAGE - 1) // USERS_PER_PAGE)

def kb_users_list(users, page=0):
    pages = users_page_count(len(users))
    page = max(0, min(page, pages - 1))
    chunk = users[page * USERS_PER_PAGE:(page + 1) * USERS_PER_PAGE]
    btns = []
    for u in chunk:
        name = u["first_name"] or "Unknown"
        if u["last_name"]:
            name += f" {u['last_name']}"
        uname = f"@{u['username']}" if u["username"] else "no username"
        status = "✓" if u["ai_status"] == "active" else "❙❙"
        # InlineKeyboardButton label is plain text — no HTML needed, just truncate safely
        safe_name = str(name)[:30]
        safe_uname = str(uname)[:20]
        label = f"{status}  {safe_name} ({safe_uname})"
        btns.append([InlineKeyboardButton(label, callback_data=f"user:detail:{u['user_id']}")])
    if pages > 1:
        nav = []
        if page > 0:
            nav.append(InlineKeyboardButton("◀  Pʀᴇᴠ", callback_data=f"users:page:{page - 1}"))
        nav.append(InlineKeyboardButton(f"▪  {page + 1}/{pages}", callback_data="noop"))
        if page < pages - 1:
            nav.append(InlineKeyboardButton("Nᴇxᴛ  ▶", callback_data=f"users:page:{page + 1}"))
        btns.append(nav)
    btns.append([InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main")])
    return InlineKeyboardMarkup(btns)

# ============================================================
#  CONTROL PANEL BOT — TEXT BUILDERS
# ============================================================
def text_stats():
    s = get_today_stats()
    lock = get_setting("reply_lock")
    model = MODEL_MAP.get(get_setting("current_model") or DEFAULT_MODEL, "Unknown")
    paused = get_paused_count()
    date_str = now_local().strftime("%d %b %Y")
    return (
        f"▪  <b>Tᴏᴅᴀʏ's Rᴇᴘᴏʀᴛ</b> — {date_str}\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Mᴇssᴀɢᴇᴅ ᴛᴏᴅᴀʏ</b>:   <code>{count_active_today()}</code>\n"
        f"•  <b>Nᴇᴡ ᴜsᴇʀs</b>:         <code>{s['total_users'] if s else 0}</code>\n"
        f"•  <b>AI ʀᴇᴘʟɪᴇs</b>:        <code>{s['ai_replies'] if s else 0}</code>\n"
        f"•  <b>Aᴅᴍɪɴ ʀᴇᴘʟɪᴇs</b>:    <code>{s['admin_replies'] if s else 0}</code>\n"
        f"•  <b>Sᴋɪᴘᴘᴇᴅ</b>:           <code>{s['skipped'] if s else 0}</code>\n"
        f"•  <b>Pᴀᴜsᴇᴅ ɴᴏᴡ</b>:        <code>{paused}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Rᴇᴘʟʏ Lᴏᴄᴋ</b>:  <code>{'ON  ✓' if lock == 'on' else 'OFF  ✘'}</code>\n"
        f"•  <b>Mᴏᴅᴇʟ</b>:        <code>{he(model)}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━"
    )

def text_user_detail(user_id):
    u = get_user(user_id)
    if not u:
        return "❌ User not found."

    name = u["first_name"] or ""
    if u["last_name"]:
        name += f" {u['last_name']}"
    uname = f"@{u['username']}" if u["username"] else "N/A"

    status = u["ai_status"]
    status_icon = "✅ Active" if status == "active" else "⏸ Paused"

    resume_info = ""
    if status == "paused" and not u["pause_until"]:
        resume_info = "\n⏱ Paused manually — stays off until you press Resume"
    elif status == "paused" and u["pause_until"]:
        try:
            until = datetime.strptime(u["pause_until"], "%Y-%m-%d %H:%M:%S")
            diff = until - now_local()
            mins = max(0, int(diff.total_seconds() // 60))
            resume_info = f"\n⏱ Resume in: <b>{mins} minutes</b>"
        except Exception:
            pass

    first_seen = u["first_seen"] or "N/A"
    last_seen  = u["last_seen"]  or "N/A"

    # Format dates nicely
    try:
        first_seen = datetime.strptime(first_seen, "%Y-%m-%d %H:%M:%S").strftime("%d %b %Y — %I:%M %p")
    except Exception:
        pass
    try:
        last_seen = datetime.strptime(last_seen, "%Y-%m-%d %H:%M:%S").strftime("%d %b %Y — %I:%M %p")
    except Exception:
        pass

    return (
        f"◈  <b>Usᴇʀ Pʀᴏꜰɪʟᴇ</b>\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Nᴀᴍᴇ</b>:       <code>{he(name)}</code>\n"
        f"•  <b>Usᴇʀɴᴀᴍᴇ</b>:   <code>{he(uname)}</code>\n"
        f"•  <b>Usᴇʀ ID</b>:    <code>{user_id}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Fɪʀsᴛ sᴇᴇɴ</b>: <code>{first_seen}</code>\n"
        f"•  <b>Lᴀsᴛ ᴍsɢ</b>:   <code>{last_seen}</code>\n"
        f"•  <b>Tᴏᴛᴀʟ ᴍsɢs</b>: <code>{u['total_msgs']}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>AI Sᴛᴀᴛᴜs</b>:  <code>{status_icon}</code>{resume_info}\n"
        "━━━━━━━━━━━━━━━━━━━━━━"
    )

def text_last_msgs(user_id):
    msgs = get_last_messages(user_id, 10)
    if not msgs:
        return "▫  <b>Nᴏ ᴍᴇssᴀɢᴇs ʏᴇᴛ.</b>"

    u = get_user(user_id)
    uname = f"@{u['username']}" if u and u["username"] else str(user_id)
    lines = [f"▫  <b>{he(uname)} — Lᴀᴛᴇsᴛ Cᴏɴᴠᴇʀsᴀᴛɪᴏɴ</b>\n━━━━━━━━━━━━━━━━━━━━━━"]

    for m in reversed(msgs):
        try:
            ts = datetime.strptime(m["timestamp"], "%Y-%m-%d %H:%M:%S").strftime("%I:%M %p")
        except Exception:
            ts = m["timestamp"]
        icon = "◈" if m["role"] == "user" else "▪"
        content = m["content"][:200]
        if len(m["content"]) > 200:
            content += "..."
        lines.append(f"{icon} [{ts}] {he(content)}")

    return "\n".join(lines)

def text_logs():
    logs = get_logs(20)
    if not logs:
        return "▸  <b>Nᴏ ʟᴏɢs ʏᴇᴛ.</b>"

    icon_map = {
        "LOCK_ON":      "▣",
        "LOCK_OFF":     "▢",
        "AI_PAUSE":     "❙❙",
        "AI_RESUME":    "▶",
        "MODEL_CHANGE": "◈",
        "ERROR":        "✘",
        "SKIP":         "⊖",
        "MEMORY_CLEAR": "✖",
    }

    lines = ["▸  <b>Sʏsᴛᴇᴍ Lᴏɢ — Lᴀsᴛ 20 Eᴠᴇɴᴛs</b>\n━━━━━━━━━━━━━━━━━━━━━━"]
    for l in logs:
        try:
            ts = datetime.strptime(l["timestamp"], "%Y-%m-%d %H:%M:%S").strftime("%H:%M")
        except Exception:
            ts = l["timestamp"]
        icon = icon_map.get(l["event"], "•")
        lines.append(f"{icon} [{ts}] {he(l['event'])} — {he(l['detail'])}")

    return "\n".join(lines)

# ============================================================
#  CONTROL PANEL BOT — STATE (for user search)
# ============================================================
_waiting_search = set()  # admin user IDs waiting for search input
_waiting_prompt = set()  # admin waiting to send a new system_prompt .txt file

# ============================================================
#  CONTROL PANEL BOT — HANDLERS
# ============================================================
def _write_text_atomic(path, text):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(text)
    os.replace(tmp, path)

MAX_PROMPT_FILE_BYTES = 2 * 1024 * 1024

async def on_document(update: Update, ctx: ContextTypes.DEFAULT_TYPE):
    """Admin sends a .txt file while 'Replace System Prompt' is waiting."""
    if update.effective_user.id != ADMIN_ID:
        return
    if ADMIN_ID not in _waiting_prompt:
        # not waiting for a prompt: behave exactly as before for a document with a caption
        await on_message(update, ctx)
        return

    doc = update.message.document
    if doc.file_size and doc.file_size > MAX_PROMPT_FILE_BYTES:
        await update.message.reply_text(
            "✘  <b>File Too Big</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Max size: <code>2 MB</code>\n"
            "▸ Send a smaller .txt file\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            parse_mode="HTML",
        )
        return
    try:
        tg_file = await doc.get_file()
        raw = bytes(await tg_file.download_as_bytearray())
        text = raw.decode("utf-8-sig").strip()
    except UnicodeDecodeError:
        await update.message.reply_text(
            "✘  <b>Wrong File Format</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Send a UTF-8 encoded .txt file\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            parse_mode="HTML",
        )
        return
    except Exception as e:
        await update.message.reply_text(
            f"✘  <b>File Read Error</b>\n\n<code>{e}</code>",
            parse_mode="HTML",
        )
        return

    if len(text) < 20:
        await update.message.reply_text(
            "✘  <b>Prompt Too Short</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Send the full prompt as a .txt file\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            parse_mode="HTML",
        )
        return

    try:
        old = get_system_prompt()
        if old.strip() != text:
            _write_text_atomic(SYSTEM_PROMPT_BACKUP_FILE, old)      # backup of the previous prompt
        _write_text_atomic(SYSTEM_PROMPT_FILE, text)
    except Exception as e:
        await update.message.reply_text(
            f"✘  <b>Save Error</b>\n\n<code>{e}</code>",
            parse_mode="HTML",
        )
        return

    _waiting_prompt.discard(ADMIN_ID)
    add_log("PROMPT_CHANGE", f"{len(text)} chars")
    await update.message.reply_text(
        f"✓  <b>Sʏsᴛᴇᴍ Pʀᴏᴍᴘᴛ Uᴘᴅᴀᴛᴇᴅ</b>\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"•  <b>Length</b>:  <code>{len(text)} chars</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        "▸ Applies to all models from the next message\n"
        "▸ ⚡ DARK X Pro chats restart with the new prompt",
        parse_mode="HTML",
        reply_markup=kb_sysprompt(),
    )

async def cmd_start(update: Update, ctx: ContextTypes.DEFAULT_TYPE):
    if update.effective_user.id != ADMIN_ID:
        return

    global _userbot_ready

    # Userbot not logged in → ask the admin to log in
    if not _userbot_ready:
        await update.message.reply_text(
            "✦  <b>Dᴀʀᴋ X Dᴍ Bᴏᴛ</b>  ✦\n"
            "◈  Cᴏɴᴛʀᴏʟ Pᴀɴᴇʟ\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "⚠  <b>Usᴇʀʙᴏᴛ Nᴏᴛ Lᴏɢɢᴇᴅ Iɴ</b>\n\n"
            "▸ Tap the button below to\n"
            "  add your Telegram account\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            parse_mode="HTML",
            reply_markup=InlineKeyboardMarkup([[
                InlineKeyboardButton("◈  Aᴅᴅ Aᴄᴄᴏᴜɴᴛ", callback_data="login:start")
            ]]),
        )
        return

    lock  = get_setting("reply_lock")
    model = MODEL_MAP.get(get_setting("current_model") or DEFAULT_MODEL, "Unknown")
    await update.message.reply_text(
        f"✦  <b>Dᴀʀᴋ X Dᴍ Bᴏᴛ</b>  ✦\n"
        f"◈  Cᴏɴᴛʀᴏʟ Pᴀɴᴇʟ\n\n"
        "━━━━━━━━━━━━━━━━━━━━━━\n"
        f"▪  <b>Sᴛᴀᴛᴜs</b>:      <code>🟢 Aᴄᴛɪᴠᴇ</code>\n"
        f"▣  <b>Rᴇᴘʟʏ Lᴏᴄᴋ</b>: <code>{'ON  ✓' if lock == 'on' else 'OFF  ✘'}</code>\n"
        f"◈  <b>Mᴏᴅᴇʟ</b>:      <code>{he(model)}</code>\n"
        "━━━━━━━━━━━━━━━━━━━━━━",
        parse_mode="HTML",
        reply_markup=kb_main(),
    )

async def on_message(update: Update, ctx: ContextTypes.DEFAULT_TYPE):
    if update.effective_user.id != ADMIN_ID:
        return

    global _userbot_ready
    text = update.message.text or ""

    # ── LOGIN FLOW ──

    # waiting for the phone number
    if _login_state["state"] == "waiting_phone":
        phone = text.strip()

        # delete the message immediately — security
        try:
            await update.message.delete()
        except Exception:
            pass

        if not phone.startswith("+"):
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text="✘  <b>Invalid Number</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     "▸ Must start with <code>+</code>\n"
                     "▸ Example: <code>+8801XXXXXXXXX</code>\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
            )
            return

        _login_state["phone"] = phone
        sending_msg = await ctx.bot.send_message(
            chat_id=update.effective_chat.id,
            text="◉  <b>Sᴇɴᴅɪɴɢ OTP…</b>",
            parse_mode="HTML",
        )
        try:
            # Make sure the connection is fresh — clears any old pending state
            if not userbot.is_connected():
                await userbot.connect()
            result = await userbot.send_code_request(phone)
            _login_state["phone_code_hash"] = result.phone_code_hash
            _login_state["state"] = "waiting_otp"
            _login_state["code_sent_at"] = time.time()
            try:
                await sending_msg.delete()
            except Exception:
                pass
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text="◈  <b>OTP Sᴇɴᴛ  ✓</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     "▸ Check your Telegram app for OTP\n"
                     "▸ Send the code here\n"
                     "▸ <b>Must send within 90 seconds</b>\n"
                     "▸ <i>Message will be auto-deleted</i>\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=InlineKeyboardMarkup([[
                    InlineKeyboardButton("✘  Cancel", callback_data="login:cancel")
                ]]),
            )
        except Exception as e:
            _login_state["state"] = None
            try:
                await sending_msg.delete()
            except Exception:
                pass
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text=f"✘  <b>OTP Send Failed</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     f"<code>{e}</code>\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=InlineKeyboardMarkup([[
                    InlineKeyboardButton("↻  Try Again", callback_data="login:start")
                ]]),
            )
        return

    # waiting for the OTP
    if _login_state["state"] == "waiting_otp":
        otp = text.strip().replace(" ", "")

        # delete the OTP message immediately — security
        try:
            await update.message.delete()
        except Exception:
            pass

        # the OTP expires 90 seconds after sending — check first
        code_age = time.time() - (_login_state.get("code_sent_at") or 0)
        if code_age > 90:
            _login_state["state"] = None
            _login_state["phone"] = None
            _login_state["phone_code_hash"] = None
            _login_state["code_sent_at"] = None
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text="⚠  <b>OTP Expired</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     f"▸ Sent {int(code_age)} seconds late\n"
                     "▸ OTP is only valid for <b>90 seconds</b>\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=InlineKeyboardMarkup([[
                    InlineKeyboardButton("↻  Try Again", callback_data="login:start")
                ]]),
            )
            return

        try:
            await userbot.sign_in(
                phone=_login_state["phone"],
                code=otp,
                phone_code_hash=_login_state["phone_code_hash"],
            )
            # Login successful
            phone_logged = _login_state.get("phone", "")
            _login_state["state"] = None
            _login_state["phone"] = None
            _login_state["phone_code_hash"] = None
            _login_state["code_sent_at"] = None
            _userbot_ready = True
            add_log("LOGIN", f"Userbot logged in — {phone_logged}")
            # keep the userbot running as a background task
            asyncio.create_task(userbot.run_until_disconnected())
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text="✓  <b>Lᴏɢɪɴ Sᴜᴄᴄᴇssꜰᴜʟ</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     "▸ Userbot running\n"
                     "▸ Inbox auto-reply active\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=kb_main(),
            )
        except PhoneCodeExpiredError:
            # OTP expired — login has to be started again
            _login_state["state"] = None
            _login_state["phone"] = None
            _login_state["phone_code_hash"] = None
            _login_state["code_sent_at"] = None
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text="⚠  <b>OTP Expired</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     "▸ OTP is only valid for <b>90 seconds</b>\n"
                     "▸ Send it as soon as you receive it\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=InlineKeyboardMarkup([[
                    InlineKeyboardButton("↻  Get New OTP", callback_data="login:start")
                ]]),
            )
        except PhoneCodeInvalidError as e:
            err_msg = str(e).lower()
            # "Previously shared" — the OTP was forwarded before it was seen in the Telegram app
            if "previously" in err_msg or "shared" in err_msg:
                _login_state["state"] = None
                _login_state["phone"] = None
                _login_state["phone_code_hash"] = None
                _login_state["code_sent_at"] = None
                await ctx.bot.send_message(
                    chat_id=update.effective_chat.id,
                    text="⚠  <b>Telegram Blocked Login</b>\n\n"
                         "━━━━━━━━━━━━━━━━━━━━━━\n"
                         "▸ Telegram thinks OTP was used elsewhere\n\n"
                         "<b>Solution:</b>\n"
                         "▸ Request a new OTP\n"
                         "▸ Send it <b>only here</b> when received\n"
                         "▸ Type the code directly\n"
                         "━━━━━━━━━━━━━━━━━━━━━━",
                    parse_mode="HTML",
                    reply_markup=InlineKeyboardMarkup([[
                        InlineKeyboardButton("↻  Get New OTP", callback_data="login:start")
                    ]]),
                )
            else:
                # the OTP is really wrong — allow another try
                await ctx.bot.send_message(
                    chat_id=update.effective_chat.id,
                    text="✘  <b>Wrong OTP</b>\n\n"
                         "━━━━━━━━━━━━━━━━━━━━━━\n"
                         "▸ Send the correct code from Telegram app\n"
                         "▸ Type without spaces\n"
                         "━━━━━━━━━━━━━━━━━━━━━━",
                    parse_mode="HTML",
                    reply_markup=InlineKeyboardMarkup([[
                        InlineKeyboardButton("✘  Cancel", callback_data="login:cancel")
                    ]]),
                )
        except (SessionPasswordNeededError, Exception) as e:
            err = str(e)
            # 2FA password required
            if isinstance(e, SessionPasswordNeededError) or "SessionPasswordNeeded" in err or "two-step" in err.lower():
                _login_state["state"] = "waiting_2fa"
                await ctx.bot.send_message(
                    chat_id=update.effective_chat.id,
                    text="◈  <b>Two-Step Verification (2FA)</b>\n\n"
                         "━━━━━━━━━━━━━━━━━━━━━━\n"
                         "▸ 2FA is enabled on your account\n"
                         "▸ Send your 2FA password\n"
                         "▸ <i>Message will be auto-deleted</i>\n"
                         "━━━━━━━━━━━━━━━━━━━━━━",
                    parse_mode="HTML",
                    reply_markup=InlineKeyboardMarkup([[
                        InlineKeyboardButton("✘  Cancel", callback_data="login:cancel")
                    ]]),
                )
            elif isinstance(e, FloodWaitError):
                wait_sec = e.seconds
                _login_state["state"] = None
                _login_state["phone"] = None
                _login_state["phone_code_hash"] = None
                _login_state["code_sent_at"] = None
                await ctx.bot.send_message(
                    chat_id=update.effective_chat.id,
                    text=f"⚠  <b>Telegram Flood Wait</b>\n\n"
                         "━━━━━━━━━━━━━━━━━━━━━━\n"
                         f"▸ Wait <b>{wait_sec} seconds</b>\n"
                         "▸ Then try again\n"
                         "━━━━━━━━━━━━━━━━━━━━━━",
                    parse_mode="HTML",
                    reply_markup=InlineKeyboardMarkup([[
                        InlineKeyboardButton("↻  Try Again", callback_data="login:start")
                    ]]),
                )
            else:
                await ctx.bot.send_message(
                    chat_id=update.effective_chat.id,
                    text=f"✘  <b>Login Error</b>\n\n"
                         "━━━━━━━━━━━━━━━━━━━━━━\n"
                         f"<code>{err}</code>\n"
                         "━━━━━━━━━━━━━━━━━━━━━━",
                    parse_mode="HTML",
                    reply_markup=InlineKeyboardMarkup([[
                        InlineKeyboardButton("↻  Try Again", callback_data="login:start")
                    ]]),
                )
        return

    # waiting for the 2FA password
    if _login_state["state"] == "waiting_2fa":
        password = text.strip()

        # delete the password message immediately — security
        try:
            await update.message.delete()
        except Exception:
            pass

        try:
            await userbot.sign_in(password=password)
            phone_logged = _login_state.get("phone", "")
            _login_state["state"] = None
            _login_state["phone"] = None
            _login_state["phone_code_hash"] = None
            _login_state["code_sent_at"] = None
            _userbot_ready = True
            add_log("LOGIN", f"Userbot logged in (2FA) — {phone_logged}")
            # keep the userbot running as a background task
            asyncio.create_task(userbot.run_until_disconnected())
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text="✓  <b>Lᴏɢɪɴ Sᴜᴄᴄᴇssꜰᴜʟ (2FA)</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     "▸ Userbot running\n"
                     "▸ Inbox auto-reply active\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=kb_main(),
            )
        except Exception as e:
            await ctx.bot.send_message(
                chat_id=update.effective_chat.id,
                text=f"✘  <b>Wrong Password</b>\n\n"
                     "━━━━━━━━━━━━━━━━━━━━━━\n"
                     f"<code>{e}</code>\n\n"
                     "▸ Send your 2FA password again\n"
                     "▸ <i>Message will be auto-deleted</i>\n"
                     "━━━━━━━━━━━━━━━━━━━━━━",
                parse_mode="HTML",
                reply_markup=InlineKeyboardMarkup([[
                    InlineKeyboardButton("✘  Cancel", callback_data="login:cancel")
                ]]),
            )
        return

    # ── USER SEARCH ──
    if ADMIN_ID in _waiting_search:
        _waiting_search.discard(ADMIN_ID)
        text = text.strip()

        user = None
        if text.startswith("@"):
            uname = text[1:]
            user = db_one("SELECT * FROM users WHERE username=?", (uname,))
        elif text.isdigit():
            user = db_one("SELECT * FROM users WHERE user_id=?", (int(text),))

        if user:
            detail = text_user_detail(user["user_id"])
            await update.message.reply_text(
                detail,
                parse_mode="HTML",
                reply_markup=kb_user_detail(user["user_id"], user["ai_status"]),
            )
        else:
            await update.message.reply_text(
                "✘  <b>Usᴇʀ ɴᴏᴛ ꜰᴏᴜɴᴅ.</b>\n\n▸ @username ᴏʀ user ID ᴅɪʏᴇ sᴇᴀʀᴄʜ ᴋᴀʀᴏ",
                parse_mode="HTML",
                reply_markup=kb_main(),
            )
        return

    # ── WAITING FOR A NEW SYSTEM PROMPT FILE ──
    if ADMIN_ID in _waiting_prompt:
        await update.message.reply_text(
            "▸  <b>.ᴛxᴛ ꜰɪʟᴇ</b> sᴇɴᴅ ᴋᴀʀᴏ (ᴛᴇxᴛ ᴍᴇssᴀɢᴇ ɴᴀ)",
            parse_mode="HTML",
            reply_markup=InlineKeyboardMarkup([[InlineKeyboardButton("✘  Cᴀɴᴄᴇʟ", callback_data="menu:sysprompt")]]),
        )
        return

    # Default
    await cmd_start(update, ctx)

async def on_callback(update: Update, ctx: ContextTypes.DEFAULT_TYPE):
    q = update.callback_query
    if q.from_user.id != ADMIN_ID:
        await q.answer()
        return
    await q.answer()
    data = q.data

    async def edit(text, kb=None):
        try:
            await q.edit_message_text(text, parse_mode="HTML", reply_markup=kb)
        except Exception as _e:
            # "Message is not modified" — same content, harmless
            if "not modified" not in str(_e).lower():
                log.warning(f"edit_message_text error: {_e}")

    # ── LOGIN ──
    if data == "login:start":
        _login_state["state"] = "waiting_phone"
        _login_state["phone"] = None
        _login_state["phone_code_hash"] = None
        _login_state["code_sent_at"] = None
        await edit(
            "◈  <b>Usᴇʀʙᴏᴛ Lᴏɢɪɴ</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Send your phone number:\n\n"
            "  <code>+8801XXXXXXXXX</code>\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            InlineKeyboardMarkup([[
                InlineKeyboardButton("✘  Cᴀɴᴄᴇʟ", callback_data="login:cancel")
            ]]),
        )
        return

    if data == "login:cancel":
        _login_state["state"] = None
        _login_state["phone"] = None
        _login_state["phone_code_hash"] = None
        _login_state["code_sent_at"] = None
        await edit(
            "✘  <b>Lᴏɢɪɴ Cᴀɴᴄᴇʟʟᴇᴅ</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Send /start to begin again\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            InlineKeyboardMarkup([[
                InlineKeyboardButton("↻  Tʀʏ Aɢᴀɪɴ", callback_data="login:start")
            ]]),
        )
        return

    # ── Main Menu ──
    if data == "menu:main":
        lock = get_setting("reply_lock")
        model = MODEL_MAP.get(get_setting("current_model") or DEFAULT_MODEL, "Unknown")
        await edit(
            f"✦  <b>Dᴀʀᴋ X Dᴍ Bᴏᴛ</b>  ✦\n"
            f"◈  Cᴏɴᴛʀᴏʟ Pᴀɴᴇʟ\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            f"▪  <b>Sᴛᴀᴛᴜs</b>:      <code>🟢 Aᴄᴛɪᴠᴇ</code>\n"
            f"▣  <b>Rᴇᴘʟʏ Lᴏᴄᴋ</b>: <code>{'ON  ✓' if lock == 'on' else 'OFF  ✘'}</code>\n"
            f"◈  <b>Mᴏᴅᴇʟ</b>:      <code>{he(model)}</code>\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            kb_main(),
        )

    # ── Reply Lock ──
    elif data == "menu:lock":
        lock = get_setting("reply_lock")
        status = "ON  ✓" if lock == "on" else "OFF  ✘"
        await edit(
            f"▣  <b>Rᴇᴘʟʏ Lᴏᴄᴋ Cᴏɴᴛʀᴏʟ</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            f"•  <b>Cᴜʀʀᴇɴᴛ Sᴛᴀᴛᴜs</b>: <code>{status}</code>\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n\n"
            "▸ Lᴏᴄᴋ ON  → AI ʀᴇᴘʟɪᴇs ʙʟᴏᴄᴋᴇᴅ\n"
            "▸ Mᴇssᴀɢᴇs sᴀᴠᴇᴅ ᴛᴏ ᴍᴇᴍᴏʀʏ\n"
            "▸ Rᴇsᴜᴍᴇs ᴡɪᴛʜ ꜰᴜʟʟ ᴄᴏɴᴛᴇxᴛ",
            kb_lock(),
        )

    elif data == "lock:on":
        set_setting("reply_lock", "on")
        add_log("LOCK_ON", "Admin activated reply lock")
        await edit(
            "▣  <b>Rᴇᴘʟʏ Lᴏᴄᴋ — ON  ✓</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ AI ʀᴇᴘʟɪᴇs ʙʟᴏᴄᴋᴇᴅ\n"
            "▸ Usᴇʀ ᴍsɢs sᴀᴠɪɴɢ ᴛᴏ ᴍᴇᴍᴏʀʏ",
            kb_lock()
        )

    elif data == "lock:off":
        set_setting("reply_lock", "off")
        add_log("LOCK_OFF", "Admin deactivated reply lock")
        await edit(
            "▢  <b>Rᴇᴘʟʏ Lᴏᴄᴋ — OFF  ✘</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ AI ʀᴇᴘʟɪᴇs ᴀᴄᴛɪᴠᴇ",
            kb_lock()
        )

    # ── Stats ──
    elif data == "menu:stats":
        await edit(
            text_stats(),
            InlineKeyboardMarkup([
                [
                    InlineKeyboardButton("↻  Rᴇꜰʀᴇsʜ", callback_data="menu:stats"),
                    InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main"),
                ]
            ]),
        )

    # ── Users ──
    elif data == "menu:users" or data.startswith("users:page:"):
        global _users_page
        page = int(data.split(":")[2]) if data.startswith("users:page:") else 0
        users = get_today_users()
        if not users:
            await edit("◎  <b>Usᴇʀs</b>\n\n━━━━━━━━━━━━━━━━━━━━━━\n▸ Nᴏ ᴜsᴇʀ ʜᴀs ᴍᴇssᴀɢᴇᴅ ᴛᴏᴅᴀʏ", kb_back())
        else:
            pages = users_page_count(len(users))
            _users_page = max(0, min(page, pages - 1))
            await edit(
                f"👥 <b>Today's Users ({len(users)})</b> — page {_users_page + 1}/{pages}\n\n"
                f"Tap a name to see the details:",
                kb_users_list(users, _users_page),
            )

    elif data == "noop":
        pass

    # ── User Detail ──
    elif data.startswith("user:detail:"):
        uid = int(data.split(":")[2])
        u = get_user(uid)
        if not u:
            await edit("✘  <b>Usᴇʀ ɴᴏᴛ ꜰᴏᴜɴᴅ.</b>", kb_back())
            return
        await edit(text_user_detail(uid), kb_user_detail(uid, u["ai_status"]))

    # ── Pause User ──
    elif data.startswith("user:pause:"):
        uid = int(data.split(":")[2])
        pause_user(uid, manual=True)
        u = get_user(uid)
        await edit(text_user_detail(uid), kb_user_detail(uid, "paused"))

    # ── Resume User ──
    elif data.startswith("user:resume:"):
        uid = int(data.split(":")[2])
        resume_user(uid)
        await edit(text_user_detail(uid), kb_user_detail(uid, "active"))

    # ── Clear Memory ──
    elif data.startswith("user:clear:"):
        uid = int(data.split(":")[2])
        clear_memory(uid)
        ds_note = await asyncio.to_thread(clear_ds_session, uid)
        u = get_user(uid)
        await edit(
            f"✖  <b>Mᴇᴍᴏʀʏ Cʟᴇᴀʀᴇᴅ  ✓</b>{ds_note}\n\n{text_user_detail(uid)}",
            kb_user_detail(uid, u["ai_status"] if u else "active"),
        )

    # ── Last 10 Messages ──
    elif data.startswith("user:msgs:"):
        uid = int(data.split(":")[2])
        await edit(
            text_last_msgs(uid),
            InlineKeyboardMarkup([[
                InlineKeyboardButton("↲  Bᴀᴄᴋ", callback_data=f"user:detail:{uid}")
            ]]),
        )

    # ── Logs ──
    elif data == "menu:logs":
        await edit(
            text_logs(),
            InlineKeyboardMarkup([
                [
                    InlineKeyboardButton("↻  Rᴇꜰʀᴇsʜ", callback_data="menu:logs"),
                    InlineKeyboardButton("↲  Mᴀɪɴ Mᴇɴᴜ", callback_data="menu:main"),
                ]
            ]),
        )

    # ── User Search ──
    elif data == "menu:search":
        _waiting_search.add(ADMIN_ID)
        await edit(
            "◆  <b>Usᴇʀ Sᴇᴀʀᴄʜ</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Usᴇʀɴᴀᴍᴇ: <code>@rahim123</code>\n"
            "▸ Usᴇʀ ID:   <code>123456789</code>\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            InlineKeyboardMarkup([[
                InlineKeyboardButton("✘  Cᴀɴᴄᴇʟ", callback_data="menu:main")
            ]]),
        )

    # ── Settings ──
    elif data == "menu:settings":
        current = get_setting("current_model") or DEFAULT_MODEL
        model_name = MODEL_MAP.get(current, "Unknown")
        await edit(
            f"⚙  <b>Sᴇᴛᴛɪɴɢs</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            f"•  <b>Mᴏᴅᴇʟ</b>:        <code>{he(model_name)}</code>\n"
            f"•  <b>Pᴀᴜsᴇ ᴛɪᴍᴇ</b>:   <code>{PAUSE_MINUTES} ᴍɪɴ</code>\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            kb_settings(),
        )

    # ── Model Select ──
    elif data.startswith("model:"):
        key = data[6:]
        if key in MODEL_MAP:
            old = get_setting("current_model") or DEFAULT_MODEL
            set_setting("current_model", key)
            add_log("MODEL_CHANGE", f"{MODEL_MAP.get(old, old)} → {MODEL_MAP[key]}")
            await edit(
                f"⚙  <b>Sᴇᴛᴛɪɴɢs</b>\n\n"
                "━━━━━━━━━━━━━━━━━━━━━━\n"
                f"•  <b>Mᴏᴅᴇʟ</b>:        <code>{he(MODEL_MAP[key])}  ✓</code>\n"
                f"•  <b>Pᴀᴜsᴇ ᴛɪᴍᴇ</b>:   <code>{PAUSE_MINUTES} ᴍɪɴ</code>\n"
                "━━━━━━━━━━━━━━━━━━━━━━",
                kb_settings(),
            )

    # ── Memory ──
    elif data == "menu:memory":
        await edit(text_memory(), kb_memory())

    elif data == "mem:toggle":
        if get_setting("daily_clear") == "on":
            set_setting("daily_clear", "off")
            add_log("DAILY_CLEAR", "OFF")
        else:
            set_setting("daily_clear", "on")
            set_setting("last_clear_date", today_str())
            add_log("DAILY_CLEAR", "ON")
        await edit(text_memory(), kb_memory())

    elif data == "mem:clearall":
        await edit(
            "⚠  <b>Cʟᴇᴀʀ ALL Mᴇᴍᴏʀʏ?</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Eᴠᴇʀʏ ᴜsᴇʀ's ᴍᴇssᴀɢᴇs ᴅᴇʟᴇᴛᴇᴅ\n"
            "▸ Dᴀʀᴋ X Pʀᴏ ᴄʜᴀᴛs ᴄʟᴇᴀʀᴇᴅ\n"
            "▸ Cᴀɴɴᴏᴛ ʙᴇ ᴜɴᴅᴏɴᴇ\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            InlineKeyboardMarkup([
                [InlineKeyboardButton("✓  Yᴇs, Cʟᴇᴀʀ Eᴠᴇʀʏᴛʜɪɴɢ", callback_data="mem:clearall:yes")],
                [InlineKeyboardButton("✘  Cᴀɴᴄᴇʟ", callback_data="menu:memory")],
            ]),
        )

    elif data == "mem:clearall:yes":
        await edit("◉  <b>Cʟᴇᴀʀɪɴɢ ᴀʟʟ ᴍᴇᴍᴏʀʏ…</b>", None)
        summary = await asyncio.to_thread(clear_all_memory)
        await edit("✖  <b>Aʟʟ Mᴇᴍᴏʀʏ Cʟᴇᴀʀᴇᴅ  ✓</b>\n\n" + summary_text(summary), kb_memory())

    # ── Voice Transcript toggle ──
    elif data == "toggle:voice_transcript":
        cur = get_setting("voice_transcript")
        new_val = "off" if cur == "on" else "on"
        set_setting("voice_transcript", new_val)
        add_log("VOICE_TRANSCRIPT", f"→ {new_val}")
        current_model = get_setting("current_model") or DEFAULT_MODEL
        model_name    = MODEL_MAP.get(current_model, "Unknown")
        await edit(
            f"⚙  <b>Sᴇᴛᴛɪɴɢs</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            f"•  <b>Mᴏᴅᴇʟ</b>:              <code>{he(model_name)}</code>\n"
            f"•  <b>Pᴀᴜsᴇ ᴛɪᴍᴇ</b>:         <code>{PAUSE_MINUTES} ᴍɪɴ</code>\n"
            f"•  <b>Vᴏɪᴄᴇ Tʀᴀɴsᴄʀɪᴘᴛ</b>:  <code>{'ON  ✓' if new_val == 'on' else 'OFF  ✘'}</code>\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            kb_settings(),
        )

    # ── DeepSeek options ──
    elif data == "menu:dsopts":
        await edit(text_dsopts(), kb_dsopts())

    elif data.startswith("ds:toggle:"):
        feat = data.split(":")[2]
        if feat in ("thinking", "search", "files"):
            key = f"ds_{feat}"
            new_val = "off" if _onoff(key) else "on"
            set_setting(key, new_val)
            add_log("DS_OPTION", f"{feat} → {new_val}")
        await edit(text_dsopts(), kb_dsopts())

    # ── System prompt ──
    elif data == "menu:sysprompt":
        _waiting_prompt.discard(ADMIN_ID)
        await edit(text_sysprompt(), kb_sysprompt())

    elif data == "sp:view":
        data_bytes = get_system_prompt().encode("utf-8")
        await ctx.bot.send_document(
            chat_id=q.message.chat_id,
            document=io.BytesIO(data_bytes),
            filename="system_prompt.txt",
            caption=f"▸  Sʏsᴛᴇᴍ Pʀᴏᴍᴘᴛ ({len(data_bytes)} bytes)",
        )

    elif data == "sp:replace":
        _waiting_prompt.add(ADMIN_ID)
        await edit(
            "▸  <b>Rᴇᴘʟᴀᴄᴇ Sʏsᴛᴇᴍ Pʀᴏᴍᴘᴛ</b>\n\n"
            "━━━━━━━━━━━━━━━━━━━━━━\n"
            "▸ Sᴇɴᴅ ɴᴇᴡ ᴘʀᴏᴍᴘᴛ ᴀs <b>.ᴛxᴛ</b> ꜰɪʟᴇ (UTF-8)\n"
            "▸ Cᴜʀʀᴇɴᴛ ᴠᴇʀsɪᴏɴ ʙᴀᴄᴋᴇᴅ ᴜᴘ ᴀᴜᴛᴏᴍᴀᴛɪᴄᴀʟʟʏ\n"
            "━━━━━━━━━━━━━━━━━━━━━━",
            InlineKeyboardMarkup([[InlineKeyboardButton("✘  Cᴀɴᴄᴇʟ", callback_data="menu:sysprompt")]]),
        )

    elif data == "sp:restore":
        if os.path.exists(SYSTEM_PROMPT_BACKUP_FILE):
            try:
                with open(SYSTEM_PROMPT_BACKUP_FILE, "r", encoding="utf-8-sig") as f:
                    previous = f.read()
                current = get_system_prompt()
                _write_text_atomic(SYSTEM_PROMPT_BACKUP_FILE, current)
                _write_text_atomic(SYSTEM_PROMPT_FILE, previous)
                add_log("PROMPT_RESTORE", f"{len(previous)} chars")
                await edit("↻  <b>Pʀᴇᴠɪᴏᴜs Pʀᴏᴍᴘᴛ Rᴇsᴛᴏʀᴇᴅ  ✓</b>\n\n" + text_sysprompt(), kb_sysprompt())
            except Exception as e:
                await edit(f"✘  Rᴇsᴛᴏʀᴇ ꜰᴀɪʟᴇᴅ: <code>{he(str(e))}</code>", kb_sysprompt())
        else:
            await edit("▸  Nᴏ ᴘʀᴇᴠɪᴏᴜs ᴠᴇʀsɪᴏɴ sᴀᴠᴇᴅ ʏᴇᴛ.\n\n" + text_sysprompt(), kb_sysprompt())

# ============================================================
#  MAIN — Run both bots together
# ============================================================
async def run_control_panel():
    """Run the Control Panel Bot"""
    app = (
        Application.builder()
        .token(BOT_TOKEN)
        .build()
    )
    app.add_handler(CommandHandler("start", cmd_start))
    app.add_handler(CallbackQueryHandler(on_callback))
    app.add_handler(MessageHandler(filters.Document.ALL, on_document))   # before the text handler (captions!)
    app.add_handler(
        MessageHandler((filters.TEXT | filters.CAPTION) & ~filters.COMMAND, on_message)
    )
    log.info("Control Panel Bot starting...")
    await app.initialize()
    await app.start()
    await app.updater.start_polling(allowed_updates=Update.ALL_TYPES)
    return app

async def _keep_alive():
    """Keeps both the control panel and the userbot running indefinitely"""
    while True:
        await asyncio.sleep(1)

async def main():
    global _userbot_ready

    # DB init
    init_db()
    log.info("Database ready.")

    # Start the control panel bot first
    panel_app = await run_control_panel()
    global _panel_bot
    _panel_bot = panel_app.bot
    log.info("Control Panel Bot started.")

    # Auto-resume + daily auto-clear background tasks
    asyncio.create_task(auto_resume_task())
    asyncio.create_task(daily_clear_task())

    # If a session already exists, connect automatically
    await userbot.connect()
    if await userbot.is_user_authorized():
        _userbot_ready = True
        log.info("✅ Userbot already logged in — session found!")
        # Userbot is logged in — keep the event loop running
        log.info("✅ DARK X INBOX BOT is running!")
        log.info("Press Ctrl+C to stop.")
        try:
            await userbot.run_until_disconnected()
        finally:
            await panel_app.updater.stop()
            await panel_app.stop()
            await panel_app.shutdown()
    else:
        # Userbot is not logged in — keep the control panel running so the admin can log in
        log.info("⚠️ Userbot not logged in. Admin must login via bot (/start).")
        log.info("✅ DARK X INBOX BOT (Control Panel only) is running!")
        log.info("Press Ctrl+C to stop.")
        try:
            await _keep_alive()
        except (asyncio.CancelledError, KeyboardInterrupt):
            pass
        finally:
            await panel_app.updater.stop()
            await panel_app.stop()
            await panel_app.shutdown()

if __name__ == "__main__":
    # ── Startup config validation ──
    errors = []
    if not API_ID or API_ID == 0:
        errors.append("Set API_ID (int)")
    if not API_HASH:
        errors.append("Set API_HASH (str)")
    if not BOT_TOKEN:
        errors.append("Set BOT_TOKEN (str)")
    if not ADMIN_ID or ADMIN_ID == 0:
        errors.append("Set ADMIN_ID (int)")
    if errors:
        print("❌ Configuration Error — fix these at the top of main.py:")
        for e in errors:
            print(f"   • {e}")
        raise SystemExit(1)

    asyncio.run(main())
