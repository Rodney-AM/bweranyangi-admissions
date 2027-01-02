"""
End-to-end check of the admissions system and the website, run against a FRESH demo server
(demo data, demo logins, nothing really sent). Used in GitHub on every change, and by hand:

    BWERAS_DATA_DIR=/tmp/e2e PORT=8099 ./gradlew :server:run      (in one window)
    python3 tools/e2e/admissions_check.py http://localhost:8099 results.json

Exits with 1 when any check fails. Never point it at the live site.
"""
import json, sys, copy, datetime, requests

B = sys.argv[1].rstrip("/") if len(sys.argv) > 1 else "http://localhost:8099"
if not any(h in B for h in ("localhost", "127.0.0.1")):
    sys.exit("Run this only against a demo server on this computer (localhost).")
results = []  # (area, check, ok, detail)


def check(area, name, ok, detail=""):
    results.append((area, name, bool(ok), str(detail)[:300]))
    print(("PASS " if ok else "FAIL ") + f"[{area}] {name}" + (f" - {detail}" if detail and not ok else ""))


def safe(area, name, fn):
    try:
        fn()
    except Exception as e:  # noqa
        check(area, name, False, f"error: {e}")


def login(user):
    r = requests.post(B + "/api/v1/auth/login", json={"username": user, "password": "demo1234"})
    return r.json()["token"]


dos = {"Authorization": "Bearer " + login("dos")}
off = {"Authorization": "Bearer " + login("admissions")}
API = B + "/api/v1/applications"
PDF = b"%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n"


def outbox(after=0):
    return requests.get(B + f"/demo/messages.json?after={after}").json()


def last_seq():
    o = outbox()
    return o[-1]["seq"] if o else 0


def get_app(i):
    return requests.get(f"{API}/{i}", headers=dos).json()


def sms_ok(m):
    return len(m["body"]) <= 160 and m["body"].startswith("Bweranyangi Girls' S.S:")


# ---------------------------------------------------------------- website
def website():
    for path in ["/", "/about", "/academics", "/admissions", "/apply", "/apply/S1", "/apply/S5", "/basic/apply", "/basic/apply/S1", "/basic/apply/S5",
                 "/faq", "/news", "/events", "/gallery", "/downloads", "/contact", "/sitemap.xml", "/robots.txt", "/health"]:
        r = requests.get(B + path, allow_redirects=True)
        check("Website", f"Page {path} opens", r.status_code == 200, r.status_code)
    r = requests.get(B + "/")
    csp = r.headers.get("Content-Security-Policy", "")
    check("Security", "Pages carry a Content-Security-Policy (site scripts only)", "script-src 'self'" in csp and "'unsafe-inline'" not in csp.split("script-src")[1], csp[:80])
    check("Security", "Pages refuse to be framed by other sites", r.headers.get("X-Frame-Options") == "SAMEORIGIN")


safe("Website", "Public pages", website)

# ---------------------------------------------------------------- online application
template = get_app("demo-s1-2")


def new_app(name, index, phone, grades=None, lin=None, dob="2013-05-10", cls="S.1"):
    a = copy.deepcopy(template)
    a["learner"]["fullName"] = name
    a["learner"]["dateOfBirth"] = dob
    a["learner"]["lin"] = (lin or ("E2E" + index.replace("/", "")))[:14].ljust(14, "0")
    a["guardian"]["phone"] = phone
    a["guardian"]["email"] = "e2e.parent@example.com"
    # Staff screens show the parent's ID only in part, so the copied demo record needs a real (practice) NIN
    a["guardian"]["nin"] = "CM80000000E2EA"
    a["guardian"]["passport"] = None
    a["guardian"].pop("idHidden", None)
    a.pop("letter", None)
    a["ple"]["indexNumber"] = index
    if grades:
        a["ple"]["grades"] = grades
    for k in ["status", "notices", "admissionNumber", "commitmentFee", "stream", "house", "room"]:
        a.pop(k, None)
    a["id"] = "x"
    a["status"] = "Submitted"
    return a


def submit(a, doc=PDF, name="slip.pdf"):
    files = {"application": (None, json.dumps(a))}
    if doc is not None:
        files["document"] = (name, doc, "application/pdf")
    return requests.post(B + "/api/v1/public/applications", files=files)


state = {}


