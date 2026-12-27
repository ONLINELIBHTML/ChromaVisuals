#!/usr/bin/env python3
"""Chroma Social v1. Private, opt-in pilot relay; run behind an HTTPS reverse proxy."""

import argparse
import contextlib
import hashlib
import ipaddress
import json
import os
import re
import secrets
import sqlite3
import threading
import time
import unicodedata
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

MAX_BODY = 8192
MAX_NAMES = 256
MAX_INCOMING_PENDING = 64
MAX_MESSAGES = 200
MAX_AGE = 30 * 86400
GLOBAL_MESSAGE_LIMIT = 20000
# A relay-generated ID identifies a Chroma account; display names are never credentials.
ID = re.compile(r"[0-9a-f]{12}\Z", re.ASCII)
NAME = re.compile(r"[a-zA-Z0-9_]{1,16}\Z", re.ASCII)
BEARER = re.compile(r"Bearer ([a-zA-Z0-9_-]{43})\Z", re.ASCII)
DNS = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\Z", re.ASCII)
ADDRESS_DNS = re.compile(r"([a-zA-Z0-9.-]+)(?::([0-9]{1,5}))?\Z", re.ASCII)
ADDRESS_V6 = re.compile(r"\[([a-fA-F0-9:]+)\](?::([0-9]{1,5}))?\Z", re.ASCII)

DDL = """
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, token_hash BLOB NOT NULL UNIQUE,
  seen INTEGER NOT NULL DEFAULT 0, server TEXT
);
CREATE INDEX IF NOT EXISTS users_by_name_ci ON users(name COLLATE NOCASE);
CREATE TABLE IF NOT EXISTS edges (
  a TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  b TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  requester TEXT NOT NULL, accepted INTEGER NOT NULL CHECK (accepted IN (0,1)),
  PRIMARY KEY(a,b), CHECK(a<b), CHECK(requester=a OR requester=b)
);
CREATE INDEX IF NOT EXISTS edges_by_b ON edges(b);
CREATE TABLE IF NOT EXISTS blocks (
  owner TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  peer TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  PRIMARY KEY(owner,peer)
);
CREATE INDEX IF NOT EXISTS blocks_by_peer ON blocks(peer);
CREATE TABLE IF NOT EXISTS messages (
  id INTEGER PRIMARY KEY AUTOINCREMENT, a TEXT NOT NULL, b TEXT NOT NULL,
  sender TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL,
  FOREIGN KEY(a,b) REFERENCES edges(a,b) ON DELETE CASCADE,
  CHECK(sender=a OR sender=b)
);
CREATE INDEX IF NOT EXISTS messages_by_pair ON messages(a,b,id);
CREATE INDEX IF NOT EXISTS messages_by_time ON messages(ts);
"""


def response_bytes(obj):
    # 100×500 supplementary characters stay under the Java client's 384KiB response cap.
    return json.dumps(obj, ensure_ascii=False, separators=(",", ":")).encode("utf-8")


class Error(Exception):
    def __init__(self, status, code):
        self.status, self.code = status, code


def valid_name(name):
    if not isinstance(name, str) or not NAME.fullmatch(name):
        raise Error(400, "invalid_name")
    return name


def valid_message(text):
    if not isinstance(text, str) or not (
        1 <= len(text.strip()) <= 500 and len(text) <= 500
    ):
        raise Error(400, "invalid_message")
    if any(
        unicodedata.category(c) in {"Cc", "Cs", "Zl", "Zp"}
        or (unicodedata.category(c) == "Cf" and c not in ("\u200c", "\u200d"))
        or unicodedata.bidirectional(c)
        in {"RLO", "LRO", "RLE", "LRE", "PDF", "RLI", "LRI", "FSI", "PDI"}
        for c in text
    ):
        raise Error(400, "invalid_message")
    return text.strip()


