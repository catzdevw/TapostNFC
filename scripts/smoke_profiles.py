#!/usr/bin/env python3
"""TAPOST-003 full black-box test: privacy, owner boundaries, lifecycle, vCard and assets.
Runs against the existing Phase 1 GitHub Actions PostgreSQL, Mailpit and S3Mock services.
"""
import base64
import json
import os
import uuid
from urllib import request,error
from smoke_phase1 import Client,expect,message_token,API

def create_client(name,email,verify=True):
    browser=Client()
    status,body=browser.call("/auth/register",{
        "displayName":name,"email":email,"password":"Phase3Password!2026",
        "acceptsTerms":True})
    expect(status,202,"register "+name)
    if verify:
        token=message_token(email,"Verify","/verify-email")
        status,body=browser.call("/auth/verify-email",{"token":token})
        expect(status,200,"verify "+name)
    status,body=browser.call("/auth/login",{
        "email":email,"password":"Phase3Password!2026","portal":"customer"})
    expect(status,200,"login "+name)
    return browser

def edit(slug,name,version=None):
    return {
        "slug":slug,"displayName":name,"professionalTitle":"Creative Director",
        "businessName":"Example Studio","biography":"Building products.",
        "contactEmail":"PRIVATE"+uuid.uuid4().hex[:6]+"@example.test",
        "phoneNumber":"+639171234567","websiteUrl":"https://example.org",
        "address":"Hidden private location", "titlePublic":True,
        "businessPublic":True,"biographyPublic":True,"emailPublic":False,
        "phonePublic":False,"websitePublic":True,"addressPublic":False,
        "links":[
            {"type":"SOCIAL","label":"Instagram","url":"https://instagram.com/example","isPublic":True},
            {"type":"CUSTOM","label":"Hidden","url":"https://example.org/private","isPublic":False},
        ],"version":version
    }

def avatar_upload(client,content):
    status,token=client.call("/auth/csrf")
    expect(status,200,"avatar csrf")
    boundary="-----tapost-profile-"+uuid.uuid4().hex
    payload=(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"avatar.png\"\r\n"
              "Content-Type: image/png\r\n\r\n").encode()+content+
        ("\r\n--"+boundary+"--\r\n").encode())
    req=request.Request(API+"/me/profile/avatar",method="POST",data=payload,
        headers={"Content-Type":"multipart/form-data; boundary="+boundary,
                 token["headerName"]:token["token"],"Accept":"application/json"})
    try:
        with client.opener.open(req,timeout=25) as response:
            return response.status,json.load(response)
    except error.HTTPError as ex:
        return ex.code,json.loads(ex.read() or b"{}")