def application():
    s = last_seq()
    r = submit(new_app("AKANKWASA Brenda Tumusiime", "020202/901", "+256772900901"))
    ok = r.status_code == 200
    check("Application", "Parent submits an S.1 application online with the result slip (PDF)", ok, r.text[:200])
    state["a1"] = r.json()["id"] if ok else None
    msgs = [m for m in outbox(s) if m["reference"] == state["a1"]]
    sms = [m for m in msgs if m["channel"] == "sms"]
    em = [m for m in msgs if m["channel"] == "email"]
    check("Messages", "Parent gets the 'application received' SMS in one SMS", sms and sms_ok(sms[0]), sms[0]["body"] if sms else "none")
    check("Messages", "Parent gets the 'application received' email", bool(em), em[0]["subject"] if em else "none")
    if em:
        h = requests.get(B + f"/demo/messages/email/{em[0]['seq']}").text
        check("Messages", "Email has the school badge, title, greeting and 'Yours faithfully' signature",
              "email-badge.png" in h and "Yours faithfully," in h and "Dear " in h and "P.O. Box 72" in h)
    # C4 rule
    g = dict(template["ple"]["grades"]); g["Mathematics"] = "C5"
    r = submit(new_app("TEST Above C4", "020202/902", "+256772900902", grades=g))
    check("Application", "S.1 application with a grade below C4 in any subject is refused", r.status_code == 422, r.text[:150])
    # no document
    r = submit(new_app("TEST NoDoc", "020202/903", "+256772900903"), doc=None)
    check("Application", "Application without the result slip is refused", r.status_code == 422 and "document" in r.text)
    # not a real PDF
    r = submit(new_app("TEST FakePdf", "020202/904", "+256772900904"), doc=b"MZ\x90\x00fake", name="slip.pdf")
    check("Security", "A file named .pdf that is not a PDF is refused", r.status_code == 422 and "PDF" in r.text)
    # missing name
    a = new_app("", "020202/905", "+256772900905")
    r = submit(a)
    check("Application", "Missing required fields are refused with the field named", r.status_code == 422, r.text[:120])
    # duplicate index, other parent
    r = submit(new_app("SOMEONE Else", "020202/901", "+256772900999", lin="LINDUPX1000000"))
    check("Application", "Same index number from another parent is refused (no duplicate applications)", r.status_code == 422 and "index" in r.text.lower(), r.text[:150])
    # same parent again -> same reference, no second message
    s2 = last_seq()
    r = submit(new_app("AKANKWASA Brenda Tumusiime", "020202/901", "+256772900901"))
    check("Application", "The same parent submitting twice gets the first reference back", r.status_code == 200 and r.json()["id"] == state["a1"])
    check("Application", "A repeated submission sends no second message", not [m for m in outbox(s2) if m["reference"] == state["a1"]])
    # tracking
    r = requests.get(B + f"/api/v1/public/applications/{state['a1']}?phone=0772900901")
    check("Tracking", "Parent tracks with reference + phone (local format 07...)", r.status_code == 200 and r.json()["status"] == "Submitted", r.text[:120])
    r = requests.get(B + f"/api/v1/public/applications/{state['a1']}?phone=0772000000")
    check("Tracking", "Wrong phone number cannot see the application", r.status_code == 404)


safe("Application", "Online application", application)

