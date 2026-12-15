"""
deepseek.py — DeepSeek Chat API provider for the Telegram bot

Endpoints used:
  POST /api/v0/chat/create_pow_challenge
  POST /api/v0/chat/completion          (SSE stream)
  POST /api/v0/chat_session/create
  POST /api/v0/file/upload_file
  GET  /api/v0/file/fetch_files

  POST /api/v0/chat_session/delete

SSE fragment types: THINK, TOOL_SEARCH, TOOL_OPEN, RESPONSE, TIP

NOTE: this copy does NOT inject any system prompt itself - the caller builds the full
prompt (the DM bot uses the shared system_prompt.txt).
"""

from __future__ import annotations

import json
import logging
import os
import re
import threading
import time
import uuid
from pathlib import Path

from curl_cffi import requests as cffi_requests

from pow_solver import solve_pow, build_pow_response

logger = logging.getLogger(__name__)

# ══════════════════════════════════════════════════════════════
# CONFIG  (fill in from your HAR / environment)
# ══════════════════════════════════════════════════════════════
DS_BASE_URL     = "https://chat.deepseek.com/api/v0"

# ── Credentials (from your HAR capture) ───────────────────────
DS_BEARER_TOKEN = os.getenv("DS_BEARER_TOKEN", "ZQQqQ4lsAVWw2sGETK2x683B+pdYaEC1joa+aobJjjPh2sGIvwsOdsAZrCL/BmzM")
DS_DEVICE_ID    = os.getenv("DS_DEVICE_ID", "82593fa2-74f6-486d-b674-a20344aa3cd1")
DS_HIF_LEIM     = os.getenv("DS_HIF_LEIM", "i0O4ukpAfp4/H4/H+W0DSjR3q6VwjfPr0RlJle+PKZjjdE2JNhE6fAc=.F9iG87UMLU67LbcV")
DS_SHUMEI_ID    = os.getenv("DS_SHUMEI_ID", "BmpLM5Bl6hjvo25cm77Vi8pPerOjgT5d3SSNJefu4FGm24NEj/2Ba9ySsmh0FKSzcFTdPEiBqsZjX4WEIA1Pd4g==")

DS_COOKIE_FILE  = Path(__file__).resolve().parent / "deepseek_cookies.json"

DEFAULT_DS_COOKIES = {
    "smidV2":        "202611061116432b6edf2811fe903997a1530d483dfad5009b2b209d7c46b20",
    "ds_session_id": "cc021f8515c24ca68095aa83ffbb00fe",
    ".thumbcache_6b2e5483f9d858d7c661c5e276b6a6ae":
        "mpLM5Bl6hjvo25cm77Vi8pPerOjgT5d3SSNJefu4FGm24NEj/2Ba9ySsmh0FKSzcFTdPEiBqsZjX4WEIA1Pd4g%3D%3D",
}

DS_HEADERS_BASE = {
    "x-client-version":          "2.7.1",
    "x-client-platform":         "web",
    "x-client-bundle-id":        "com.deepseek.chat",
    "x-client-locale":           "en_US",
    "x-client-timezone-offset":  "21600",
    "x-device-model":            "",
    "accept":                    "*/*",
    "content-type":              "application/json",
    "origin":                    "https://chat.deepseek.com",
    "sec-fetch-site":            "same-origin",
    "sec-fetch-mode":            "cors",
    "sec-fetch-dest":            "empty",
    "accept-encoding":           "gzip, deflate, br",
    "accept-language":           "en-US,en;q=0.9",
    "user-agent": (
        "Mozilla/5.0 (Linux; Android 10; K) "
        "AppleWebKit/537.36 (KHTML, like Gecko) "
        "Chrome/154.0.0.0 Mobile Safari/537.36"
    ),
}

# ══════════════════════════════════════════════════════════════
# COOKIE STORE
# ══════════════════════════════════════════════════════════════
_ds_cookie_lock = threading.Lock()
_DS_COOKIES: dict = {}


