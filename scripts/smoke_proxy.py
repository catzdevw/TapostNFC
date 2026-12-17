#!/usr/bin/env python3
"""CI-only HTTPS gateway regression using a self-signed certificate. Not domain/TLS approval."""
import ssl
import json
from urllib import request,error
CTX=ssl._create_unverified_context() # This is deliberately ONLY for ephemeral self-signed CI TLS.
BASE="https://localhost"
def fetch(path,accept="*/*"):
    req=request.Request(BASE+path,headers={"Accept":accept,"User-Agent":"TAPOST-Crawler-CI/1.0"})
    try:
        with request.urlopen(req,context=CTX,timeout=15) as r:
            return r.status,r.headers,r.read().decode("utf-8",errors="replace")
    except error.HTTPError as e:
        return e.code,e.headers,e.read().decode("utf-8",errors="replace")
def main():
    with open("/tmp/tapost-share-slug.txt",encoding="utf-8") as f:slug=f.read().strip()
    status,headers,ping=fetch("/api/v1/system/ping")
    assert status==200 and json.loads(ping)["service"]=="tapost-backend"
    assert headers.get("X-Request-ID")
    status,headers,page=fetch("/p/"+slug,"text/html")
    assert status==200 and 'og:title' in page and 'Alex New' in page
    assert "Hidden private location" not in page
    status,headers,page=fetch("/p/nonexistent-share-ci")
    assert status==404 and "noindex" in headers.get("X-Robots-Tag","")
    status,headers,page=fetch("/t/not-a-real-card")
    assert status==404 and "This card is unavailable" in page
    status,headers,page=fetch("/dashboard")
    assert status==200 and "StraightUp" in page # Browser app SPA fallback still works.
    status,headers,css=fetch("/public-profile.css")
    assert status==200 and ".share-shell" in css
    status,headers,missing=fetch("/api/v1/profiles/missing-profile-proxy")
    assert status==404
    assert json.loads(missing).get("requestId")==headers.get("X-Request-ID")
    status,headers,page=fetch("/api/v1/admin/orders")
    assert status in (401,403),status
    # Incorrect host header is not accepted even with a valid TLS transport.
    bad=request.Request(BASE+"/api/v1/system/ping",headers={"Host":"attacker.example.org"})
    try:
        with request.urlopen(bad,context=CTX,timeout=15) as response:
            raise AssertionError("Unapproved Host accepted: "+str(response.status))
    except error.HTTPError as ex:
        assert ex.code==421,ex.code
    print("PASS TAPOST-006: real Nginx TLS gateway /api /t /p, SPA fallback, private denial, CSS")
if __name__=="__main__":main()