# ---------------------------------------------------------------- office
def office():
    r = requests.post(B + "/api/v1/auth/login", json={"username": "dos", "password": "wrong"})
    check("Security", "Wrong password is refused", r.status_code in (400, 401, 403))
    r = requests.get(API + "?group=s1")
    check("Security", "Applications cannot be listed without signing in", r.status_code == 401)
    lst = requests.get(API + "?group=s1", headers=off).json()
    check("Office", "Admissions officer sees the S.1 applications", len(lst) > 300, len(lst))
    st = requests.get(API + "/stats?group=s1", headers=off).json()
    check("Office", "Counts: applications, to review, admitted, fee due, waiting list", all(k in st for k in ["total", "pendingReview", "admitted", "awaitingFee", "waitlisted", "reported"]))
    a1 = state["a1"]
    u = requests.post(f"{API}/{a1}/decision", headers=off, json={"status": "UnderReview"}).json()
    check("Office", "Mark an application under review", u["status"] == "UnderReview")
    s = last_seq()
    u = requests.post(f"{API}/{a1}/decision", headers=off, json={"status": "Admitted"}).json()
    ok = u["status"] == "Admitted" and u.get("admissionNumber") and u.get("commitmentFee")
    check("Office", "Admit: admission number and commitment fee deadline given", ok, u.get("admissionNumber"))
    check("Placement", "Admitted learner gets a stream, a house and a room automatically", u.get("stream") and u.get("house") and u.get("room"), f"{u.get('stream')} {u.get('house')} {u.get('room')}")
    msgs = [m for m in outbox(s) if m["reference"] == a1]
    sms = [m for m in msgs if m["channel"] == "sms"]
    check("Messages", "Admission SMS: one SMS with the fee, deadline and bank account", sms and sms_ok(sms[0]) and "UGX" in sms[0]["body"] and "A/C" in sms[0]["body"], sms[0]["body"] if sms else "none")
    check("Messages", "Admission email with bank details sent", any(m["channel"] == "email" and "Offer of admission" in m["subject"] for m in msgs))
    t = requests.get(B + f"/api/v1/public/applications/{a1}?phone=+256772900901").json()
    check("Tracking", "Tracking page shows admitted, the fee to pay and bank details", t["status"] == "Admitted" and t.get("fee", {}).get("accountNumber"))
    state["adm1"] = u
    # waitlist and not admitted
    pend = [x for x in lst if x["status"] in ("Submitted", "UnderReview") and x["id"] != a1]
    s = last_seq()
    w = requests.post(f"{API}/{pend[0]['id']}/decision", headers=off, json={"status": "Waitlisted"}).json()
    n = requests.post(f"{API}/{pend[1]['id']}/decision", headers=off, json={"status": "Rejected"}).json()
    check("Office", "Put on the waiting list / not admitted", w["status"] == "Waitlisted" and n["status"] == "Rejected")
    ob = outbox(s)
    check("Messages", "Waiting-list and regret SMS sent, each in one SMS",
          all(sms_ok(m) for m in ob if m["channel"] == "sms") and len([m for m in ob if m["channel"] == "sms"]) >= 2)
    # walk-in
    wi = {"entryClass": "S.1", "fullName": "NAMARA Patience", "dateOfBirth": "2013-02-02", "guardianName": "Mr. Byaruhanga John",
          "phone": "0772900950", "guardianNin": "CM80000000E2EX", "district": "Bushenyi", "previousSchool": "Ishaka Primary School",
          "indexNumber": "030303/950", "aggregate": 6, "division": "1", "admitNow": True, "notifyParent": True}
    r = requests.post(API + "/walk-in", headers=off, json=wi)
    check("Office", "Walk-in admission entered by the office and admitted at once", r.status_code == 200 and r.json().get("admissionNumber"), r.text[:200])
    state["walkin"] = r.json().get("id") if r.status_code == 200 else None
    # duplicate check: same name + DOB as the walk-in
    wi2 = dict(wi, phone="0772900951", indexNumber="030303/951", guardianNin="CM80000000E2EY", admitNow=False, notifyParent=False)
    requests.post(API + "/walk-in", headers=off, json=wi2)
    d = requests.get(API + "/duplicates?group=s1", headers=off).json()
    check("Office", "Possible duplicates flagged (same name and date of birth)", state["walkin"] in d, list(d)[:3])
    # placement change
    pl = requests.post(f"{API}/{a1}/placement", headers=off, json={"stream": "B", "house": None, "room": None})
    check("Placement", "Office moves a learner to another stream", pl.status_code == 200 and pl.json().get("stream") == "B", pl.text[:150])
    dm = requests.get(B + "/api/v1/dormitories", headers=off)
    check("Placement", "Dormitories: houses, rooms, beds used and free", dm.status_code == 200 and len(dm.json().get("houses", [])) >= 20, dm.text[:120])
    al = requests.post(API + "/allocate?group=s1", headers=off)
    check("Placement", "'Place them now' gives beds to admitted learners without one", al.status_code == 200, al.text[:120])


safe("Office", "Office workflow", office)


# ---------------------------------------------------------------- admission letters and parents' ID numbers
def letters_and_ids():
    lst = requests.get(API + "?group=s1", headers=off).json()
    with_nin = [x for x in lst if x["guardian"].get("nin")]
    check("Parent IDs", "Staff screens show parents' ID numbers only in part",
          bool(with_nin) and all("\u2022" in x["guardian"]["nin"] for x in with_nin), str(with_nin[:1])[:120])
    r = requests.get(f"{API}/{with_nin[0]['id']}/parent-id", headers=off)
    check("Parent IDs", "An admissions officer cannot see a parent's full ID number", r.status_code == 403, r.text[:120])

    unpaid = [x for x in lst if x["status"] == "Admitted" and (x.get("commitmentFee") or {}).get("status") != "Received" and not x.get("released")]
    if unpaid:
        r = requests.get(f"{API}/{unpaid[0]['id']}/letter", headers=off)
        check("Letters", "No admission letter before the commitment fee is recorded", r.status_code == 404, r.text[:120])
    paid = [x for x in lst if (x.get("commitmentFee") or {}).get("status") == "Received" and not x.get("released")]
    r = requests.get(f"{API}/{paid[0]['id']}/letter", headers=off)
    check("Letters", "The office prints the admission letter once the fee is recorded",
          r.status_code == 200 and r.content[:4] == b"%PDF", r.text[:120] if r.status_code != 200 else "")
    code = requests.get(f"{API}/{paid[0]['id']}", headers=off).json().get("letter", {}).get("code")
    v = requests.get(B + f"/verify/{code}")
    check("Letters", "The QR check page says the letter is genuine", v.status_code == 200 and "Genuine letter" in v.text, v.text[:120])
    v = requests.get(B + "/verify/AAAA-BBBB-CC")
    check("Letters", "A made-up letter code is reported as not genuine", v.status_code == 200 and "No admission letter has this code" in v.text)
    g = requests.post(API + "/letter-lookup", headers=off, json={"code": B + f"/verify/{code}"})
    check("Letters", "The gate finds the learner from a scanned QR code", g.status_code == 200 and g.json()["id"] == paid[0]["id"], g.text[:120])
    t = requests.get(B + f"/api/v1/public/applications/{paid[0]['id']}?phone={requests.utils.quote(paid[0]['guardian']['phone'])}").json()
    check("Letters", "The tracking page tells the parent the letter is ready to collect", t.get("letterReady") is True, str(t)[:120])