def valid_server(raw):
    # Treat this as a label only. Never resolve or connect to a submitted server.
    if not isinstance(raw, str) or len(raw) > 253:
        raise Error(400, "invalid_server")
    ipv6 = ADDRESS_V6.fullmatch(raw)
    m = ipv6 or ADDRESS_DNS.fullmatch(raw)
    if not m:
        raise Error(400, "invalid_server")
    host = m.group(1).lower()
    if m.group(2) and not 1 <= int(m.group(2)) <= 65535:
        raise Error(400, "invalid_server")
    try:
        ip = ipaddress.ip_address(host)
    except ValueError:
        if ipv6:
            raise Error(400, "invalid_server") from None
        parts = host.split(".")
        if (
            len(parts) < 2
            or not all(DNS.fullmatch(p) for p in parts)
            or not re.fullmatch("[a-z]{2,63}|xn--[a-z0-9-]+", parts[-1])
            or parts[-1]
            in {
                "home",
                "lan",
                "local",
                "localhost",
                "localdomain",
                "onion",
                "internal",
                "test",
                "invalid",
            }
            or host.endswith(".home.arpa")
        ):
            raise Error(400, "invalid_server") from None
    else:
        if not ip.is_global or ip.is_multicast or ip.is_unspecified:
            raise Error(400, "invalid_server")
    if ipv6:
        host = "[" + host + "]"
    return host + (":" + str(int(m.group(2))) if m.group(2) else "")


class Limits:
    """Short-lived in-memory sliding window; only digests of network addresses are keys."""

    def __init__(self):
        self.buckets = {}
        self.lock = threading.Lock()
        self.salt = os.urandom(16)
        self.last = 0.0

    def ipkey(self, ip):
        return hashlib.blake2b(ip.encode(), key=self.salt, digest_size=12).digest()

    def take(self, key, limit, period):
        now = time.monotonic()
        with self.lock:
            if now - self.last > 60 or len(self.buckets) > 36000:
                self.buckets = {
                    k: v
                    for k, v in self.buckets.items()
                    if v[1] and v[1][-1] + v[0] > now
                }
                self.last = now
            if key not in self.buckets and len(self.buckets) >= 40000:
                raise Error(429, "rate_limited")
            _, q = self.buckets.setdefault(key, (period, deque()))
            while q and q[0] <= now - period:
                q.popleft()
            if len(q) >= limit:
                raise Error(429, "rate_limited")
            q.append(now)


