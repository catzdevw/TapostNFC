#!/usr/bin/env python3
"""TAPOST-005: real HTTP+PostgreSQL+SMTP and S3 verification of financial/fulfillment boundaries.
All payment and domain approvals in this suite are CI-ONLY simulation, not actual transfers.
"""
import base64
import json
import os
import re
import uuid
from urllib import request, error
from smoke_phase1 import Client,expect,MAILPIT
from smoke_profiles import create_client,edit

ADMIN_EMAIL=os.environ["TAPOST_ADMIN_PROVISION_EMAIL"]
ADMIN_PASSWORD=os.environ["TAPOST_ADMIN_PROVISION_PASSWORD"]
suffix=uuid.uuid4().hex[:9]
def admin():
    a=Client()
    status,body=a.call("/auth/login",{"email":ADMIN_EMAIL,"password":ADMIN_PASSWORD,"portal":"admin"})
    expect(status,200,"admin login")
    return a

def inquiry(email,quantity):
    body={"customerName":"TAPOST CI Buyer","email":email,"contactNumber":"09171234567",
        "productCode":"TAPOST_STANDARD","quantity":quantity,
        "customizationPreferences":"Black business card test","businessName":"Example Studio",
        "deliveryDetails":"Bohol, Philippines","additionalMessage":"CI ONLY","privacyAccepted":True}
    status,created=Client().call("/orders",body,key=str(uuid.uuid4()))
    expect(status,201,"real guest inquiry")
    return created["reference"]

def find_order(a,reference):
    status,orders=a.call("/admin/orders?search="+reference)
    expect(status,200,"admin search")
    return next(row for row in orders["content"] if row["reference"]==reference)["id"]

def claim_token(email,reference):
    with request.urlopen(MAILPIT+"/messages",timeout=8) as stream:
        messages=json.load(stream)["messages"]
    for m in messages:
        if email.lower() not in str(m.get("To","")).lower() or "Link your StraightUp order "+reference not in str(m.get("Subject","")):continue
        with request.urlopen(MAILPIT+"/message/"+m["ID"],timeout=8) as stream:
            body=json.load(stream)["Text"]
        match=re.search(r"/claim-order#([A-Za-z0-9_-]+)",body)
        if match:return match.group(1)
    raise AssertionError("private claim email not captured")

def claim(owner,ref,order_id,other=None):
    status,m=owner.call("/me/orders/claim-request",{"reference":ref})
    expect(status,200,"generic claim request")
    token=claim_token(owner_email,ref)
    if other:
        status,_=other.call("/me/orders/claim",{"token":token})
        expect(status,400,"wrong customer cannot consume order token")
    status,_=owner.call("/me/orders/claim",{"token":token})
    expect(status,200,"customer explicitly claims anonymous order")
    status,_=owner.call("/me/orders/claim",{"token":token})
    expect(status,400,"single-use order token")
    status,d=owner.call("/me/orders/"+order_id)
    expect(status,200,"owner read order")
    return d

def quote_approve(a,order_id,unit,quantity):
    status,q1=a.call("/admin/orders/"+order_id+"/quotation",{
        "unitCentavos":unit+200,"shippingCentavos":150,"adjustmentCentavos":-50,"notes":"CI initial quote"})
    expect(status,200,"versioned quote")
    status,q=a.call("/admin/orders/"+order_id+"/quotation",{
        "unitCentavos":unit,"shippingCentavos":200,"adjustmentCentavos":-100,"notes":"CI amended quote"})
    expect(status,200,"second immutable quote")
    assert len(q["quotes"])==2
    expected=unit*quantity+100
    assert q["order"]["totalCentavos"]==expected
    status,approved=a.call("/admin/orders/"+order_id+"/approve",{})
    expect(status,200,"admin approves quote")
    assert approved["order"]["fulfillmentStatus"]=="AWAITING_PAYMENT"
    return expected