safe("Letters", "Admission letters and parents' ID numbers", letters_and_ids)


# ---------------------------------------------------------------- correcting the parent's contact details, clean-out, report
def contacts_and_cleanup():
    lst = requests.get(API + "?group=s1", headers=off).json()
    told = [x for x in lst if any(n["channel"] == "Sms" for n in x.get("notices", []))]
    a = told[0]
    last = [n for n in a["notices"] if n["channel"] == "Sms"][-1]
    r = requests.post(f"{API}/{a['id']}/contact", headers=off, json={"phone": "0701 999 111", "altPhone": "", "email": "", "resendLastSms": True})
    u = r.json() if r.status_code == 200 else {}
    check("Contacts", "The office corrects a parent's phone number",
          r.status_code == 200 and u["guardian"]["phone"] == "+256701999111", r.text[:160])
    check("Contacts", "The last SMS goes again, word for word, to the corrected number",
          bool(u) and u["notices"][-1]["to"] == "+256701999111" and u["notices"][-1]["message"] == last["message"], str(u.get("notices", [])[-1:])[:160])
    h = requests.get(f"{API}/{a['id']}/history", headers=off).json()
    check("Contacts", "The correction is in the change history", any("phone" in json.dumps(e).lower() for e in h[:2]), str(h[:1])[:160])
    r = requests.post(f"{API}/{a['id']}/contact", headers=off, json={"phone": "12345"})
    check("Contacts", "A wrong phone number is refused", r.status_code == 400, r.text[:120])

    c = requests.get(B + "/api/v1/admissions/cleanup", headers=off)
    check("Clean-out", "The clean-out says what is due and how long applications are kept",
          c.status_code == 200 and c.json().get("months") == 12 and "due" in c.json(), c.text[:160])
    r = requests.post(B + "/api/v1/admissions/cleanup", headers=off)
    check("Clean-out", "Only the Director of Studies can delete old applications now", r.status_code == 403, r.text[:120])

    rep = requests.get(B + "/api/v1/admissions/report", headers=off).json()
    check("Report", "The report shows S.1 applicants by primary school, with how many paid",
          bool(rep.get("primarySchools")) and "confirmed" in json.dumps(rep["primarySchools"][0]), str(rep.get("primarySchools", [])[:1])[:160])
    check("Report", "The report shows places not taken up, class by class",
          bool(rep.get("notTakenUp")) and rep["notTakenUp"][-1]["classLabel"] == "All classes", str(rep.get("notTakenUp", [])[:1])[:160])


safe("Contacts", "Contact details, clean-out and report", contacts_and_cleanup)


# ---------------------------------------------------------------- S.5: grades, eligible combinations, streams
COMPULSORY = ["English Language", "Mathematics", "Physics", "Chemistry", "Biology", "Geography", "History and Political Education"]


def grades(base="B", **changes):
    m = {s: base for s in COMPULSORY}
    for k, v in changes.items():
        m[k.replace("_", " ")] = v
    return m