class Store:
    def __init__(self, path, ttl=75, max_users=2000):
        self.path = str(path)
        self.ttl = ttl
        self.max_users = max_users
        self.rates = Limits()
        with contextlib.closing(self.connect()) as db:
            db.execute("PRAGMA journal_mode=WAL")
            db.executescript(DDL)
            self.cleanup(db)
            db.commit()

    def connect(self):
        db = sqlite3.connect(self.path, timeout=3)
        db.execute("PRAGMA foreign_keys=ON")
        db.execute("PRAGMA secure_delete=ON")
        db.row_factory = sqlite3.Row
        return db

    def cleanup(self, db):
        now = int(time.time())
        db.execute(
            "UPDATE users SET seen=0,server=NULL WHERE seen!=0 AND seen<=?",
            (now - self.ttl,),
        )
        db.execute("DELETE FROM messages WHERE ts<?", (now - MAX_AGE,))

    def count_owned_edges(self, db, who):
        # Accepted and outgoing use the owner's friend budget, not strangers' incoming requests.
        return db.execute(
            "SELECT count(*) FROM edges WHERE (a=? OR b=?) AND (accepted=1 OR requester=?)",
            (who, who, who),
        ).fetchone()[0]

    def count_incoming(self, db, who):
        return db.execute(
            "SELECT count(*) FROM edges WHERE (a=? OR b=?) AND accepted=0 AND requester<>?",
            (who, who, who),
        ).fetchone()[0]

    def state(self, db, user, name, now):
        friends = []
        incoming = []
        outgoing = []
        records = db.execute(
            """SELECT u.id,u.name,u.seen,u.server,e.requester,e.accepted
            FROM edges e JOIN users u ON u.id=CASE WHEN e.a=? THEN e.b ELSE e.a END
            WHERE e.a=? OR e.b=? ORDER BY u.name COLLATE NOCASE,u.id""",
            (user, user, user),
        )
        for v in records:
            peer = {"id": v["id"], "name": v["name"]}
            if v["accepted"]:
                online = v["seen"] > 0 and v["seen"] > now - self.ttl
                peer.update(
                    online=online, server=v["server"] if online else None
                )
                friends.append(peer)
            else:
                (outgoing if v["requester"] == user else incoming).append(peer)
        blocked = [
            dict(v)
            for v in db.execute(
                """SELECT u.id,u.name FROM users u JOIN blocks b
            ON u.id=b.peer WHERE b.owner=? ORDER BY u.name COLLATE NOCASE,u.id""",
                (user,),
            )
        ]
        return {
            "self": {"id": user, "name": name},
            "friends": friends,
            "incoming": incoming,
            "outgoing": outgoing,
            "blocked": blocked,
        }

    def presence(self, db, user, obj, now):
        flag = obj.get("online")
        share = obj.get("shareServer", False)
        if not isinstance(flag, bool) or not isinstance(share, bool):
            raise Error(400, "invalid_presence")
        addr = (
            valid_server(obj["server"])
            if flag and share and obj.get("server")
            else None
        )
        db.execute(
            "UPDATE users SET seen=?,server=? WHERE id=?",
            (now if flag else 0, addr, user),
        )

    def chat(self, db, user, peer, after, now):
        if not isinstance(peer, str) or not ID.fullmatch(peer) or peer == user:
            raise Error(400, "invalid_peer")
        if isinstance(after, str) and re.fullmatch("[0-9]{1,16}", after):
            after = int(after)
        if type(after) is not int or not (0 <= after <= 9007199254740991):
            raise Error(400, "invalid_cursor")
        a, b = sorted((user, peer))
        if not db.execute("SELECT 1 FROM edges WHERE a=? AND b=? AND accepted=1", (a, b)).fetchone():
            raise Error(403, "not_friends")
        rows = db.execute("""SELECT id,sender,text,ts FROM messages WHERE a=? AND b=? AND id>?
                             AND ts>=? ORDER BY id LIMIT 100""", (a, b, after, now-MAX_AGE))
        return [{"id": mid, "from": sender, "to": b if sender == a else a, "text": text, "ts": ts}
                for mid,sender,text,ts in rows]

    def action(self, verb, path, q, obj, auth, ip):
        now = int(time.time())
        with contextlib.closing(self.connect()) as db, db:
            # Serialize endpoint mutations, including friend authorization and DM insertion.
            if verb != "GET":
                db.execute("BEGIN IMMEDIATE")
            else:
                db.execute("BEGIN")
            if path == "/v1/register" and verb == "POST":
                self.rates.take(("reg", self.rates.ipkey(ip)), 20, 600)
                self.rates.take(("reg_total",), 120, 600)
                name = valid_name(obj.get("name"))
                if (
                    db.execute("SELECT count(*) FROM users").fetchone()[0]
                    >= self.max_users
                ):
                    raise Error(503, "capacity")
                token = secrets.token_urlsafe(32)
                h = hashlib.sha256(token.encode()).digest()
                for _ in range(4):
                    user = secrets.token_hex(6)
                    if not db.execute(
                        "SELECT 1 FROM users WHERE id=?", (user,)
                    ).fetchone():
                        break
                else:
                    raise Error(503, "busy")
                db.execute(
                    "INSERT INTO users(id,name,token_hash) VALUES (?,?,?)",
                    (user, name, h),
                )
                return 201, {"id": user, "name": name, "token": token}
            match = BEARER.fullmatch(auth)
            if not match:
                raise Error(401, "unauthorized")
            row = db.execute(
                "SELECT id,name FROM users WHERE token_hash=?",
                (hashlib.sha256(match.group(1).encode()).digest(),),
            ).fetchone()
            if not row:
                raise Error(401, "unauthorized")
            user, name = row
            self.rates.take(("api", user), 150, 60)
            if path == "/v1/state" and verb == "GET":
                return 200, self.state(db, user, name, now)
            if path in ("/v1/presence", "/v1/sync") and verb == "POST":
                self.presence(db, user, obj, now)
                if path == "/v1/presence":
                    return 200, {"ok": True}
                out = self.state(db, user, name, now)
                messages, failure = [], None
                if obj.get("peer") is not None:
                    try:
                        after = obj.get("after", 0)
                        if type(after) is not int:
                            raise Error(400, "invalid_cursor")
                        messages = self.chat(db, user, obj["peer"], after, now)
                    except Error as exc:
                        failure = exc.code
                return 200, {**out, "messages": messages, "messagesError": failure}
            if path == "/v1/account/name" and verb == "POST":
                self.rates.take(("rename", user), 6, 60)
                next_name = valid_name(obj.get("name"))
                if next_name != name:
                    db.execute("UPDATE users SET name=? WHERE id=?", (next_name, user))
                return 200, {"ok": True}
            if path == "/v1/account/delete" and verb == "POST":
                if obj.get("confirm") != "DELETE":
                    raise Error(400, "confirmation_required")
                db.execute("DELETE FROM users WHERE id=?", (user,))
                return 200, {"ok": True}
            actions = {
                "/v1/request",
                "/v1/accept",
                "/v1/remove",
                "/v1/block",
                "/v1/unblock",
                "/v1/messages",
            }
            if path not in actions or (verb == "GET" and path != "/v1/messages"):
                raise Error(404, "not_found")
            if path == "/v1/request":
                # Charge failed lookups the same invite rate budget as successful ones.
                self.rates.take(("invite", user), 12, 60)
                if ("name" in obj) == ("id" in obj):
                    raise Error(400, "invalid_peer")
                if "name" in obj:
                    requested = valid_name(obj.get("name"))
                    matches = db.execute(
                        "SELECT id FROM users WHERE name=? COLLATE NOCASE LIMIT 2",
                        (requested,),
                    ).fetchall()
                    if not matches:
                        raise Error(404, "not_found")
                    if len(matches) != 1:
                        raise Error(409, "ambiguous_name")
                    peer = matches[0]["id"]
                else:
                    peer = obj.get("id")
            else:
                peer = q.get("peer", [None])[0] if verb == "GET" else obj.get("id")
            if not isinstance(peer, str) or not ID.fullmatch(peer) or peer == user:
                raise Error(400, "invalid_peer")
            a, b = sorted((user, peer))
            if path == "/v1/messages":
                if not db.execute(
                    "SELECT 1 FROM edges WHERE a=? AND b=? AND accepted=1", (a, b)
                ).fetchone():
                    raise Error(403, "not_friends")

                def as_msg(mid, sender, text, ts):
                    return {
                        "id": mid,
                        "from": sender,
                        "to": b if sender == a else a,
                        "text": text,
                        "ts": ts,
                    }

                if verb == "GET":
                    return 200, {"messages": self.chat(db, user, peer, q.get("after", ["0"])[0], now)}
                text = valid_message(obj.get("text"))
                self.rates.take(("dm", user), 30, 60)
                mid = db.execute(
                    "INSERT INTO messages(a,b,sender,text,ts) VALUES(?,?,?,?,?)",
                    (a, b, user, text, now),
                ).lastrowid
                db.execute(
                    """DELETE FROM messages WHERE a=? AND b=? AND id<=
                    (SELECT id FROM messages WHERE a=? AND b=? ORDER BY id DESC LIMIT 1 OFFSET ?)""",
                    (a, b, a, b, MAX_MESSAGES),
                )
                # Trim across conversations too. Amortized scan; hard ceiling 20,063 rows.
                if mid % 64 == 0:
                    db.execute(
                        """DELETE FROM messages WHERE id<=
                        (SELECT id FROM messages ORDER BY id DESC LIMIT 1 OFFSET ?)""",
                        (GLOBAL_MESSAGE_LIMIT,),
                    )
                return 201, {"message": as_msg(mid, user, text, now)}
            if not db.execute("SELECT 1 FROM users WHERE id=?", (peer,)).fetchone():
                raise Error(404, "not_found")
            if path == "/v1/remove":
                db.execute("DELETE FROM edges WHERE a=? AND b=?", (a, b))
            elif path == "/v1/unblock":
                db.execute("DELETE FROM blocks WHERE owner=? AND peer=?", (user, peer))
            elif path == "/v1/block":
                if not db.execute(
                    "SELECT 1 FROM blocks WHERE owner=? AND peer=?", (user, peer)
                ).fetchone():
                    if (
                        db.execute(
                            "SELECT count(*) FROM blocks WHERE owner=?", (user,)
                        ).fetchone()[0]
                        >= MAX_NAMES
                    ):
                        raise Error(409, "limit_reached")
                    db.execute("INSERT INTO blocks VALUES(?,?)", (user, peer))
                db.execute("DELETE FROM edges WHERE a=? AND b=?", (a, b))
            else:
                if db.execute(
                    "SELECT 1 FROM blocks WHERE (owner=? AND peer=?) OR (owner=? AND peer=?)",
                    (user, peer, peer, user),
                ).fetchone():
                    raise Error(404, "not_found")
                edge = db.execute(
                    "SELECT requester,accepted FROM edges WHERE a=? AND b=?", (a, b)
                ).fetchone()
                if path == "/v1/request":
                    if edge and edge["accepted"]:
                        raise Error(409, "already_friends")
                    if edge and edge["requester"] != user:
                        raise Error(409, "incoming_request")
                    if not edge:
                        if (
                            self.count_owned_edges(db, user) >= MAX_NAMES
                            or self.count_incoming(db, peer) >= MAX_INCOMING_PENDING
                        ):
                            raise Error(409, "limit_reached")
                        db.execute("INSERT INTO edges VALUES(?,?,?,0)", (a, b, user))
                else:
                    if not edge or edge["requester"] != peer or edge["accepted"]:
                        raise Error(409, "no_request")
                    # The sender's existing outgoing request already reserved its owned slot.
                    if (
                        self.count_owned_edges(db, user) >= MAX_NAMES
                        or self.count_owned_edges(db, peer) > MAX_NAMES
                    ):
                        raise Error(409, "limit_reached")
                    db.execute("UPDATE edges SET accepted=1 WHERE a=? AND b=?", (a, b))
            return 200, {"ok": True}


