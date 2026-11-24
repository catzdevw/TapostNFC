#!/usr/bin/env python3
"""TAPOST-006: crawler proof against existing real DB profiles from TAPOST-003.
Reuses existing fixtures: no new accounts and no rate-limit exceptions.
"""
import json
from urllib import request,error
from smoke_phase1 import expect

BASE="http://127.0.0.1:8080"
def html(path):
    req=request.Request(BASE+path,headers={"Accept":"text/html","User-Agent":"TAPOST-Crawler-CI/1.0"})
    try:
        with request.urlopen(req,timeout=15) as r:
            return r.status,r.headers,r.read().decode("utf-8")
    except error.HTTPError as e:
        return e.code,e.headers,e.read().decode("utf-8")
def main():
    with open("/tmp/tapost-share-profiles.json",encoding="utf-8") as f:
        fixture=json.load(f)
    slug=fixture["published"]
    draft=fixture["draft"]
    status,headers,body=html("/p/"+draft)
    expect(status,404,"draft profile crawler neutral 404")
    assert "noindex" in headers.get("X-Robots-Tag","")
    assert "Blair Business" not in body
    status,headers,body=html("/p/"+slug)
    expect(status,200,"published no-JavaScript HTML")
    assert headers.get_content_type()=="text/html"
    assert 'property="og:title"' in body and 'property="og:description"' in body
    assert '<meta name="twitter:card"' in body and '<link rel="canonical"' in body
    assert "Alex New" in body and "Building products." in body
    assert "Hidden private location" not in body
    assert "https://example.org/private" not in body
    assert "+639171234567" not in body
    assert '<script' not in body
    assert "/api/v1/profiles/"+slug+"/vcard" in body
    assert headers.get("Cache-Control","").startswith("no-store")
    assert headers.get("X-Request-ID")
    status,headers,body=html("/p/missing-profile-ci")
    expect(status,404,"unknown profile neutral noindex")
    assert "noindex" in headers.get("X-Robots-Tag","") and "Alex New" not in body
    with open("/tmp/tapost-share-slug.txt","w",encoding="utf-8") as f:f.write(slug)
    print("PASS TAPOST-006: no-JS crawler OG/metadata, private-field filtering, draft and unknown 404")
if __name__=="__main__":main()