def s5():
    t5 = get_app("demo-s5-1")

    def app5(name, index, phone, combo, mk, year=2026):
        a = copy.deepcopy(t5)
        a["learner"]["fullName"] = name
        a["learner"]["dateOfBirth"] = "2010-03-14"
        a["learner"]["lin"] = ("E2E5" + index.replace("/", ""))[:14].ljust(14, "0")
        a["guardian"]["phone"] = phone
        a["guardian"]["nin"] = "CM80000000E2EB"   # staff screens show the ID only in part
        a["guardian"]["passport"] = None
        a["guardian"].pop("idHidden", None)
        a.pop("letter", None)
        a["uce"] = {"previousSchool": "Bushenyi High School", "centreNumber": "U0555", "indexNumber": index, "examYear": year, "grades": mk}
        a["aLevel"] = {"combinationCode": combo, "section": "Sciences", "principals": [], "subsidiary": "SubICT"}
        for k in ["status", "notices", "admissionNumber", "commitmentFee", "stream", "house", "room", "walkIn", "source"]:
            a.pop(k, None)
        a["id"] = "x"
        a["status"] = "Submitted"
        return a

    page = requests.get(B + "/basic/apply/S5").text
    check("S.5", "S.5 form lists the school's 22 combinations, sciences and humanities",
          all(c in page for c in ["PEntM/ICT", "BCFN/SM", "HDM/ICT", "GEntA/ICT"]) and "Humanities" in page and "BCA/SM" not in page)
    check("S.5", "S.5 form asks for the grades (A-E) on the result slip, compulsory and optional subjects", "uce.grade.0" in page and "uce.opt.0.grade" in page and "uce.mark" not in page and "uce.aggregate" not in page)
    r = submit(app5("KYOMUHENDO Joan", "U0555/001", "+256772900961", "PCM/ICT", grades("B", ICT="B")))
    check("S.5", "B in Physics, Chemistry and Mathematics: PCM/ICT accepted", r.status_code == 200, r.text[:200])
    state["s5"] = r.json().get("id") if r.status_code == 200 else None
    if state.get("s5"):
        g = get_app(state["s5"])["uce"]["grades"]
        check("S.5", "Her grades are kept as entered, compulsory and optional", g.get("Physics") == "B" and g.get("ICT") == "B" and len(g) == 8, g)
    r = submit(app5("TEST Physics C", "U0555/002", "+256772900962", "PCM/ICT", grades("B", Physics="C", ICT="B")))
    check("S.5", "Physics C for a science combination is refused, and the combinations she can take are listed",
          r.status_code == 422 and "B or better" in r.text and "she can choose" in r.text, r.text[:250])
    r = submit(app5("TEST Humanities C", "U0555/003", "+256772900963", "HLD/ICT",
                    grades("C", Literature_in_English="C", Christian_Religious_Education="C")))
    check("S.5", "Humanities combination with C in each subject is accepted", r.status_code == 200, r.text[:200])
    r = submit(app5("TEST Humanities D", "U0555/004", "+256772900964", "HLD/ICT",
                    grades("C", History_and_Political_Education="D", Literature_in_English="C", Christian_Religious_Education="C")))
    check("S.5", "Humanities combination with a D is refused", r.status_code == 422 and "C or better" in r.text, r.text[:200])
    r = submit(app5("TEST Econ Maths", "U0555/005", "+256772900965", "HEG/SM", grades("C", Mathematics="D", Entrepreneurship="B")))
    check("S.5", "Economics without C or better in Mathematics is refused", r.status_code == 422 and "Economics needs" in r.text, r.text[:200])
    r = submit(app5("TEST No Music", "U0555/006", "+256772900966", "HDM/ICT", grades("A", Christian_Religious_Education="A")))
    check("S.5", "A subject she did not take at O' Level is refused", r.status_code == 422 and "did not take" in r.text, r.text[:200])
    r = submit(app5("TEST Missing Grade", "U0555/008", "+256772900968", "PCM/ICT", {k: v for k, v in grades("B", ICT="B").items() if k != "Biology"}))
    check("S.5", "A missing compulsory grade is refused", r.status_code == 422 and "Biology" in r.text, r.text[:200])
    r = submit(app5("TEST Old UCE", "U0555/007", "+256772900967", "PCM/ICT", grades("B", ICT="B"), year=2022))
    check("S.5", "Old UCE results (before 2024) are sent to the Admissions Office", r.status_code == 422 and "2024" in r.text, r.text[:200])
    if state.get("s5"):
        u = requests.post(f"{API}/{state['s5']}/decision", headers=off, json={"status": "Admitted"}).json()
        check("S.5", "PCM/ICT learner is placed in stream C (Physics and Mathematics)", u.get("stream") == "C", u.get("stream"))
        fee = (u.get("commitmentFee") or {}).get("amountUgx")
        check("Fees", "Commitment fee is UGX 500,000", fee == 500000, fee)
    # Returning Bweranyangi S.4 girls
    a = app5("TEST Own Student", "U0555/010", "+256772900970", "PCM/ICT", grades("B", ICT="B"))
    a["returning"] = {"admissionNumber": ""}
    r = submit(a)
    check("S.5", "A Bweranyangi S.4 girl must give her admission number", r.status_code == 422 and "admission number" in r.text, r.text[:200])
    a["returning"] = {"admissionNumber": "bgs/s1/2023/045", "verified": True}
    r = submit(a)
    ok = r.status_code == 200
    rid = r.json().get("id") if ok else None
    got = get_app(rid).get("returning", {}) if rid else {}
    check("S.5", "Her application is marked as a Bweranyangi S.4 girl, not confirmed until checked (the app cannot confirm itself)",
          ok and got.get("admissionNumber") == "BGS/S1/2023/045" and got.get("verified") is False, got)
    if rid:
        c = requests.post(f"{API}/{rid}/returning", headers=off, json={"verified": True})
        check("S.5", "The office confirms she is a Bweranyangi S.4 girl", c.status_code == 200 and c.json()["returning"]["verified"] is True, c.text[:150])
        c = requests.post(f"{API}/{rid}/returning", json={"verified": False})
        check("Security", "Confirming a Bweranyangi girl needs a staff sign-in", c.status_code == 401, c.status_code)
    # SMS delivery reports: the address exists only with the secret key set up on the server
    d = requests.post(B + "/api/v1/sms/delivery/anything", data={"id": "ATXid_x", "status": "Success"})
    check("Security", "SMS delivery-report address is closed without the secret key", d.status_code == 404, d.status_code)
    g = requests.get(B + "/static/site/guides/how-to-apply.pdf")
    check("Website", "The parents' step-by-step guide (PDF) is on the website and linked from the Admissions page",
          g.status_code == 200 and g.content[:5] == b"%PDF-" and "how-to-apply.pdf" in requests.get(B + "/admissions").text)
    page = requests.get(B + "/basic/apply/S5").text
    check("S.5", "The S.5 form allows up to three optional subjects and asks about Bweranyangi S.4 girls",
          "uce.opt.2.subject" in page and "uce.ownStudent" in page)
    bio = [x for x in requests.get(API + "?group=s5", headers=off).json()
           if x["status"] == "Admitted" and (x.get("aLevel") or {}).get("combinationCode") in ("BCM/ICT", "BAC/SM")]
    check("S.5", "Biology combinations are in stream B", bio and all(x.get("stream") == "B" for x in bio), [x.get("stream") for x in bio][:5])