class Handler(BaseHTTPRequestHandler):
    server_version = "ChromaSocial/1"
    sys_version = ""

    def log_message(self, *args):
        pass  # Never log URLs, addresses, submitted messages or credentials.

    def response(self, status, obj):
        data = response_bytes(obj)
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Connection", "close")
        if status == 429:
            self.send_header("Retry-After", "60")
        self.end_headers()
        self.wfile.write(data)
        self.close_connection = True

    def handle_api(self):
        try:
            target = urlsplit(self.path)
            if (
                len(self.path) > 512
                or target.scheme
                or target.netloc
                or target.fragment
            ):
                raise Error(400, "invalid_target")
            q = parse_qs(target.query, max_num_fields=4, keep_blank_values=True)
            if any(len(v) != 1 for v in q.values()) or set(q) - {"peer", "after"}:
                raise Error(400, "invalid_query")
            obj = {}
            if self.command == "POST":
                if self.headers.get_content_type() != "application/json":
                    raise Error(415, "json_required")
                lengths = self.headers.get_all("Content-Length") or []
                if (
                    len(lengths) != 1
                    or not re.fullmatch("[0-9]{1,9}", lengths[0])
                    or self.headers.get("Transfer-Encoding")
                ):
                    raise Error(400, "invalid_length")
                n = int(lengths[0])
                if not 0 < n <= MAX_BODY:
                    raise Error(413, "invalid_size")
                body = self.rfile.read(n)
                if len(body) != n:
                    raise Error(400, "invalid_body")
                obj = json.loads(body.decode("utf-8"))
                if not isinstance(obj, dict):
                    raise Error(400, "invalid_json")
            if self.command == "GET" and target.path == "/healthz":
                result = 200, {"ok": True, "version": 1}
            else:
                result = self.server.store.action(
                    self.command,
                    target.path,
                    q,
                    obj,
                    self.headers.get("Authorization", ""),
                    self.client_address[0],
                )
        except Error as e:
            result = e.status, {"error": e.code}
        except (ValueError, UnicodeError, RecursionError):
            result = 400, {"error": "invalid_json"}
        except TimeoutError:
            result = 408, {"error": "timeout"}
        except sqlite3.Error:
            result = 503, {"error": "store_unavailable"}
        try:
            self.response(*result)
        except (BrokenPipeError, ConnectionResetError, TimeoutError):
            pass

    do_GET = do_POST = handle_api


