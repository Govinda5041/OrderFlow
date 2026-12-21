"""Run against a local OrderFlow demo. Uses Python's standard library only."""
import json
import os
import re
import time
import uuid
from http.cookiejar import CookieJar
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import HTTPCookieProcessor, ProxyHandler, Request, build_opener

BASE = "http://127.0.0.1:8080"
local = Path(__file__).resolve().parents[1] / ".env"
if local.exists():
    for line in local.read_text(encoding="utf-8-sig").splitlines():
        name, _, value = line.partition("=")
        if name in {"ASHA_PASSWORD", "RAVI_PASSWORD"}:
            os.environ.setdefault(name, value.strip())


class Shopper:
    def __init__(self, name):
        self.client = build_opener(ProxyHandler({}), HTTPCookieProcessor(CookieJar()))
        self.call("/api/session", 401)
        html = self.call("/login").decode()
        token = re.search(r'name="_csrf"[^>]*value="([^"]+)"', html).group(1)
        form = urlencode({"username": name, "password": os.environ[name.upper() + "_PASSWORD"],
                          "_csrf": token}).encode()
        self.call("/login", data=form)
        session = json.loads(self.call("/api/session"))
        assert session["buyer"] == name
        self.csrf = session["csrf"]
        self.call("/api/orders", 403, data=b"{}")

    def call(self, path, expected=200, data=None, headers=None):
        request = Request(BASE + path, data=data, headers=headers or {})
        try:
            response = self.client.open(request, timeout=8)
        except HTTPError as error:
            response = error
        with response:
            if response.status != expected:
                raise AssertionError(f"{path} returned {response.status}, expected {expected}")
            return response.read()

    def submit(self, items, key, decline=False, expected=202):
        headers = {"Content-Type": "application/json", "X-CSRF-TOKEN": self.csrf, "Idempotency-Key": key}
        body = json.dumps({"items": items, "simulateDecline": decline}).encode()
        result = self.call("/api/orders", expected, body, headers)
        if expected == 202:
            return json.loads(result)["id"]

    def logout(self):
        # Follow the redirect as a client without a browser's Accept header.
        html = self.call("/logout", data=urlencode({"_csrf": self.csrf}).encode())
        if b'name="password"' not in html:
            raise AssertionError("Logout did not return the login form")
        self.call("/api/session", 401)


def check_order(buyer, other, items, decline, stages):
    key = str(uuid.uuid4())
    order_id = buyer.submit(items, key, decline)
    assert buyer.submit(items, key, decline) == order_id
    buyer.submit(items, key, not decline, expected=409)
    path = "/api/orders/" + order_id
    other.call(path, 404)
    for _ in range(80):
        receipt = json.loads(buyer.call(path))
        actual = [step["stage"] for step in receipt["history"]]
        if receipt["order"]["stage"] == stages[-1]:
            assert actual == stages, actual
            print("Passed", " -> ".join(actual))
            return
        time.sleep(0.25)
    raise AssertionError(f"Expected {stages}, saw {actual}. Check stock and worker logs.")


if __name__ == "__main__":
    asha, ravi = Shopper("asha"), Shopper("ravi")
    asha.submit({"PEN": -1}, str(uuid.uuid4()), expected=400)
    check_order(asha, ravi, {"PEN": 1}, True, ["SUBMITTED", "RESERVED", "DECLINED", "CANCELLED"])
    check_order(asha, ravi, {"BAG": 9}, False, ["SUBMITTED", "SOLD_OUT"])
    check_order(asha, ravi, {"PEN": 1}, False, ["SUBMITTED", "RESERVED", "PAID"])
    asha.logout()
    ravi.logout()
    print("Passed session, CSRF, basket validation, retry, buyer isolation and logout checks.")
