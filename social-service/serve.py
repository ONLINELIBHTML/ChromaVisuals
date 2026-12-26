#!/usr/bin/env python3
"""Single-process deployment entry point. Put Caddy TLS in front of this loopback listener."""

import argparse
import contextlib
import json
import os
import sqlite3
import threading
from http import HTTPStatus
from pathlib import Path
from urllib.parse import parse_qs

from server import MAX_BODY, Error, Store, response_bytes


def application(store):
    def app(env, start_response):
        try:
            method, path = env["REQUEST_METHOD"], env["PATH_INFO"]
            if method not in ("POST", "GET"):
                raise Error(405, "method_not_allowed")
            query = env.get("QUERY_STRING", "")
            if len(path) + len(query) > 512:
                raise Error(400, "invalid_target")
            q = parse_qs(query, max_num_fields=4, keep_blank_values=True)
            if any(len(v) != 1 for v in q.values()) or set(q) - {"peer", "after"}:
                raise Error(400, "invalid_query")
            obj = {}
            if method == "POST":
                if (
                    env.get("CONTENT_TYPE", "").split(";", 1)[0].strip().lower()
                    != "application/json"
                ):
                    raise Error(415, "json_required")
                length = env.get("CONTENT_LENGTH", "")
                if not length.isascii() or not length.isdigit() or len(length) > 9:
                    raise Error(400, "invalid_length")
                n = int(length)
                if not 0 < n <= MAX_BODY:
                    raise Error(413, "invalid_size")
                body = env["wsgi.input"].read(n)
                if len(body) != n:
                    raise Error(400, "invalid_body")
                obj = json.loads(body.decode("utf-8"))
                if not isinstance(obj, dict):
                    raise Error(400, "invalid_json")
            if method == "GET" and path == "/healthz":
                status, result = 200, {"ok": True, "version": 1}
            else:
                status, result = store.action(
                    method,
                    path,
                    q,
                    obj,
                    env.get("HTTP_AUTHORIZATION", ""),
                    env.get("REMOTE_ADDR", ""),
                )
        except Error as exc:
            status, result = exc.status, {"error": exc.code}
        except (ValueError, UnicodeError, RecursionError):
            status, result = 400, {"error": "invalid_json"}
        except sqlite3.Error:
            status, result = 503, {"error": "store_unavailable"}
        data = response_bytes(result)
        headers = [
            ("Content-Type", "application/json; charset=utf-8"),
            ("Content-Length", str(len(data))),
            ("Cache-Control", "no-store"),
            ("X-Content-Type-Options", "nosniff"),
        ]
        if status == 429:
            headers.append(("Retry-After", "60"))
        start_response(f"{status} {HTTPStatus(status).phrase}", headers)
        return [data]

    return app


def main():
    from waitress import serve

    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--db", type=Path, default=Path("data/chroma-social.sqlite3"))
    p.add_argument("--host", choices=("127.0.0.1", "localhost"), default="127.0.0.1")
    p.add_argument("--port", type=int, default=8765)
    p.add_argument("--ttl", type=int, default=75)
    p.add_argument("--max-users", type=int, default=2000)
    args = p.parse_args()
    if not (
        1 <= args.port <= 65535
        and 1 <= args.ttl <= 600
        and 1 <= args.max_users <= 100000
    ):
        p.error("invalid port, ttl or max-users")
    os.umask(0o077)
    args.db.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    store = Store(args.db, args.ttl, args.max_users)
    stop = threading.Event()

    def maintain():
        while not stop.wait(60):
            try:
                with contextlib.closing(store.connect()) as db, db:
                    store.cleanup(db)
            except sqlite3.Error:
                pass

    t = threading.Thread(target=maintain, daemon=True)
    t.start()
    try:
        serve(
            application(store),
            host=args.host,
            port=args.port,
            threads=8,
            max_request_header_size=8192,
            max_request_body_size=MAX_BODY,
            connection_limit=128,
            channel_timeout=30,
            clear_untrusted_proxy_headers=True,
            expose_tracebacks=False,
            ident="Chroma Social",
        )
    finally:
        stop.set()
        t.join(2)


if __name__ == "__main__":
    main()