class Server(ThreadingHTTPServer):
    daemon_threads = True
    request_queue_size = 32

    def __init__(self, address, store):
        self.store = store
        self.slots = threading.BoundedSemaphore(32)
        self.next_cleanup = 0.0
        super().__init__(address, Handler)

    def process_request(self, request, client_address):
        request.settimeout(8)
        if not self.slots.acquire(False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request, client_address)
        except BaseException:
            self.slots.release()
            raise

    def process_request_thread(self, request, client_address):
        try:
            super().process_request_thread(request, client_address)
        finally:
            self.slots.release()

    def handle_error(self, request, client_address):
        pass  # Do not render IP + exception or request data into shared service logs.

    def service_actions(self):
        if time.monotonic() < self.next_cleanup:
            return
        self.next_cleanup = time.monotonic() + 60
        try:
            with contextlib.closing(self.store.connect()) as db, db:
                self.store.cleanup(db)
        except sqlite3.Error:
            pass


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--host", choices=("127.0.0.1", "localhost"), default="127.0.0.1")
    p.add_argument("--port", type=int, default=8765)
    p.add_argument("--db", type=Path, default=Path("data/chroma-social.sqlite3"))
    p.add_argument("--ttl", type=int, default=75)
    p.add_argument("--max-users", type=int, default=2000)
    args = p.parse_args()
    if not (
        1 <= args.ttl <= 600
        and 1 <= args.max_users <= 100000
        and 0 <= args.port <= 65535
    ):
        p.error("invalid ttl, max-users or port")
    os.umask(0o077)
    args.db.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    store = Store(args.db, args.ttl, args.max_users)
    with Server((args.host, args.port), store) as server:
        print("Chroma Social v1 ready on port " + str(server.server_port), flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()