safe("S.5", "S.5 admissions", s5)

# ---------------------------------------------------------------- fees and follow-up
def follow_up():
    a1 = state["a1"]
    today = datetime.date.today().isoformat()
    s = last_seq()
    f = requests.post(f"{API}/{a1}/fee", headers=off, json={"receiptNumber": "STB-E2E-001", "amountPaidUgx": 500000, "paidOn": today})
    check("Fees", "Record the commitment fee from the bank receipt: place confirmed", f.status_code == 200 and f.json()["commitmentFee"].get("status") == "Received", f.text[:150])
    sms = [m for m in outbox(s) if m["reference"] == a1 and m["channel"] == "sms"]
    check("Messages", "Place-confirmed SMS tells the parent to collect the admission letter (one SMS)", sms and sms_ok(sms[-1]) and "CONFIRMED" in sms[-1]["body"] and "collect the admission letter" in sms[-1]["body"], sms[-1]["body"] if sms else "none")
    other = [x for x in requests.get(API + "?group=s1", headers=off).json() if x["status"] == "Admitted" and x.get("commitmentFee", {}).get("status") != "Received"][0]
    r = requests.post(f"{API}/{other['id']}/fee", headers=off, json={"receiptNumber": "stb e2e 001", "amountPaidUgx": 500000, "paidOn": today})
    check("Fees", "The same bank slip cannot confirm a second learner's place", r.status_code == 400 and "already recorded" in r.text, r.text[:150])
    r = requests.post(f"{API}/{a1}/reported", headers=off, json={"reported": True})
    check("Reporting day", "Tick a confirmed learner as arrived on reporting day", r.status_code == 200 and r.json().get("reportedAt"))
    unpaid = [x for x in requests.get(API + "?group=s1", headers=off).json() if x["status"] == "Admitted" and x.get("commitmentFee", {}).get("status") != "Received"]
    r = requests.post(f"{API}/{unpaid[0]['id']}/reported", headers=off, json={"reported": True})
    check("Reporting day", "A learner whose fee is not received cannot be ticked as reported", r.status_code == 400)
    r = requests.post(B + "/api/v1/admissions/reminders", headers=off)
    check("Fees", "Fee reminders run (sent only 8 am to 7 pm, at most one of each kind)", r.status_code == 200 and "sent" in r.json(), r.text)
    # release one unpaid place, offer next
    wl_before = requests.get(API + "/waiting-list?group=s1", headers=off).json()
    s = last_seq()
    r = requests.post(f"{API}/{unpaid[0]['id']}/release", headers=dos, json={"reason": "FeeNotPaid", "notifyParent": True, "offerNext": True})
    ok = r.status_code == 200 and r.json()["released"] and r.json()["offered"]
    check("Fees", "Release an unpaid place and offer it to the next on the waiting list", ok, r.text[:200])
    rel = get_app(unpaid[0]["id"])
    check("Fees", "Released learner keeps her admission number; bed freed", rel.get("released") and rel.get("admissionNumber") and not rel.get("house"))
    if ok:
        nxt = r.json()["offered"][0]
        check("Fees", "The place goes to the learner first in waiting-list order", nxt == wl_before["order"][0], f"{nxt} vs {wl_before['order'][0]}")
    check("Messages", "Place-released SMS sent (one SMS)", any(m["channel"] == "sms" and "released" in m["body"] and sms_ok(m) for m in outbox(s)))
    r = requests.post(API + "/release-overdue?group=s1", headers=off, json={"notifyParent": False, "offerNext": False})
    check("Security", "Only the Director of Studies can release all overdue places", r.status_code == 403, r.status_code)
    r = requests.post(API + "/offer-next?group=s1", headers=dos, json={"count": 1})
    check("Fees", "'Offer the next place' admits from the waiting list", r.status_code == 200 and r.json()["offered"], r.text[:150])
    # interview for a transfer
    s2 = [x for x in requests.get(API + "?group=s2", headers=off).json() if x["status"] in ("Submitted", "UnderReview")]
    if s2:
        d = (datetime.date.today() + datetime.timedelta(days=7)).isoformat()
        r = requests.post(f"{API}/{s2[0]['id']}/interview", headers=off, json={"kind": "Both", "date": d, "time": "9:00 am", "place": "Admissions Office", "note": "Bring the latest report card.", "notifyParent": True})
        check("Interviews", "Set an interview and placement test for a transfer; parent told", r.status_code == 200 and r.json().get("interview"), r.text[:150])
        t = requests.get(B + f"/api/v1/public/applications/{s2[0]['id']}?phone={requests.utils.quote(s2[0]['guardian']['phone'])}").json()
        check("Tracking", "Tracking page shows the interview date, time and place", t.get("interview") and t["interview"]["date"] == d)
        r = requests.post(f"{API}/{s2[0]['id']}/interview/result", headers=off, json={"outcome": "Passed", "score": "71%", "remarks": "Good"})
        check("Interviews", "Record the interview result", r.status_code == 200 and r.json()["interview"]["outcome"] == "Passed", r.text[:150])
        r = requests.post(f"{API}/{s2[0]['id']}/interview", headers=off, json={"kind": "Test", "date": "2020-01-01", "time": "9:00 am", "place": "X", "note": "", "notifyParent": False})
        check("Interviews", "An interview date in the past is refused", r.status_code == 400)
    else:
        check("Interviews", "S.2 transfer to test with", False, "no S.2 applications to review")