def pay(owner,order_id,amount,ref,with_proof=False):
    key=str(uuid.uuid4())
    form={"method":"GCASH","reference":ref,"amountCentavos":amount,"idempotencyKey":key}
    if with_proof:
        status,csrf=owner.call("/auth/csrf")
        expect(status,200,"payment proof csrf")
        png=base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGNgYGD4DwABBAEAX+XDSwAAAABJRU5ErkJggg==")
        boundary="----tapost-finance-"+uuid.uuid4().hex
        binary=(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"payment\"\r\nContent-Type: application/json\r\n\r\n").encode()
            +json.dumps(form).encode()+b"\r\n"
            +("--"+boundary+"\r\nContent-Disposition: form-data; name=\"proof\"; filename=\"receipt.png\"\r\nContent-Type: image/png\r\n\r\n").encode()
            +png+("\r\n--"+boundary+"--\r\n").encode())
        req=request.Request("http://127.0.0.1:5173/api/v1/me/orders/"+order_id+"/payment",
            data=binary,method="POST",headers={"Content-Type":"multipart/form-data; boundary="+boundary,
            csrf["headerName"]:csrf["token"],"Accept":"application/json"})
        try:
            with owner.opener.open(req,timeout=20) as response:
                status=response.status;receipt=json.load(response)
        except error.HTTPError as ex:
            status=ex.code;receipt=json.loads(ex.read())
    else:
        status,receipt=owner.call("/me/orders/"+order_id+"/payment",form)
    expect(status,200,"customer submits payment claim")
    assert receipt["order"]["paymentStatus"]=="PENDING_CONFIRMATION"
    status,repeat=owner.call("/me/orders/"+order_id+"/payment",form)
    expect(status,200,"same idempotency key returns existing claim")
    assert len(repeat["payments"])==len(receipt["payments"])
    return receipt["payments"][0]["id"],key

def verify(a,order_id,sub):
    status,_=a.call("/admin/orders/"+order_id+"/verify-payment",{
        "submissionId":sub,"notes":"CI simulated manual verification","fundsConfirmed":False})
    expect(status,400,"unattested approval forbidden")
    status,paid=a.call("/admin/orders/"+order_id+"/verify-payment",{
        "submissionId":sub,"notes":"CI ONLY simulated provider verification","fundsConfirmed":True})
    expect(status,200,"administrator confirms payment")
    assert paid["order"]["paymentStatus"]=="PAID"
    status,_=a.call("/admin/orders/"+order_id+"/verify-payment",{
        "submissionId":sub,"notes":"duplicate","fundsConfirmed":True})
    expect(status,409,"duplicate financial approval forbidden")

