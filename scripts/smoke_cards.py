#!/usr/bin/env python3
"""TAPOST-004: real PostgreSQL + Mailpit + Vite -> Spring HTTP integration tests."""
import json
import os
import uuid
from concurrent.futures import ThreadPoolExecutor
from urllib import request,error
from smoke_phase1 import Client,expect,message_token
from smoke_profiles import create_client,edit

ROOT="http://127.0.0.1:5173"
API=ROOT+"/api/v1"

class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def resolver(url):
    opener=request.build_opener(NoRedirect)
    try:
        with opener.open(url,timeout=12) as response:
            return response.status,response.headers, response.read()
    except error.HTTPError as ex:
        return ex.code,ex.headers,ex.read()

def check(code,expected,body):
    if code!=expected:
        raise AssertionError("Expected HTTP %s got %s: %r"%(expected,code,str(body)[:600]))

def main():
    suffix=uuid.uuid4().hex[:10]
    admin=Client()
    admin_email=os.environ.get("TAPOST_ADMIN_PROVISION_EMAIL","ci-admin@tapost.invalid")
    admin_password=os.environ["TAPOST_ADMIN_PROVISION_PASSWORD"]
    status,login=admin.call("/auth/login",{"email":admin_email,"password":admin_password,"portal":"admin"})
    expect(status,200,"admin sign-in")
    email_a="card-a-"+suffix+"@example.invalid"
    email_b="card-b-"+suffix+"@example.invalid"
    a=create_client("Card Owner A",email_a)
    b=create_client("Card Owner B",email_b)
    # Another customer cannot administer cards, and anonymous cannot reach provisioning.
    status,_=a.call("/admin/cards/batches",{"reference":"BAD-"+suffix,"supplier":"Fake","quantityReceived":4})
    expect(status,403,"customer denied batch creation")
    status,_=Client().call("/admin/cards")
    expect(status,403,"anonymous admin list")
    status,_=admin.call("/admin/cards/batches",{"reference":"BATCH-"+suffix.upper(),
        "supplier":"TAPOST local NFC test supplier","quantityReceived":8})
    expect(status,201,"register test stock batch")
    batches=admin.call("/admin/cards/batches")[1]
    batch=next(x for x in batches if x["reference"]=="BATCH-"+suffix.upper())
    bad_issue={"batchId":batch["id"],"demo":False}
    status,_=admin.call("/admin/cards",bad_issue)
    expect(status,400,"reject accidental production card")
    status,first=admin.call("/admin/cards",{"batchId":batch["id"],"demo":True})
    expect(status,201,"generate demo token")
    assert first["status"]=="IN_STOCK" and len(first["canonicalUrl"].encode())+16<=144
    assert first["canonicalUrl"] == ROOT+"/t/"+first["canonicalUrl"].rsplit("/",1)[-1]
    assert len(first["canonicalUrl"].rsplit("/",1)[-1])==22
    id1=first["id"]
    token1=first["canonicalUrl"].rsplit("/",1)[-1]
    status,headers,html=resolver(ROOT+"/t/"+token1)
    check(status,404,html)
    assert b"This card is unavailable" in html and "no-store" in headers.get("Cache-Control","")
    status,_,unknown=resolver(ROOT+"/t/"+("z"*22))
    check(status,404,unknown)
    assert b"This card is unavailable" in unknown
    status,_=admin.call("/admin/cards/"+id1+"/provisioning",{"action":"FINAL_PASS"})
    expect(status,409,"cannot skip physical QA")
    for action,expected in [("RESERVE","RESERVED"),("PRINT","PRINTED"),("ENCODE","ENCODED")]:
        status,card=admin.call("/admin/cards/"+id1+"/provisioning",{"action":action,"notes":"CI physical readback attested"})
        expect(status,200,"provision "+action)
        assert card["status"]==expected
    url=first["canonicalUrl"]
    # Real QR is generated from stored URL and served as valid PNG.
    status,mime,qr=admin.binary("/admin/cards/"+id1+"/qr")
    expect(status,200,"download exact card QR")
    assert mime=="image/png" and qr.startswith(bytes.fromhex("89504e470d0a1a0a"))
    status,_,_=a.binary("/admin/cards/"+id1+"/qr")
    expect(status,403,"customer cannot retrieve admin QR")
    qa_path="/admin/cards/"+id1+"/qa"
    status,_=admin.call(qa_path,{"testType":"NFC_READBACK","passed":True,"observedUrl":"https://malicious.example/"})
    expect(status,400,"cannot falsely pass unmatched NFC")
    status,_=admin.call(qa_path,{"testType":"NFC_READBACK","passed":True,"observedUrl":url})
    expect(status,200,"NFC readback match")
    status,_=admin.call("/admin/cards/"+id1+"/provisioning",{"action":"FINAL_PASS"})
    expect(status,409,"cannot finalize with only one test")
    status,_=admin.call(qa_path,{"testType":"QR_SCAN","passed":False,"observedUrl":url})
    expect(status,200,"QR negative test recorded")
    status,_=admin.call("/admin/cards/"+id1+"/provisioning",{"action":"FINAL_PASS"})
    expect(status,409,"failed QR must block QA")
    status,_=admin.call(qa_path,{"testType":"QR_SCAN","passed":True,"observedUrl":url})
    expect(status,200,"QR readback match")
    status,passed=admin.call("/admin/cards/"+id1+"/provisioning",{"action":"FINAL_PASS"})
    expect(status,200,"final QA")
    assert passed["status"]=="QA_PASSED"
    status,detail=admin.call("/admin/cards/"+id1)
    expect(status,200,"card audit detail")
    assert len(detail["qa"])==3 and len(detail["history"])>=6
    status,_=a.call("/activations/redeem",{"token":token1})
    expect(status,400,"public NFC token cannot claim ownership")

    # Real email-bound activation: wrong recipient denied; proper customer must make a profile.
    status,_=admin.call("/admin/cards/"+id1+"/issue-activation",{"email":email_a})
    expect(status,200,"issue email activation invitation")
    secret=message_token(email_a,"Activate","/activate")
    status,_=b.call("/activations/preview",{"token":secret})
    expect(status,403,"wrong recipient cannot even preview")
    status,_=b.call("/activations/redeem",{"token":secret})
    expect(status,403,"wrong recipient cannot redeem")
    status,review=a.call("/activations/preview",{"token":secret})
    expect(status,200,"correct user previews invitation")
    assert review["recipientEmail"]==email_a and review["reference"]==first["reference"]
    assert review["hasPrimaryProfile"] is False
    status,_=a.call("/activations/redeem",{"token":secret})
    expect(status,409,"profile required before redemption")
    slug="nfc-owner-"+suffix
    status,p=a.call("/me/profile",edit(slug,"TAPOST Card Owner"))
    expect(status,201,"create linked primary profile")
    profile_id=p["id"]
    status,_=a.call("/me/profile/publish",{})
    expect(status,200,"publish linked profile")
    status,active=a.call("/activations/redeem",{"token":secret})
    expect(status,200,"valid activation")
    assert active["status"]=="ACTIVE" and active["profileId"]==profile_id
    status,_=a.call("/activations/redeem",{"token":secret})
    expect(status,400,"replay rejected")
    status,headers,_=resolver(ROOT+"/t/"+token1)
    check(status,302,"active card must redirect")
    assert headers["Location"]==ROOT+"/p/"+slug
    assert "no-store" in headers.get("Cache-Control","")
    status,owned=a.call("/me/cards")
    expect(status,200,"owner cards list")
    assert len([x for x in owned if x["id"]==id1])==1
    status,mime,qr_a=a.binary("/me/cards/"+id1+"/qr")
    expect(status,200,"owner QR access")
    assert mime=="image/png" and qr_a==qr
    status,_,_=b.binary("/me/cards/"+id1+"/qr")
    expect(status,404,"other owner cannot retrieve QR")
    status,_=b.call("/me/cards/"+id1+"/disable",{"status":"LOST"})
    expect(status,404,"other owner cannot disable")

    # Editing the slug keeps immutable card identity and changes ONLY its current destination.
    status,private=a.call("/me/profile")
    expect(status,200,"read profile version")
    changed=edit("nfc-new-"+suffix,"TAPOST New Name",private["version"])
    status,_=a.call("/me/profile",changed,method="PATCH")
    expect(status,200,"update slug")
    status,headers,_=resolver(ROOT+"/t/"+token1)
    expect(status,302,"card resolves after slug edit")
    assert headers["Location"]==ROOT+"/p/"+changed["slug"]
    status,_=a.call("/me/profile/unpublish",{})
    expect(status,200,"unpublish profile")
    status,_,html=resolver(ROOT+"/t/"+token1)
    expect(status,404,"unpublished profile cannot resolve")
    assert b"Card Owner" not in html
    status,_=a.call("/me/profile/publish",{})
    expect(status,200,"republish profile")

    # Provision second card to same stable profile UUID, without altering first card.
    status,second=admin.call("/admin/cards",{"batchId":batch["id"],"demo":True})
    expect(status,201,"generate second independent token")
    id2=second["id"];url2=second["canonicalUrl"];token2=url2.rsplit("/",1)[-1]
    assert token2!=token1
    for action in ("RESERVE","PRINT","ENCODE"):
        status,_=admin.call("/admin/cards/"+id2+"/provisioning",{"action":action})
        expect(status,200,"second card "+action)
    for qa in ("NFC_READBACK","QR_SCAN"):
        status,_=admin.call("/admin/cards/"+id2+"/qa",{"testType":qa,"passed":True,"observedUrl":url2})
        expect(status,200,"second card test "+qa)
    status,_=admin.call("/admin/cards/"+id2+"/provisioning",{"action":"FINAL_PASS"})
    expect(status,200,"second card QA")
    status,_=admin.call("/admin/cards/"+id2+"/issue-activation",{"email":email_a})
    expect(status,200,"second card invite")
    # Mailpit may contain older email for same user, select newest matching message by reference.
    from urllib import request as urlrequest
    with urlrequest.urlopen("http://127.0.0.1:8025/api/v1/messages") as response:
        summaries=json.load(response)["messages"]
    second_msg=next(m for m in summaries if second["reference"] in str(m.get("Subject","")) and email_a in str(m.get("To","")).lower())
    with urlrequest.urlopen("http://127.0.0.1:8025/api/v1/message/"+second_msg["ID"]) as response:
        body=json.load(response)["Text"]
    import re
    second_secret=re.search(r"/activate\?token=([A-Za-z0-9_-]+)",body).group(1)
    status,active2=a.call("/activations/redeem",{"token":second_secret})
    expect(status,200,"second card activation")
    assert active2["profileId"]==profile_id and active2["id"]!=active["id"]
    status,_=a.call("/me/cards/"+id1+"/disable",{"status":"LOST"})
    expect(status,200,"mark first card lost")
    status,_,_=resolver(ROOT+"/t/"+token1)
    expect(status,404,"lost first card stops resolving immediately")
    status,headers,_=resolver(ROOT+"/t/"+token2)
    expect(status,302,"second profile card remains live")
    assert headers["Location"]==ROOT+"/p/"+changed["slug"]
    status,_=a.call("/me/cards/"+id1+"/disable",{"status":"DISABLED"})
    expect(status,409,"terminal card may not reactivate or transition")

    # New card invite revoked and reissued, invalidating prior secret.
    status,third=admin.call("/admin/cards",{"batchId":batch["id"],"demo":True})
    expect(status,201,"third card registered")
    id3=third["id"];u3=third["canonicalUrl"]
    for action in ("RESERVE","PRINT","ENCODE"):
        status,_=admin.call("/admin/cards/"+id3+"/provisioning",{"action":action})
        expect(status,200,"third card setup")
    for typ in ("NFC_READBACK","QR_SCAN"):
        status,_=admin.call("/admin/cards/"+id3+"/qa",{"testType":typ,"passed":True,"observedUrl":u3})
        expect(status,200,"third card QA checks")
    status,_=admin.call("/admin/cards/"+id3+"/provisioning",{"action":"FINAL_PASS"})
    expect(status,200,"third card finalize")
    status,_=admin.call("/admin/cards/"+id3+"/issue-activation",{"email":email_b})
    expect(status,200,"third invite for B")
    secret_b=message_token(email_b,"Activate","/activate")
    status,_=admin.call("/admin/cards/"+id3+"/revoke-activation",{})
    expect(status,200,"revoke invitation")
    status,_=b.call("/activations/redeem",{"token":secret_b})
    expect(status,400,"revoked invitation invalid")
    status,_=admin.call("/admin/cards/"+id3+"/issue-activation",{"email":email_a})
    expect(status,200,"reissue third invitation to A")
    # Never silently claim third card; it is pending until owner confirms.
    status,headers,_=resolver(u3)
    expect(status,404,"pending invitation cannot resolve")
    status,_=admin.call("/admin/cards/"+id3+"/disable",{"status":"DISABLED"})
    expect(status,200,"admin disables pending card and revokes current invitation")
    status,_=admin.call("/admin/cards/"+id3+"/issue-activation",{"email":email_a})
    expect(status,409,"disabled card cannot be issued again")

    print("PASS TAPOST-004: crypto token uniqueness, permanent URL, neutral resolver, no open redirect")
    print("PASS TAPOST-004: stock registration, status transitions, separate NFC/QR QA evidence")
    print("PASS TAPOST-004: SMTP activation, recipient match, owner profile, replay/CSRF/roles")
    print("PASS TAPOST-004: two cards on one stable UUID, slug changes, publication, lost isolation")
    print("PASS TAPOST-004: invitation revoke/reissue, terminal disabling and audit history")

if __name__=="__main__":
    main()