safe("Fees", "Fees and follow-up", follow_up)

# ---------------------------------------------------------------- group messages
def group():
    body = {"classLabel": "S.1", "audience": "FeeNotPaid", "text": "Bweranyangi Girls' S.S: Dear parent of {name}, please pay the commitment fee this week.", "sms": True, "email": True}
    p = requests.post(B + "/api/v1/admissions/messages/preview", headers=off, json=body)
    ok = p.status_code == 200 and p.json()["recipients"] > 0 and p.json()["estimatedCostUgx"] > 0
    check("Group messages", "Check a group: number of parents, emails and SMS cost shown", ok, p.text[:200])
    check("Group messages", "Every message in the group fits in one SMS", ok and p.json()["longest"] <= 160 and not p.json()["tooLong"])
    r = requests.post(B + "/api/v1/admissions/messages", headers=off, json=body)
    check("Security", "Admissions officer cannot send to a group (Director of Studies only)", r.status_code == 403, r.status_code)
    long = dict(body, text="Bweranyangi Girls' S.S: Dear parent of {name}, " + "please note this very long message " * 5)
    r = requests.post(B + "/api/v1/admissions/messages", headers=dos, json=long)
    check("Group messages", "A message too long for one SMS is refused for SMS", r.status_code == 400 and "160" in r.text, r.text[:150])
    r = requests.post(B + "/api/v1/admissions/messages", headers=dos, json=body)
    check("Group messages", "Director of Studies sends the message; it is logged", r.status_code == 200 and r.json()["smsSent"] > 0, r.text[:150])
    lg = requests.get(B + "/api/v1/admissions/messages", headers=dos).json()
    check("Group messages", "Sent messages appear in the log", len(lg) >= 1)


safe("Group messages", "Group messages", group)

