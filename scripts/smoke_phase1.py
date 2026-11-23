#!/usr/bin/env python3
"""TAPOST Phase 1 black-box smoke: real HTTP, PostgreSQL, SMTP capture, cookies and CSRF."""
import http.cookiejar
import json
import os
import re
import base64
import time
import uuid
from urllib import request, error

API = "http://127.0.0.1:5173/api/v1"
MAILPIT = "http://127.0.0.1:8025/api/v1"
EMAIL = "phase1-" + uuid.uuid4().hex[:12] + "@example.invalid"
OLD = "Phase1InitialPassword!2026"
NEW = "Phase1ChangedPassword!2026"
ADMIN_EMAIL = os.environ.get("TAPOST_ADMIN_PROVISION_EMAIL", "ci-admin@tapost.invalid")
ADMIN_PASSWORD = os.environ.get("TAPOST_ADMIN_PROVISION_PASSWORD")

class Client:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.opener = request.build_opener(request.HTTPCookieProcessor(self.jar))

    def call(self, path, payload=None, method=None, key=None, csrf=True):
        verb = method or ("POST" if payload is not None else "GET")
        headers = {"Accept": "application/json"}
        data = None if payload is None else json.dumps(payload).encode()
        if payload is not None:
            headers["Content-Type"] = "application/json"
        if key:
            headers["Idempotency-Key"] = key
        if verb in ("POST", "PATCH", "DELETE") and csrf:
            status, csrf_data = self.call("/auth/csrf")
            expect(status, 200, "csrf")
            headers[csrf_data["headerName"]] = csrf_data["token"]
        req = request.Request(API + path, data=data, method=verb, headers=headers)
        try:
            with self.opener.open(req, timeout=12) as response:
                raw = response.read()
                return response.status, json.loads(raw) if raw else {}
        except error.HTTPError as ex:
            body = ex.read()
            try:
                decoded = json.loads(body)
            except Exception:
                decoded = {"error": body[:500].decode(errors="replace")}
            return ex.code, decoded

    def binary(self, path):
        req = request.Request(API + path, method="GET")
        try:
            with self.opener.open(req, timeout=15) as response:
                return response.status, response.headers.get_content_type(), response.read()
        except error.HTTPError as ex:
            return ex.code, ex.headers.get_content_type(), ex.read()

    def multipart(self, path, fields, filename, file_bytes, key):
        status, csrf_data = self.call("/auth/csrf")
        expect(status, 200, "csrf multipart")
        boundary = "----tapost-ci-" + uuid.uuid4().hex
        parts = [
            ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"order\"\r\n"
             "Content-Type: application/json\r\n\r\n").encode(),
            json.dumps(fields).encode(), b"\r\n",
            ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"artwork\"; "
             "filename=\"" + filename + "\"\r\nContent-Type: image/png\r\n\r\n").encode(),
            file_bytes, ("\r\n--" + boundary + "--\r\n").encode(),
        ]
        req = request.Request(API + path, data=b"".join(parts), method="POST", headers={
            "Content-Type": "multipart/form-data; boundary=" + boundary,
            "Idempotency-Key": key,
            csrf_data["headerName"]: csrf_data["token"],
            "Accept": "application/json",
        })
        try:
            with self.opener.open(req, timeout=25) as response:
                return response.status, json.loads(response.read())
        except error.HTTPError as ex:
            return ex.code, json.loads(ex.read())

def expect(actual, expected, context):
    if actual != expected:
        raise AssertionError(f"{context}: expected HTTP {expected}, got {actual}")