def main():
    global owner_email
    a=admin()
    owner_email="commerce-"+suffix+"@example.invalid"
    wrong_email="commerce-other-"+suffix+"@example.invalid"
    owner=create_client("Commerce Buyer",owner_email)
    wrong=create_client("Other Buyer",wrong_email)
    status,_=owner.call("/admin/dashboard")
    expect(status,403,"owner cannot see admin metrics")
    ref=inquiry(owner_email,2)
    order_id=find_order(a,ref)
    status,_=owner.call("/me/orders/"+order_id)
    expect(status,404,"no automatic linkage by email")
    claim(owner,ref,order_id,wrong)
    amount=quote_approve(a,order_id,12400,2)
    status,_=owner.call("/me/orders/"+order_id+"/payment",{
        "method":"GCASH","reference":"BAD-"+suffix,"amountCentavos":amount-1,
        "idempotencyKey":str(uuid.uuid4())})
    expect(status,400,"wrong amount rejected")
    first,_=pay(owner,order_id,amount,"GCASH-REJECT-"+suffix)
    status,_=owner.call("/admin/orders/"+order_id+"/verify-payment",{
        "submissionId":first,"fundsConfirmed":True})
    expect(status,403,"buyer cannot verify payment")
    status,rejected=a.call("/admin/orders/"+order_id+"/reject-payment",{
        "submissionId":first,"fundsConfirmed":False,"notes":"No bank settlement in CI"})
    expect(status,200,"reject claim")
    assert rejected["order"]["paymentStatus"]=="REJECTED"
    second,paid_key=pay(owner,order_id,amount,"GCASH-ACCEPT-"+suffix,with_proof=True)
    status,mime,data=a.binary("/admin/orders/"+order_id+"/payments/"+second+"/proof")
    expect(status,200,"admin private proof access")
    assert mime=="image/png" and data.startswith(bytes.fromhex("89504e47"))
    status,_,_=owner.binary("/me/orders/"+order_id+"/payments/"+second+"/proof")
    expect(status,200,"buyer can read own payment proof")
    status,_,_=wrong.binary("/me/orders/"+order_id+"/payments/"+second+"/proof")
    expect(status,404,"other customer cannot read payment proof")
    verify(a,order_id,second)
    status,_=a.call("/admin/orders/"+order_id+"/ready-to-ship",{})
    expect(status,409,"cannot ship without allocated QA-passed cards")
    status,metrics=a.call("/admin/dashboard")
    expect(status,200,"real ops metrics")
    assert "IN_PRODUCTION" in metrics["counts"]
    status,inventory=a.call("/admin/inventory")
    expect(status,200,"inventory overview")
    status,_=a.call("/admin/inventory/commercial-batches",{
        "reference":"COM-"+suffix.upper(),"supplier":"CI mock supplier","quantityReceived":2})
    expect(status,200,"commercial batch explicit CI approvals")
    status,inventory=a.call("/admin/inventory")
    batch=next(x for x in inventory if x["reference"]=="COM-"+suffix.upper())
    for i in range(2):
        status,card=a.call("/admin/inventory/commercial-cards",{"batchId":batch["id"]})
        expect(status,200,"registered non-demo inventory")
        assert not card["demo"] and card["canonicalUrl"].startswith("https://")
    status,_=a.call("/admin/inventory/commercial-cards",{"batchId":batch["id"]})
    expect(status,409,"cannot over-register physical stock")
    status,reserved=a.call("/admin/orders/"+order_id+"/reserve-cards",{})
    expect(status,200,"reserve exactly purchased quantity")
    assert reserved["order"]["fulfillmentStatus"]=="IN_PRODUCTION"
    assert len(reserved["cards"])==2
    status,_=a.call("/admin/orders/"+order_id+"/reserve-cards",{})
    expect(status,409,"duplicate reservation blocked")
    status,_=a.call("/admin/orders/"+order_id+"/ready-to-ship",{})
    expect(status,409,"QA still required")
    for card_id in reserved["cards"]:
        status,detail=a.call("/admin/cards/"+card_id)
        expect(status,200,"inventory card detail")
        canonical=detail["card"]["canonicalUrl"]
        assert not detail["card"]["demo"]
        for action in ("PRINT","ENCODE"):
            status,_=a.call("/admin/cards/"+card_id+"/provisioning",{"action":action})
            expect(status,200,"commercial physical production step "+action)
        status,_=a.call("/admin/cards/"+card_id+"/qa",{
            "testType":"NFC_READBACK","passed":True,"observedUrl":canonical})
        expect(status,200,"commercial NFC QA entry")
        status,_=a.call("/admin/cards/"+card_id+"/provisioning",{"action":"FINAL_PASS"})
        expect(status,409,"QR QA must also pass")
        status,_=a.call("/admin/cards/"+card_id+"/qa",{
            "testType":"QR_SCAN","passed":True,"observedUrl":canonical})
        expect(status,200,"commercial QR QA entry")
        status,_=a.call("/admin/cards/"+card_id+"/provisioning",{"action":"FINAL_PASS"})
        expect(status,200,"commercial QA final pass")
    status,ready=a.call("/admin/orders/"+order_id+"/ready-to-ship",{})
    expect(status,200,"QA-passed cards become ready to ship")
    assert ready["order"]["fulfillmentStatus"]=="READY_TO_SHIP"
    status,_=a.call("/admin/orders/"+order_id+"/ship",{
        "courier":"CI test courier","reference":"SHIP-"+suffix,
        "trackingUrl":"javascript:alert(1)","notes":"unsafe"})
    expect(status,400,"unsafe tracking URL rejected")
    status,shipped=a.call("/admin/orders/"+order_id+"/ship",{
        "courier":"CI test courier","reference":"SHIP-"+suffix,
        "trackingUrl":"https://tracking.example.org/ci","notes":"CI ONLY, no parcel dispatched"})
    expect(status,200,"dispatch recorded")
    assert shipped["order"]["fulfillmentStatus"]=="SHIPPED"
    status,_=a.call("/admin/orders/"+order_id+"/ship",{
        "courier":"Duplicate","reference":"duplicate"})
    expect(status,409,"duplicate shipment blocked")
    # Customer has an explicitly claimed order, so activation invitation can now be issued.
    status,p=owner.call("/me/profile",edit("commerce-owner-"+suffix,"Commerce Owner"))
    expect(status,201,"create stable owner profile")
    status,_=owner.call("/me/profile/publish",{})
    expect(status,200,"owner profile published")
    card_id=reserved["cards"][0]
    status,_=a.call("/admin/cards/"+card_id+"/issue-activation",{"email":wrong_email})
    expect(status,403,"commercial invite cannot be sent to unrelated customer")
    status,_=a.call("/admin/cards/"+card_id+"/issue-activation",{"email":owner_email})
    expect(status,200,"commercial invite after shipment")
    # TAPOST-004 test covers replay, scope and profile resolution for demo cards;
    # commercial issuance must also preserve the separate invitation secret.
    from smoke_phase1 import message_token
    secret=message_token(owner_email,"Activate","/activate")
    status,_=wrong.call("/activations/redeem",{"token":secret})
    expect(status,403,"wrong email cannot claim paid commercial card")
    status,active=owner.call("/activations/redeem",{"token":secret})
    expect(status,200,"verified buyer activates shipped card")
    assert active["profileId"]==p["id"] and not active["demo"]
    status,delivered=a.call("/admin/orders/"+order_id+"/deliver",{
        "notes":"CI simulation of recipient confirmation","confirmedExternally":False})
    expect(status,200,"delivered after shipped")
    assert delivered["order"]["fulfillmentStatus"]=="DELIVERED"
    status,owner_view=owner.call("/me/orders/"+order_id)
    expect(status,200,"customer tracks delivery")
    assert owner_view["shipment"]["deliveredAt"] is not None
    status,_=wrong.call("/me/orders/"+order_id)
    expect(status,404,"unrelated account cannot see private order")

    # Separate paid order: refund is audited only after externally confirmed settlement.
    refund_ref=inquiry(owner_email,1)
    refund_id=find_order(a,refund_ref)
    claim(owner,refund_ref,refund_id)
    refund_amount=quote_approve(a,refund_id,24800,1)
    status,_=owner.call("/me/orders/"+refund_id+"/payment",{
        "method":"GCASH","reference":"GCASH-ACCEPT-"+suffix,
        "amountCentavos":refund_amount,"idempotencyKey":paid_key})
    expect(status,409,"cross-order payment idempotency key must be rejected")
    sub,_=pay(owner,refund_id,refund_amount,"GCASH-REFUND-"+suffix)
    verify(a,refund_id,sub)
    status,_=a.call("/admin/orders/"+refund_id+"/refund",{
        "notes":"CI simulated refund","confirmedExternally":False})
    expect(status,400,"cannot mark refund without external confirmation")
    status,refunded=a.call("/admin/orders/"+refund_id+"/refund",{
        "notes":"CI simulated external settlement","confirmedExternally":True})
    expect(status,200,"full refund recorded")
    assert refunded["order"]["paymentStatus"]=="REFUNDED"
    status,cancelled=a.call("/admin/orders/"+refund_id+"/cancel",{
        "notes":"Refund settled; buyer cancelled","confirmedExternally":False})
    expect(status,200,"refunded order cancelled")
    assert cancelled["order"]["fulfillmentStatus"]=="CANCELLED"
    assert len(cancelled["paymentEvents"])>=3
    status,_=a.call("/admin/orders/"+refund_id+"/reserve-cards",{})
    expect(status,409,"refunded order cannot consume inventory")

    # One current real order/route is used for CI-only admin/customer screenshots.
    cookie_names=("SESSION","JSESSIONID")
    data={
        "admin":[{"name":c.name,"value":c.value} for c in a.jar if c.name in cookie_names],
        "customer":[{"name":c.name,"value":c.value} for c in owner.jar if c.name in cookie_names],
        "order":order_id
    }
    if not data["admin"] or not data["customer"]:raise AssertionError("Missing authenticated browser cookies")
    with open("/tmp/tapost-commerce-screenshot.json","w") as f:json.dump(data,f)
    os.chmod("/tmp/tapost-commerce-screenshot.json",0o600)
    print("PASS TAPOST-005: integer quotations, manual payment reject/resubmit, independent verification")
    print("PASS TAPOST-005: protected customer linking, private order history, no email-only ownership")
    print("PASS TAPOST-005: non-demo stock cap, paid reservation, NFC+QR QA, blocked dispatch gates")
    print("PASS TAPOST-005: shipping, delivery, intended customer activation and refund ledger")

if __name__=="__main__": main()