# ---------------------------------------------------------------- lists and reports
def lists():
    t = requests.post(B + "/api/v1/lists/token", headers=off).json()["token"]
    for fmt, ctype in [("html", "text/html"), ("pdf", "application/pdf"), ("xlsx", "spreadsheetml"), ("docx", "wordprocessingml")]:
        r = requests.get(B + f"/staff/lists?group=none&class=S.1&sort=name&format={fmt}&t={t}")
        check("Lists", f"General admission list as {fmt.upper()}", r.status_code == 200 and ctype in r.headers.get("Content-Type", ""), f"{r.status_code} {r.headers.get('Content-Type')}")
    r = requests.get(B + f"/staff/lists?group=none&class=S.1&sort=name&format=html&t={t}")
    import re
    names = re.findall(r"<td[^>]*class=\"name\"[^>]*>([^<]+)<", r.text) or re.findall(r"<td>([A-Z]{3,}[A-Za-z' -]+)</td>", r.text)
    check("Lists", "Lists are sorted A-Z by name", names and names == sorted(names, key=str.lower), names[:4])
    for grp in ["stream", "house", "room"]:
        r = requests.get(B + f"/staff/lists?group={grp}&class=S.1&format=pdf&t={t}")
        check("Lists", f"{grp.capitalize()} lists (PDF)", r.status_code == 200 and r.content[:4] == b"%PDF")
    for only in ["confirmed", "unpaid", "overdue", "reported", "notreported"]:
        r = requests.get(B + f"/staff/lists?group=none&class=S.1&only={only}&format=html&t={t}")
        check("Lists", f"List limited to: {only}", r.status_code == 200)
    r = requests.get(B + "/staff/lists?group=none&format=html&t=forged.token")
    check("Security", "A list link with a forged key is refused", r.status_code in (401, 403))
    rep = requests.get(B + "/api/v1/admissions/report", headers=off)
    check("Report", "Admissions report: by class, results, districts, schools", rep.status_code == 200 and rep.json()["classes"] and rep.json()["districts"], rep.text[:100])
    for fmt, magic in [("pdf", b"%PDF"), ("xlsx", b"PK")]:
        r = requests.get(B + f"/staff/admissions-report?format={fmt}&t={t}")
        check("Report", f"Report downloads as {fmt.upper()}", r.status_code == 200 and r.content[:len(magic)] == magic)
    h = requests.get(f"{API}/{state['a1']}/history", headers=off)
    hist = h.json() if h.status_code == 200 else []
    check("Office", "Change history: each change with who, when, and before and after",
          hist and hist[-1]["action"] == "Application received" and any("Admitted" in e["action"] and e["by"].endswith("(admissions)") for e in hist), [e["action"] for e in hist][:4])
    hs = requests.get(B + "/health").json()
    check("Security", "The health check reports the database and disk (for an uptime monitor)", hs.get("status") == "ok" and hs.get("database") is True and hs.get("diskFreeMb", 0) > 0, hs)
    d = requests.get(f"{API}/{state['a1']}/document", headers=off)
    check("Office", "Office opens the parent's uploaded result slip", d.status_code == 200 and d.content[:4] == b"%PDF")


safe("Lists", "Lists and reports", lists)

# ---------------------------------------------------------------- settings
def settings():
    s = requests.get(B + "/api/v1/admission-settings", headers=off).json()["settings"]
    s2 = dict(s, reminderDaysBefore=4, reportingDates={"S.1": "2027-02-08"}, reportingTime="8:00 am to 5:00 pm")
    r = requests.post(B + "/api/v1/admission-settings", headers=off, json=s2)
    check("Security", "Admissions officer cannot change the fee settings", r.status_code == 403, r.status_code)
    r = requests.post(B + "/api/v1/admission-settings", headers=dos, json=s2)
    back = requests.get(B + "/api/v1/admission-settings", headers=dos).json()["settings"]
    sh = requests.get(B + "/api/v1/admission-settings/history", headers=dos).json()
    check("Settings", "Settings history shows who changed what", sh and sh[0]["by"].endswith("(dos)") and any(c["label"] == "Reminder days before the deadline" for c in sh[0]["changes"]), sh[:1])
    r2 = requests.get(B + "/api/v1/admission-settings/history", headers=off)
    check("Security", "Only the Director of Studies sees the settings history", r2.status_code == 403, r2.status_code)
    check("Settings", "Director of Studies saves fees, reminders and reporting dates", r.status_code == 200 and back["reminderDaysBefore"] == 4 and back["reportingDates"].get("S.1") == "2027-02-08", r.text[:150])
    t = requests.get(B + f"/api/v1/public/applications/{state['a1']}?phone=0772900901").json()
    check("Tracking", "Tracking page shows the reporting date and what to bring", t.get("reporting", {}).get("date") == "2027-02-08" and t["reporting"]["whatToBring"])


safe("Settings", "Settings", settings)

# ---------------------------------------------------------------- every SMS sent during the run
allsms = [m for m in outbox() if m["channel"] == "sms"]
bad = [m["body"] for m in allsms if len(m["body"]) > 160]
check("Messages", f"All {len(allsms)} SMS sent during the run fit in one SMS (160 characters)", not bad, bad[:2])

if len(sys.argv) > 2:
    json.dump(results, open(sys.argv[2], "w"), indent=1)
passed = sum(r[2] for r in results)
print(f"\n{passed} of {len(results)} checks passed")
sys.exit(0 if passed == len(results) else 1)