def message_token(email, subject_piece, path):
    for _ in range(25):
        try:
            with request.urlopen(MAILPIT + "/messages", timeout=5) as response:
                rows = json.load(response).get("messages", [])
            for summary in rows:
                to_addresses = str(summary.get("To", summary.get("to", ""))).lower()
                subject = str(summary.get("Subject", summary.get("subject", "")))
                if email.lower() not in to_addresses or subject_piece.lower() not in subject.lower():
                    continue
                identifier = summary.get("ID", summary.get("id"))
                with request.urlopen(MAILPIT + "/message/" + identifier, timeout=5) as response:
                    message = json.load(response)
                body = str(message.get("Text", message.get("text", "")))
                found = re.search(re.escape(path) + r"\?token=([A-Za-z0-9_-]+)", body)
                if found:
                    return found.group(1)
        except (error.URLError, ValueError):
            pass
        time.sleep(1)
    raise AssertionError("Mailpit did not capture expected " + subject_piece + " email")

def main():
    browser = Client()
    status, out = browser.call("/auth/me")
    if status not in (401, 403):
        raise AssertionError(f"Anonymous /auth/me must fail, got {status}: {out}")

    status, _ = browser.call("/auth/register", {
        "displayName": "Test Customer", "email": EMAIL, "password": OLD, "acceptsTerms": True,
        "role": "ADMIN",
    }, csrf=False)
    expect(status, 403, "CSRF rejection")

    register = {"displayName": "Test Customer", "email": EMAIL, "password": OLD,
                "acceptsTerms": True, "role": "ADMIN"}
    status, body = browser.call("/auth/register", register)
    expect(status, 202, f"registration {body}")
    status, _ = browser.call("/auth/register", register)
    expect(status, 202, "duplicate nonenumerating registration")
    token = message_token(EMAIL, "Verify", "/verify-email")
    status, output = browser.call("/auth/verify-email", {"token": token})
    expect(status, 200, f"email verification {output}")
    status, _ = browser.call("/auth/verify-email", {"token": token})
    expect(status, 400, "verification token replay")

    # Rejected credentials still consume rate budget; a separate transaction is required
    # because the calling login service rolls back authentication failures.
    for i in range(12):
        status, _ = browser.call("/auth/login", {
            "email": "nonexistent-" + EMAIL, "password": "not-the-password", "portal": "customer"})
        expect(status, 401, f"failed login attempt {i + 1}")
    status, rate_error = browser.call("/auth/login", {
        "email": "nonexistent-" + EMAIL, "password": "not-the-password", "portal": "customer"})
    expect(status, 429, f"failed-login rate limiting {rate_error}")

    status, body = browser.call("/auth/login", {"email": EMAIL, "password": "wrong", "portal": "customer"})
    expect(status, 401, "wrong password")
    status, body = browser.call("/auth/login", {"email": EMAIL, "password": OLD, "portal": "customer"})
    expect(status, 200, f"customer login {body}")
    if body.get("role") != "CUSTOMER" or not body.get("emailVerified"):
        raise AssertionError("Registration must yield verified CUSTOMER role")
    status, body = browser.call("/auth/me")
    expect(status, 200, f"authenticated session {body}")
    status, _ = browser.call("/admin/orders")
    expect(status, 403, "CUSTOMER cannot access admin")
    status, body = browser.call("/auth/login", {"email": EMAIL, "password": OLD, "portal": "admin"})
    expect(status, 403, "CUSTOMER cannot log into admin portal")

    order = {
        "customerName": "Test Customer", "email": EMAIL, "contactNumber": "09171234567",
        "productCode": "TAPOST_STANDARD", "quantity": 2,
        "customizationPreferences": "Black card with minimal logo",
        "businessName": "Example Test Studio",
        "deliveryDetails": "Bohol, Philippines",
        "additionalMessage": "CI test inquiry", "privacyAccepted": True,
    }
    key = str(uuid.uuid4())
    status, receipt = browser.call("/orders", order, key=key)
    expect(status, 201, f"order creation {receipt}")
    if receipt.get("fulfillmentStatus") != "PENDING_REVIEW" or receipt.get("paymentStatus") != "UNPAID":
        raise AssertionError("Order must be initially pending review and unpaid")
    status, same = browser.call("/orders", order, key=key)
    expect(status, 201, "idempotent order replay")
    if receipt.get("reference") != same.get("reference"):
        raise AssertionError("Idempotent requests generated duplicate orders")
    different = {**order, "quantity": 3}
    status, _ = browser.call("/orders", different, key=key)
    expect(status, 409, "idempotency key conflict")

    artwork_reference = None
    if os.environ.get("TEST_ARTWORK") == "true":
        # Validated against Java 21 ImageIO: 1x1 RGBA PNG with correct CRCs.
        image = base64.b64decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGNgYGD4DwABBAEAX+XDSwAAAABJRU5ErkJggg==")
        status, uploaded = browser.multipart("/orders", order, "sample.png", image, str(uuid.uuid4()))
        expect(status, 201, f"private artwork upload {uploaded}")
        artwork_reference = uploaded["reference"]
        status, rejected = browser.multipart(
            "/orders", order, "broken.png", base64.b64decode("iVBORw0KGgo="), str(uuid.uuid4()))
        expect(status, 422, f"corrupted artwork rejected {rejected}")

    # Password reset revokes the currently signed-in JDBC session.
    status, _ = browser.call("/auth/password/forgot", {"email": EMAIL})
    expect(status, 200, "forgot password")
    reset_token = message_token(EMAIL, "Reset", "/reset-password")
    separate = Client()
    status, result = separate.call("/auth/password/reset", {"token": reset_token, "newPassword": NEW})
    expect(status, 200, f"password reset {result}")
    status, _ = browser.call("/auth/me")
    if status not in (401,403):
        raise AssertionError("Old session survived password reset")
    status, _ = separate.call("/auth/password/reset", {"token": reset_token, "newPassword": NEW})
    expect(status, 400, "password reset token replay")
    status, _ = browser.call("/auth/login", {"email": EMAIL, "password": OLD})
    expect(status, 401, "old password must fail")
    status, _ = browser.call("/auth/login", {"email": EMAIL, "password": NEW})
    expect(status, 200, "new password works")
    status, _ = browser.call("/auth/logout", {})
    expect(status, 200, "logout")
    status, _ = browser.call("/auth/me")
    if status not in (401,403):
        raise AssertionError("Old session remained usable after logout")

    if ADMIN_PASSWORD:
        admin = Client()
        status, result = admin.call("/auth/login", {"email": ADMIN_EMAIL,
            "password": ADMIN_PASSWORD, "portal": "admin"})
        expect(status, 200, f"admin login {result}")
        if result.get("role") != "ADMIN":
            raise AssertionError("Admin provisioning did not assign ADMIN role")
        status, incoming = admin.call("/admin/orders?page=0&size=20")
        expect(status, 200, f"admin order list {incoming}")
        found = [o for o in incoming.get("content", []) if o.get("reference") == receipt["reference"]]
        if len(found) != 1:
            raise AssertionError("Submitted order not visible in administrator list")
        if found[0].get("hasArtwork") is not False:
            raise AssertionError("Order without artwork was incorrectly flagged")
        if artwork_reference:
            matched = [o for o in incoming.get("content", []) if o.get("reference") == artwork_reference]
            if len(matched) != 1 or not matched[0].get("hasArtwork") or not matched[0].get("id"):
                raise AssertionError("Uploaded artwork is missing from the admin order row")
            artwork_url = "/admin/orders/" + matched[0]["id"] + "/artwork"
            status, mime, data = admin.binary(artwork_url)
            expect(status, 200, "authorized artwork retrieval")
            if mime != "image/png" or not data.startswith(base64.b64decode("iVBORw0KGgo=")):
                raise AssertionError("Admin artwork must be sanitized PNG")
            status, _, _ = Client().binary(artwork_url)
            expect(status, 403, "anonymous artwork retrieval must be forbidden")


    print("PASS: CSRF, registration, duplicate safety, email verification/replay, auth/roles,")
    print("      real PostgreSQL order, idempotency/conflict, session reset, logout, SMTP capture")
    if os.environ.get("TEST_ARTWORK") == "true":
        print("      and private S3 artwork upload")

if __name__ == "__main__":
    main()