def _load_ds_cookies() -> dict:
    if DS_COOKIE_FILE.exists():
        try:
            data = json.loads(DS_COOKIE_FILE.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                return {str(k): str(v) for k, v in data.items() if v}
        except Exception:
            pass
    return {}


def _save_ds_cookies(cookies: dict) -> None:
    try:
        tmp = DS_COOKIE_FILE.with_suffix(".json.tmp")
        tmp.write_text(json.dumps(cookies, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(DS_COOKIE_FILE)
    except Exception:
        logger.exception("Failed to save deepseek cookies")


def _init_cookies():
    global _DS_COOKIES
    # saved file first, then DEFAULT_DS_COOKIES on top, so fresh cookies in the
    # code are never overridden by a stale deepseek_cookies.json
    _DS_COOKIES = _load_ds_cookies()
    _DS_COOKIES.update(DEFAULT_DS_COOKIES)
    _save_ds_cookies(_DS_COOKIES)


_init_cookies()


def get_ds_cookies() -> dict:
    with _ds_cookie_lock:
        return dict(_DS_COOKIES)


def update_ds_cookies(new_cookies: dict) -> None:
    with _ds_cookie_lock:
        _DS_COOKIES.update({k: str(v) for k, v in new_cookies.items() if v})
        snapshot = dict(_DS_COOKIES)
    _save_ds_cookies(snapshot)


# ══════════════════════════════════════════════════════════════
# HTTP SESSION
# ══════════════════════════════════════════════════════════════
def _make_session() -> cffi_requests.Session:
    s = cffi_requests.Session(impersonate="chrome110")
    cookies = get_ds_cookies()
    for k, v in cookies.items():
        s.cookies.set(k, v)
    return s


def _make_headers(extra: dict = None) -> dict:
    h = dict(DS_HEADERS_BASE)
    h["authorization"] = f"Bearer {DS_BEARER_TOKEN}"
    h["x-device-id"]   = DS_DEVICE_ID
    h["x-hif-leim"]    = DS_HIF_LEIM
    if extra:
        h.update(extra)
    return h


def _safe_close(obj):
    try:
        if obj is not None:
            obj.close()
    except Exception:
        pass


# ══════════════════════════════════════════════════════════════
# POW
# ══════════════════════════════════════════════════════════════
def fetch_pow_challenge(target_path: str) -> str | None:
    """Fetch a fresh PoW challenge from DeepSeek and solve it.
    Returns the solved x-ds-pow-response header value, or None on failure."""
    session = _make_session()
    try:
        resp = session.post(
            f"{DS_BASE_URL}/chat/create_pow_challenge",
            headers=_make_headers(),
            json={"target_path": target_path},
            timeout=15,
        )
        if resp.status_code != 200:
            logger.error("PoW challenge fetch failed: HTTP %d | %s",
                         resp.status_code, resp.text[:300])
            return None
        data = resp.json()
        biz = (data.get("data") or {}).get("biz_data") or {}
        challenge_data = biz.get("challenge")
        if not challenge_data:
            logger.error("PoW challenge: bad response: %s", resp.text[:300])
            return None
        logger.info("PoW: solving difficulty=%d ...", challenge_data["difficulty"])
        t0 = time.time()
        answer = solve_pow(
            challenge_data["challenge"],
            challenge_data["salt"],
            challenge_data["expire_at"],
            challenge_data["difficulty"],
        )
        logger.info("PoW: solved in %.2fs answer=%d", time.time() - t0, answer)
        return build_pow_response(challenge_data, answer)
    except Exception:
        logger.exception("fetch_pow_challenge error")
        return None
    finally:
        _safe_close(session)


# ══════════════════════════════════════════════════════════════
# SESSION CREATE
# ══════════════════════════════════════════════════════════════
def create_ds_session() -> str | None:
    """Create a new DeepSeek chat session. Returns session UUID or None.

    Real response shape (HAR):
      {"code":0,"data":{"biz_code":0,"biz_data":{"chat_session":{"id":"..."},"ttl_seconds":...}}}
    """
    session = _make_session()
    try:
        resp = session.post(
            f"{DS_BASE_URL}/chat_session/create",
            headers=_make_headers(),
            json={},
            timeout=15,
        )
        if resp.status_code != 200:
            logger.error("create_ds_session failed: HTTP %d | %s",
                         resp.status_code, resp.text[:300])
            return None
        data = resp.json()
        biz = (data.get("data") or {}).get("biz_data") or {}
        sid = (
            (biz.get("chat_session") or {}).get("id")
            or biz.get("id")
            or biz.get("chat_session_id")
        )
        if not sid:
            # HTTP 200 but API-level error (invalid token, captcha, etc.)
            logger.error("create_ds_session: no session id in response: %s", resp.text[:300])
            return None
        logger.info("DS session created: %s", sid)
        return sid
    except Exception:
        logger.exception("create_ds_session error")
        return None
    finally:
        _safe_close(session)


# ══════════════════════════════════════════════════════════════
# MAIN CHAT  (SSE streaming)
# ══════════════════════════════════════════════════════════════
def deepseek_chat(
    prompt: str,
    ds_session_id: str | None = None,
    parent_message_id=None,
    thinking_enabled: bool = False,
    search_enabled: bool = False,
    ref_file_ids: list = None,
    on_status=None,          # callback(str) for live status updates
    on_event=None,           # callback(dict): live snapshot {phase, think, searches, opens}
) -> dict:
    """
    Call DeepSeek /chat/completion.

    on_status(text): called with live status strings like
        "🔍 Searching: query..."
        "🧠 Thinking..."
        "📄 Reading: site.com"
    so the bot can edit the Telegram message in real time.

    Returns:
        {
          "text": str,            # final RESPONSE text
          "think": str,           # THINK content (may be empty)
          "searches": list,       # list of {"query": ..., "results": [...]}
          "ds_session_id": str,
          "parent_message_id": int | None,
          "error": str | None,
        }
    """
    result = {
        "text":               "",
        "think":              "",
        "searches":           [],
        "ds_session_id":      ds_session_id,
        "parent_message_id":  parent_message_id,
        "error":              None,
    }

    # DB stores the parent id as TEXT; the API expects an integer
    if isinstance(parent_message_id, str):
        parent_message_id = int(parent_message_id) if parent_message_id.strip().isdigit() else None
        result["parent_message_id"] = parent_message_id

    # ── 1. Create session if needed ──────────────────────────
    if not ds_session_id:
        sid = create_ds_session()
        if not sid:
            result["error"] = "Failed to create DeepSeek session"
            return result
        ds_session_id = sid
        result["ds_session_id"] = sid

    # ── 2. Fetch & solve PoW ──────────────────────────────────
    pow_response = fetch_pow_challenge("/api/v0/chat/completion")
    if not pow_response:
        result["error"] = "Failed to solve PoW challenge"
        return result

    # ── 3. Build payload (caller already put any instructions in `prompt`) ──
    payload = {
        "chat_session_id":  ds_session_id,
        "parent_message_id": parent_message_id,
        "model_type":       "default",
        "prompt":           prompt,
        "ref_file_ids":     ref_file_ids or [],
        "thinking_enabled": thinking_enabled,
        "search_enabled":   search_enabled,
        "action":           None,
        "preempt":          False,
        "shumei_device_id": DS_SHUMEI_ID,
    }

    headers = _make_headers({"x-ds-pow-response": pow_response})
    headers["referer"] = f"https://chat.deepseek.com/a/chat/s/{ds_session_id}"

    session = None
    response = None

    try:
        session = _make_session()
        response = session.post(
            f"{DS_BASE_URL}/chat/completion",
            headers=headers,
            json=payload,
            stream=True,
            timeout=300,   # long thinking / many web searches can take minutes
        )

        if response.status_code != 200:
            body = ""
            try:
                body = response.text[:300]
            except Exception:
                pass
            logger.error("completion failed: HTTP %d | %s", response.status_code, body)
            result["error"] = f"HTTP {response.status_code}"
            return result

        # ── 4. Parse SSE stream ───────────────────────────────
        # Real stream shape (HAR):
        #   event: ready            data: {"request_message_id":1,"response_message_id":2,...}
        #   (no event line)         data: {"v":{"response":{"message_id":2,"fragments":[{...}]}}}
        #   (no event line)         data: {"p":"response/fragments/-1/content","o":"APPEND","v":"!"}
        #   (no event line)         data: {"v":" How"}          <- continues previous path/op
        #   (no event line)         data: {"p":"response","o":"BATCH","v":[...]}
        #   event: close
        fragments: list = []          # each: {"type","content",...}
        state = {"path": None, "op": "APPEND", "msg_id": None, "last_status": ""}

        def _notify(text: str):
            if on_status and text != state["last_status"]:
                state["last_status"] = text
                try:
                    on_status(text)
                except Exception:
                    pass

        def _fragment_notify(frag: dict):
            ftype = frag.get("type", "")
            if ftype == "THINK":
                _notify("🧠 *Thinking...*")
            elif ftype == "TOOL_SEARCH":
                queries = frag.get("queries") or []
                if queries:
                    q = queries[0] if isinstance(queries[0], str) else queries[0].get("query", "")
                    if q:
                        _notify(f"🔍 *Searching:* `{q}`")
            elif ftype == "TOOL_OPEN":
                url = frag.get("url", "") or ""
                domain = url.split("/")[2] if url.count("/") >= 2 else url
                if domain:
                    _notify(f"📄 *Reading:* `{domain}`")

        _PHASES = {"THINK": "thinking", "TOOL_SEARCH": "searching",
                   "TOOL_OPEN": "reading", "RESPONSE": "answering"}
        emit_state = {"t": 0.0, "sig": None}

        def _emit(force: bool = False):
            """Send a snapshot of what DeepSeek is doing to on_event (throttled)."""
            if not on_event:
                return
            last_type = fragments[-1].get("type", "") if fragments else ""
            phase = _PHASES.get(last_type, "thinking")
            sig = (phase, len(fragments))
            now = time.time()
            if not force and sig == emit_state["sig"] and now - emit_state["t"] < 0.3:
                return
            emit_state["sig"], emit_state["t"] = sig, now

            think_txt = "\n\n".join((f.get("content", "") or "").strip() for f in fragments
                                    if f.get("type") == "THINK" and (f.get("content") or "").strip())
            searches, opens = [], []
            for f in fragments:
                ft = f.get("type", "")
                if ft == "TOOL_SEARCH":
                    qlist = [q if isinstance(q, str) else (q or {}).get("query", "")
                             for q in (f.get("queries") or [])]
                    qlist = [q for q in qlist if q]
                    res = [{"title": r.get("title", ""), "url": r.get("url", "")}
                           for r in (f.get("results") or []) if isinstance(r, dict)]
                    searches.append({"query": " | ".join(qlist), "queries": qlist,
                                     "results": res})
                elif ft == "TOOL_OPEN":
                    u = f.get("url") or ""
                    if not u and isinstance(f.get("result"), dict):
                        u = f["result"].get("url", "") or ""
                    if u:
                        opens.append(u)
            try:
                on_event({"phase": phase, "think": think_txt,
                          "searches": searches, "opens": opens})
            except Exception:
                pass

        def _set_field(frag: dict, field: str, op: str, val):
            if field == "content":
                if op == "APPEND":
                    frag["content"] = frag.get("content", "") + (val if isinstance(val, str) else "")
                else:
                    frag["content"] = val if isinstance(val, str) else ""
            else:
                cur = frag.get(field)
                if op == "APPEND" and isinstance(cur, list) and isinstance(val, list):
                    cur.extend(val)
                elif op == "APPEND" and isinstance(cur, str) and isinstance(val, str):
                    frag[field] = cur + val
                else:
                    frag[field] = val
            _fragment_notify(frag)

        def _apply(path, op, val):
            if path is None:
                return
            op = op or "APPEND"

            if op == "BATCH" and isinstance(val, list):
                for sub in val:
                    if isinstance(sub, dict):
                        sp = sub.get("p")
                        full = f"{path}/{sp}" if sp else path
                        _apply(full, sub.get("o") or "SET", sub.get("v"))
                return

            if path == "response/fragments" and op == "APPEND" and isinstance(val, list):
                for fr in val:
                    if isinstance(fr, dict):
                        fragments.append(dict(fr))
                        _fragment_notify(fragments[-1])
                return

            m = re.match(r"^response/fragments/(-?\d+)/(\w+)$", path)
            if m:
                idx = int(m.group(1))
                if idx < 0:
                    idx = len(fragments) + idx      # -1 == LAST fragment
                if idx < 0:
                    return
                while len(fragments) <= idx:
                    fragments.append({"type": "", "content": ""})
                _set_field(fragments[idx], m.group(2), op, val)

        def _handle_data(raw: str):
            try:
                obj = json.loads(raw)
            except Exception:
                return
            if not isinstance(obj, dict):
                return

            p = obj.get("p")
            v = obj.get("v")

            # full response object (first data chunk)
            if p is None and isinstance(v, dict) and isinstance(v.get("response"), dict):
                resp_obj = v["response"]
                if resp_obj.get("message_id") is not None:
                    state["msg_id"] = resp_obj["message_id"]
                for fr in resp_obj.get("fragments") or []:
                    if isinstance(fr, dict):
                        fragments.append(dict(fr))
                        _fragment_notify(fragments[-1])
                return

            if p is not None:
                # "o" may be omitted: text under .../content is a streamed delta (APPEND),
                # anything else (status, flags, ...) is a plain SET
                o = obj.get("o")
                if not o:
                    o = "APPEND" if (p.endswith("/content") and isinstance(v, str)) else "SET"
                state["path"], state["op"] = p, o
                _apply(p, o, v)
                return

            if "v" not in obj:
                return
            # path-less delta: more text for the fragment currently being written
            if isinstance(v, str) and fragments:
                _set_field(fragments[-1], "content", "APPEND", v)
            elif state["path"]:
                _apply(state["path"], state["op"], v)

        event_type = None
        data_lines = []

        def flush_event():
            nonlocal event_type, data_lines
            if not data_lines:
                return
            raw = "\n".join(data_lines)
            data_lines = []
            if event_type == "ready":
                try:
                    d = json.loads(raw)
                    if isinstance(d, dict) and d.get("response_message_id") is not None:
                        state["msg_id"] = d["response_message_id"]
                except Exception:
                    pass
            elif event_type in (None, "message"):
                _handle_data(raw)
                _emit()
            # update_session / title / close / etc. carry no answer text

        for line in response.iter_lines():
            if isinstance(line, bytes):
                line = line.decode("utf-8", errors="ignore")
            line = line.rstrip("\r")

            if line == "":
                flush_event()
                event_type = None
                continue
            if line.startswith("event:"):
                flush_event()
                event_type = line[6:].strip()
                if event_type == "close":
                    break
                continue
            if line.startswith("data:"):
                d = line[5:]
                if d.startswith(" "):
                    d = d[1:]
                data_lines.append(d)

        flush_event()
        _emit(force=True)

        # ── 5. Collect results from fragments ────────────────
        think_parts    = []
        response_parts = []
        searches       = []

        for frag in fragments:
            ftype   = frag.get("type", "")
            content = frag.get("content", "") or ""

            if ftype == "THINK":
                if content:
                    think_parts.append(content)
            elif ftype == "RESPONSE":
                if content:
                    response_parts.append(content)
            elif ftype == "TOOL_SEARCH":
                entry = {"query": "", "results": []}
                queries = [q if isinstance(q, str) else (q or {}).get("query", "")
                           for q in (frag.get("queries") or [])]
                entry["query"] = " | ".join(q for q in queries if q)
                results = frag.get("results") or []
                if results:
                    entry["results"] = [
                        {"title": r.get("title", ""), "url": r.get("url", "")}
                        for r in results[:5] if isinstance(r, dict)
                    ]
                searches.append(entry)

        answer = "".join(response_parts)
        # web-search answers carry citation markers like [reference:3] — drop them
        answer = re.sub(r"[ \t]?\[(?:reference|citation):\s*\d+\]", "", answer)
        result["text"]              = answer.strip()
        result["think"]             = "\n\n".join(p.strip() for p in think_parts).strip()
        result["searches"]          = searches
        # next turn chains onto the assistant message id of this reply
        if state["msg_id"] is not None:
            result["parent_message_id"] = state["msg_id"]

        if not result["text"] and not result["think"]:
            result["error"] = "Empty response from DeepSeek"

    except Exception as e:
        logger.exception("deepseek_chat error")
        result["error"] = str(e)
    finally:
        _safe_close(response)
        _safe_close(session)

    return result


# ══════════════════════════════════════════════════════════════
# SESSION DELETE
# ══════════════════════════════════════════════════════════════
def delete_ds_session(session_id: str) -> bool:
    """Delete a chat on DeepSeek's server. True on success."""
    if not session_id:
        return False
    session = _make_session()
    try:
        resp = session.post(
            f"{DS_BASE_URL}/chat_session/delete",
            headers=_make_headers(),
            json={"chat_session_ids": [session_id]},
            timeout=15,
        )
        if resp.status_code != 200:
            logger.error("delete_ds_session HTTP %d | %s", resp.status_code, resp.text[:200])
            return False
        data = resp.json()
        ok = data.get("code") == 0 and (data.get("data") or {}).get("biz_code", 0) == 0
        if not ok:
            logger.error("delete_ds_session failed: %s", resp.text[:200])
        return ok
    except Exception:
        logger.exception("delete_ds_session error")
        return False
    finally:
        _safe_close(session)


# ══════════════════════════════════════════════════════════════
# FILE UPLOAD
# ══════════════════════════════════════════════════════════════
LAST_UPLOAD_ERROR: str = ""      # human-readable reason of the last failed upload


def _first_file_obj(biz: dict) -> dict:
    """Upload/fetch responses may nest the file differently; find the file dict."""
    if isinstance(biz.get("files"), list) and biz["files"]:
        return biz["files"][0]
    if isinstance(biz.get("file"), dict):
        return biz["file"]
    return biz


def upload_file_to_deepseek(file_bytes: bytes, filename: str) -> str | None:
    """
    Upload a file/image to DeepSeek. Returns the file_id on success, None on failure
    (reason in LAST_UPLOAD_ERROR). Polls until status = SUCCESS.
    """
    global LAST_UPLOAD_ERROR
    import mimetypes

    LAST_UPLOAD_ERROR = ""
    content_type = mimetypes.guess_type(filename)[0] or "application/octet-stream"

    # Step 1: get PoW for upload
    pow_response = fetch_pow_challenge("/api/v0/file/upload_file")
    if not pow_response:
        LAST_UPLOAD_ERROR = "PoW challenge failed"
        logger.error("PoW for file upload failed")
        return None

    headers = _make_headers({
        "x-ds-pow-response":  pow_response,
        "x-file-size":        str(len(file_bytes)),
        "x-thinking-enabled": "0",
        "x-model-type":       "default",
    })
    headers.pop("content-type", None)   # let curl_cffi set the multipart boundary

    session = _make_session()
    mime = None
    try:
        # Step 2: upload (multipart)
        try:
            from curl_cffi import CurlMime
            mime = CurlMime()
            mime.addpart(name="file", content_type=content_type,
                         filename=filename, data=file_bytes)
            resp = session.post(
                f"{DS_BASE_URL}/file/upload_file",
                headers=headers,
                multipart=mime,
                timeout=60,
            )
        except ImportError:
            import io
            resp = session.post(
                f"{DS_BASE_URL}/file/upload_file",
                headers=headers,
                files={"file": (filename, io.BytesIO(file_bytes), content_type)},
                timeout=60,
            )

        if resp.status_code != 200:
            LAST_UPLOAD_ERROR = f"upload HTTP {resp.status_code}"
            logger.error("upload_file HTTP %d | %s", resp.status_code, resp.text[:300])
            return None

        data = resp.json()
        biz = (data.get("data") or {}).get("biz_data") or {}
        fobj = _first_file_obj(biz)
        file_id = fobj.get("id") or fobj.get("file_id")
        if not file_id:
            LAST_UPLOAD_ERROR = "no file id in upload response"
            logger.error("upload_file: no id in response: %s", resp.text[:300])
            return None
        logger.info("DS file uploaded: %s status=%s", file_id, fobj.get("status"))

        # Step 3: poll for SUCCESS
        status = fobj.get("status") or "PENDING"
        for _ in range(30):
            if status == "SUCCESS":
                logger.info("DS file ready: %s", file_id)
                return file_id
            if status not in ("PENDING", "PROCESSING", "PARSING", "UPLOADING"):
                LAST_UPLOAD_ERROR = f"file status {status}"
                logger.error("DS file status: %s | %s", status, str(fobj)[:300])
                return None
            time.sleep(1)
            r2 = session.get(
                f"{DS_BASE_URL}/file/fetch_files",
                headers=_make_headers(),
                params={"file_ids": file_id},
                timeout=15,
            )
            if r2.status_code == 200:
                biz2 = (r2.json().get("data") or {}).get("biz_data") or {}
                files = biz2.get("files") or []
                if files:
                    fobj = files[0]
                    status = fobj.get("status") or "PENDING"

        LAST_UPLOAD_ERROR = "upload timeout"
        logger.error("DS file upload timeout")
        return None

    except Exception:
        LAST_UPLOAD_ERROR = "upload exception"
        logger.exception("upload_file_to_deepseek error")
        return None
    finally:
        try:
            if mime is not None:
                mime.close()
        except Exception:
            pass
        _safe_close(session)
