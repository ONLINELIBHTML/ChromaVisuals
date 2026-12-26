"""Run: python3 -m unittest discover -s social-service -v (no credentials/network)."""

import contextlib
import importlib.util
import json
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.request
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "chroma_social_server", Path(__file__).with_name("server.py")
)
api = importlib.util.module_from_spec(spec)
spec.loader.exec_module(api)


class ServiceTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = Path(self.tmp.name) / "fake.sqlite3"
        self.store = api.Store(self.path, ttl=75)
        self.server = api.Server(("127.0.0.1", 0), self.store)
        self.t = threading.Thread(
            target=self.server.serve_forever,
            kwargs={"poll_interval": 0.02},
            daemon=True,
        )
        self.t.start()
        self.drive = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.t.join(2)
        self.tmp.cleanup()

    def call(self, path, data=None, tok=None, status=200):
        headers = {"Content-Type": "application/json"}
        if tok:
            headers["Authorization"] = "Bearer " + tok
        req = urllib.request.Request(
            f"http://127.0.0.1:{self.server.server_port}{path}",
            data=json.dumps(data).encode() if data is not None else None,
            headers=headers,
        )
        try:
            resp = self.drive.open(req, timeout=5)
        except urllib.error.HTTPError as e:
            resp = e
        with resp:
            self.assertEqual(resp.status, status)
            self.assertEqual(resp.headers["Cache-Control"], "no-store")
            return json.load(resp)

    def reg(self, name):
        return self.call("/v1/register", {"name": name}, status=201)

    def connect_pair(self):
        a, b = self.reg("Alice"), self.reg("Bob")
        self.call("/v1/request", {"id": b["id"]}, a["token"])
        self.call("/v1/accept", {"id": a["id"]}, b["token"])
        return a, b

    def state(self, account):
        return self.call("/v1/state", tok=account["token"])

    def test_identity_registration_and_auth(self):
        a, b = self.reg("Twin"), self.reg("Twin")
        self.assertNotEqual(a["id"], b["id"])
        self.assertNotEqual(a["token"], b["token"])
        self.call("/v1/state?after=1", status=401)
        self.call("/v1/register", {"name": "bad.name"}, status=400)
        self.assertEqual(self.state(a)["self"], {"name": "Twin", "id": a["id"]})
        with contextlib.closing(self.store.connect()) as db:
            h = db.execute(
                "SELECT token_hash FROM users WHERE id=?", (a["id"],)
            ).fetchone()[0]
            self.assertEqual(len(h), 32)
            self.assertNotEqual(h, a["token"].encode())

    def test_invites_crossed_cancel_and_accept(self):
        a, b, c = self.reg("Alice"), self.reg("Bob"), self.reg("Cara")
        self.call("/v1/request", {"id": b["id"]}, a["token"])
        self.call("/v1/request", {"id": a["id"]}, b["token"], 409)
        self.call("/v1/accept", {"id": b["id"]}, a["token"], 409)
        self.assertFalse(self.state(a)["friends"])
        self.assertEqual(self.state(b)["incoming"], [{"id": a["id"], "name": "Alice"}])
        self.assertFalse(self.state(c)["incoming"])
        self.call("/v1/remove", {"id": a["id"]}, b["token"])
        self.assertFalse(self.state(a)["outgoing"])

    def test_visibility_ttl_and_immediate_explicit_offline(self):
        a, b = self.connect_pair()
        c = self.reg("Cara")
        for name in ("red.example.org:25565", "blue.example.org"):
            self.call(
                "/v1/presence",
                {"online": True, "shareServer": True, "server": name},
                a["token"],
            )
            self.assertEqual(self.state(b)["friends"][0]["server"], name)
            self.assertFalse(self.state(c)["friends"])
        self.call(
            "/v1/presence",
            {"online": True, "shareServer": False, "server": "192.168.2.8"},
            a["token"],
        )
        self.assertIsNone(self.state(b)["friends"][0]["server"])
        with contextlib.closing(self.store.connect()) as db, db:
            db.execute(
                "UPDATE users SET server=?,seen=? WHERE id=?",
                ("red.example.org", int(time.time()) - 76, a["id"]),
            )
        peer = self.state(b)["friends"][0]
        self.assertFalse(peer["online"])
        self.assertIsNone(peer["server"])
        self.call(
            "/v1/presence",
            {"online": True, "shareServer": True, "server": "127.0.0.1:25565"},
            a["token"],
            400,
        )
        self.call("/v1/presence", {"online": False}, a["token"])
        self.assertFalse(self.state(b)["friends"][0]["online"])

    def test_private_messages_cursor_remove_block(self):
        a, b = self.connect_pair()
        c = self.reg("Cara")
        self.call("/v1/messages", {"id": a["id"], "text": "hi"}, c["token"], 403)
        m = self.call(
            "/v1/messages", {"id": b["id"], "text": "Привет 👋"}, a["token"], 201
        )["message"]
        self.assertEqual((m["from"], m["to"]), (a["id"], b["id"]))
        self.assertEqual(
            self.call("/v1/messages?peer=" + a["id"], tok=b["token"])["messages"], [m]
        )
        self.assertFalse(
            self.call(
                "/v1/messages?peer=" + a["id"] + "&after=" + str(m["id"]),
                tok=b["token"],
            )["messages"]
        )
        self.call("/v1/messages?peer=" + b["id"], tok=c["token"], status=403)
        self.call("/v1/remove", {"id": a["id"]}, b["token"])
        self.call("/v1/messages?peer=" + a["id"], tok=b["token"], status=403)
        self.call("/v1/request", {"id": a["id"]}, b["token"])
        self.call("/v1/accept", {"id": b["id"]}, a["token"])
        self.assertFalse(
            self.call("/v1/messages?peer=" + a["id"], tok=b["token"])["messages"]
        )
        self.call("/v1/block", {"id": b["id"]}, a["token"])
        self.call("/v1/request", {"id": a["id"]}, b["token"], 404)
        self.assertFalse(self.state(b)["friends"])
        self.assertEqual(self.state(a)["blocked"][0]["id"], b["id"])
        self.call("/v1/unblock", {"id": b["id"]}, a["token"])
        self.assertFalse(self.state(a)["blocked"])

    def test_unicode_message_page_fits_client_limit(self):
        a, b = self.connect_pair()
        # A full 100-item retained page of supplementary code points must fit client transport.
        pair = sorted((a["id"], b["id"]))
        text = "🚀" * 500
        with contextlib.closing(self.store.connect()) as db, db:
            db.executemany(
                "INSERT INTO messages(a,b,sender,text,ts) VALUES(?,?,?,?,?)",
                [(pair[0], pair[1], a["id"], text, int(time.time()))] * 100,
            )
        url = f"http://127.0.0.1:{self.server.server_port}/v1/messages?peer={a['id']}"
        req = urllib.request.Request(
            url, headers={"Authorization": "Bearer " + b["token"]}
        )
        with self.drive.open(req, timeout=3) as response:
            raw = response.read()
            self.assertLessEqual(len(raw), 384 * 1024)
            self.assertEqual(len(json.loads(raw)["messages"]), 100)
        self.call("/v1/messages", {"id": a["id"], "text": "👩‍💻"}, b["token"], 201)
        self.call("/v1/messages", {"id": a["id"], "text": "x\u200ey"}, b["token"], 400)

    def test_validation_and_deletion(self):
        a, b = self.connect_pair()
        for v in ("x" * 501, " \t", "x\ny", "x\u202ey"):
            self.call("/v1/messages", {"id": b["id"], "text": v}, a["token"], 400)
        for v in (
            "localhost",
            "localhost.local",
            "192.168.5.7",
            "[::1]",
            "https://play.example.org",
            "valid.example.org:99999",
        ):
            self.call(
                "/v1/presence",
                {"online": True, "shareServer": True, "server": v},
                a["token"],
                400,
            )
        self.call("/v1/account/delete", {"confirm": "DELETE"}, a["token"])
        self.call("/v1/state", tok=a["token"], status=401)
        self.assertFalse(self.state(b)["friends"])

    def test_storage_reload_and_chat_rate(self):
        a, b = self.connect_pair()
        for i in range(30):
            self.call(
                "/v1/messages",
                {"id": b["id"], "text": "hello " + str(i)},
                a["token"],
                201,
            )
        self.call("/v1/messages", {"id": b["id"], "text": "too fast"}, a["token"], 429)
        after_restart = api.Store(self.path)
        _, state = after_restart.action(
            "GET", "/v1/state", {}, {}, "Bearer " + b["token"], "127.0.0.1"
        )
        self.assertEqual(state["friends"][0]["id"], a["id"])
        _, messages = after_restart.action(
            "GET",
            "/v1/messages",
            {"peer": [a["id"]]},
            {},
            "Bearer " + b["token"],
            "127.0.0.1",
        )
        self.assertEqual(len(messages["messages"]), 30)


if __name__ == "__main__":
    unittest.main()