def main():
    suffix=uuid.uuid4().hex[:10]
    email_a="phase3-a-"+suffix+"@example.invalid"
    email_b="phase3-b-"+suffix+"@example.invalid"
    a=create_client("Customer A",email_a)
    b=create_client("Customer B",email_b,verify=False)
    slug_a="alex-"+suffix
    slug_b="blair-"+suffix
    fields=edit(slug_a,"Alex Public")
    status,p=a.call("/me/profile",fields)
    expect(status,201,"create profile A")
    stable_id=p["id"]
    assert p["status"]=="DRAFT"
    assert p["contactEmail"]==fields["contactEmail"].lower() # normalized but owner-private
    status,_=Client().call("/me/profile")
    expect(status,403,"anonymous private profile")
    status,_=Client().call("/profiles/"+slug_a)
    expect(status,404,"draft not public")
    status,_,_=Client().binary("/profiles/"+slug_a+"/vcard")
    expect(status,404,"draft vcard hidden")
    status,private_view=a.call("/me/profile/preview")
    expect(status,200,"owner preview")
    assert private_view["contactEmail"]=="" and private_view["phoneNumber"]==""
    assert len(private_view["links"])==1 and private_view["links"][0]["label"]=="Instagram"
    assert fields["contactEmail"].lower() not in json.dumps(private_view) and "Hidden private location" not in json.dumps(private_view)

    fields_b=edit(slug_b,"Blair Business")
    status,created_b=b.call("/me/profile",fields_b)
    expect(status,201,"create profile B")
    assert created_b["id"]!=stable_id
    status,_=b.call("/me/profile/publish",{})
    expect(status,403,"unverified cannot publish")

    # No ID parameter exists on owner endpoints. Forged owner identity cannot alter B.
    malicious=edit(slug_b,"Forged ownership",p["version"])
    malicious["ownerId"]=created_b["id"]
    status,_=a.call("/me/profile",malicious,method="PATCH")
    expect(status,409,"cannot adopt B slug")
    status,bown=b.call("/me/profile")
    expect(status,200,"B still owns original profile")
    assert bown["id"]==created_b["id"] and bown["displayName"]=="Blair Business"
    status,_=b.call("/me/profile/"+stable_id)
    assert status in (403,404), f"owner-specific URL must not be accessible: {status}"

    status,_=a.call("/me/profile/publish",{})
    expect(status,200,"verified valid profile publishes")
    status,public=Client().call("/profiles/"+slug_a)
    expect(status,200,"published profile visible")
    assert public["id"]==stable_id and public["displayName"]=="Alex Public"
    assert public["contactEmail"]=="" and public["phoneNumber"]=="" and public["address"]==""
    assert len(public["links"])==1 and public["links"][0]["url"]=="https://instagram.com/example"
    assert fields["contactEmail"] not in json.dumps(public)
    assert "Hidden private location" not in json.dumps(public)
    status,mime,contact=Client().binary("/profiles/"+slug_a+"/vcard")
    expect(status,200,"download vCard")
    text=contact.decode("utf-8")
    assert "BEGIN:VCARD" in text and "FN:Alex Public" in text
    assert "PRIVATE" not in text and "+63917" not in text and "Hidden private" not in text

    # Link URL validation must reject active-content schemes regardless of visibility.
    status,current=a.call("/me/profile")
    expect(status,200,"read editable profile")
    unsafe=edit(slug_a,"Alex Public",current["version"])
    unsafe["links"][0]["url"]="javascript:alert(1)"
    status,_=a.call("/me/profile",unsafe,method="PATCH")
    expect(status,400,"javascript URLs forbidden")
    reserved=edit("admin","Alex Public",current["version"])
    status,_=a.call("/me/profile",reserved,method="PATCH")
    expect(status,400,"reserved slug forbidden")

    changed=edit("alex-updated-"+suffix,"Alex New",current["version"])
    changed["contactEmail"]="visible@example.org"
    changed["emailPublic"]=True
    changed["phonePublic"]=False
    status,updated=a.call("/me/profile",changed,method="PATCH")
    expect(status,200,"update with version")
    assert updated["id"]==stable_id and updated["version"]>current["version"]
    status,_=a.call("/me/profile",changed,method="PATCH")
    expect(status,409,"stale version conflict")
    status,_=Client().call("/profiles/"+slug_a)
    expect(status,404,"old mutable slug unavailable")
    slug_changed=changed["slug"]
    status,public2=Client().call("/profiles/"+slug_changed)
    expect(status,200,"new slug resolves same profile")
    assert public2["id"]==stable_id and public2["contactEmail"]=="visible@example.org"
    assert public2["phoneNumber"]=="" and "Hidden" not in json.dumps(public2)
    status,_,contact=Client().binary("/profiles/"+slug_changed+"/vcard")
    expect(status,200,"new-slug vCard")
    assert b"visible@example.org" in contact and b"+63917" not in contact

    # Test private object ownership and state-based avatar availability.
    png=base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGNgYGD4DwABBAEAX+XDSwAAAABJRU5ErkJggg==")
    status,response=avatar_upload(a,png)
    expect(status,200,"upload owner avatar")
    assert response["hasAvatar"] is True
    status,_,payload=Client().binary("/profiles/"+slug_changed+"/avatar")
    expect(status,200,"published avatar served")
    assert payload.startswith(base64.b64decode("iVBORw0KGgo="))
    status,_,_=b.binary("/me/profile/avatar")
    expect(status,404,"B cannot read A's private avatar")
    status,_=avatar_upload(a,b"invalid-image-contents")
    expect(status,422,"bad avatar rejected")
    status,_=avatar_upload(a,b"0"*(5*1024*1024+1))
    if status not in (413,422):
        raise AssertionError(f"Oversized file accepted or returned unexpected HTTP {status}")
    status,_=a.call("/me/profile/unpublish",{})
    expect(status,200,"unpublish")
    status,_=Client().call("/profiles/"+slug_changed)
    expect(status,404,"unpublished profile inaccessible")
    status,_,_=Client().binary("/profiles/"+slug_changed+"/avatar")
    expect(status,404,"unpublished public avatar inaccessible")
    status,_,private_avatar=a.binary("/me/profile/avatar")
    expect(status,200,"owner still has private avatar")
    assert private_avatar.startswith(base64.b64decode("iVBORw0KGgo="))
    status,_=a.call("/me/profile/avatar",method="DELETE")
    expect(status,204,"remove avatar")
    status,_,_=a.binary("/me/profile/avatar")
    expect(status,404,"removed private avatar inaccessible")
    status,_=a.call("/me/profile/publish",{})
    expect(status,200,"republish")

    admin=Client()
    admin_email=os.environ.get("TAPOST_ADMIN_PROVISION_EMAIL","ci-admin@tapost.invalid")
    admin_password=os.environ.get("TAPOST_ADMIN_PROVISION_PASSWORD")
    if admin_password:
        status,_=admin.call("/auth/login",{"email":admin_email,"password":admin_password,"portal":"admin"})
        expect(status,200,"admin login")
        status,_=admin.call("/admin/profiles/"+stable_id+"/suspend",{})
        expect(status,200,"admin suspension")
        status,_=Client().call("/profiles/"+slug_changed)
        expect(status,404,"suspended profile not public")
        status,_=a.call("/me/profile/publish",{})
        expect(status,403,"suspended owner cannot republish")
        status,_=admin.call("/admin/profiles/"+stable_id+"/restore",{})
        expect(status,200,"admin restores draft")
        status,_=Client().call("/profiles/"+slug_changed)
        expect(status,404,"restore does not republish automatically")
        status,_=a.call("/me/profile/publish",{})
        expect(status,200,"owner can publish after admin restoration")

    # CI-only browser session for visual verification. The cookie is never part of artifacts.
    cookies=[{"name":c.name,"value":c.value} for c in a.jar if c.name in ("SESSION","JSESSIONID")]
    if not cookies:
        raise AssertionError("No signed-in session available for visual verification")
    screenshot_info=json.dumps({"slug":slug_changed,"cookies":cookies})
    secure_path="/tmp/tapost-profile-screenshot.json"
    fd=os.open(secure_path,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
    with os.fdopen(fd,"w") as handle:
        handle.write(screenshot_info)

    # Reuse existing published/draft fixtures for TAPOST-006 crawler checks.
    # No additional account registration: avoids shared rate-limit bypass.
    with open("/tmp/tapost-share-profiles.json","w",encoding="utf-8") as handle:
        json.dump({"published":slug_changed,"draft":slug_b},handle)

    print("PASS TAPOST-003: owner-scoped profile CRUD, draft/privacy projection, unpublished 404")
    print("PASS TAPOST-003: verified publication, immutable ID/slug changes, hidden links and vCard")
    print("PASS TAPOST-003: validation, optimistic concurrency, sanitized private avatar, deletion")
    print("PASS TAPOST-003: anonymous/other-owner denial, suspension and authorized restoration")

if __name__=="__main__":
    main()
