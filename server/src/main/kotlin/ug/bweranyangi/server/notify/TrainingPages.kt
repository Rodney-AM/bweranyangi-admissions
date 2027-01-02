package ug.bweranyangi.server.notify

import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.host
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.serialization.builtins.ListSerializer
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.school.School

/**
 * Demo and training copies only: participants' phones as message inboxes.
 *
 * - /training           each participant opens it on their own phone (scan the QR code), types name, phone and email
 * - /training/inbox     that phone's inbox: every SMS and email the system sends to that number or address, within
 *                       seconds; with an SMS or mail account set up, the real SMS and email arrive too
 * - /training/people    for the trainer's screen: the QR code to join, who has joined, remove someone
 */
fun Route.trainingPages(roster: TrainingRoster, port: Int, publicUrl: String, realSms: () -> Boolean, realEmail: () -> Boolean) {
    get("/training") {
        if (roster.find(call.request.cookies[COOKIE]) != null) return@get call.respondRedirect("/training/inbox")
        call.html(joinPage(null, "", "", ""))
    }
    post("/training/join") {
        val p = call.receiveParameters()
        val name = p["name"].orEmpty()
        val phone = p["phone"].orEmpty()
        val email = p["email"].orEmpty()
        roster.join(name, phone, email).fold(
            onSuccess = { person ->
                call.response.cookies.append(Cookie(COOKIE, person.id, maxAge = 60 * 60 * 24 * 30, path = "/training", httpOnly = true, extensions = mapOf("SameSite" to "Lax")))
                call.respondRedirect("/training/inbox")
            },
            onFailure = { call.html(joinPage(it.message, name, phone, email), HttpStatusCode.BadRequest) },
        )
    }
    get("/training/inbox") {
        val me = roster.find(call.request.cookies[COOKIE]) ?: return@get call.respondRedirect("/training")
        call.html(inboxPage(me, realSms(), realEmail()))
    }
    get("/training/inbox.json") {
        val me = roster.find(call.request.cookies[COOKIE]) ?: return@get call.respond(HttpStatusCode.Unauthorized)
        val after = call.request.queryParameters["after"]?.toLongOrNull() ?: 0
        val mine = DemoOutbox.list(after).filter { it.to == me.phone || (me.email != null && it.to.equals(me.email, ignoreCase = true)) }
        call.respondText(BwerasJson.encodeToString(ListSerializer(DemoOutbox.Message.serializer()), mine), ContentType.Application.Json)
    }
    post("/training/leave") {
        roster.find(call.request.cookies[COOKIE])?.let { roster.remove(it.id) }
        call.response.cookies.append(Cookie(COOKIE, "", maxAge = 0, path = "/training"))
        call.respondRedirect("/training")
    }
    get("/training/people") {
        call.html(peoplePage(roster.list(), joinUrl(call, port, publicUrl), realSms(), realEmail()))
    }
    get("/training/qr.png") {
        call.respondBytes(ug.bweranyangi.server.admissions.AdmissionLetters.qrPng(joinUrl(call, port, publicUrl), 480), ContentType.Image.PNG)
    }
    post("/training/people/{id}/remove") {
        roster.remove(call.parameters["id"].orEmpty())
        call.respondRedirect("/training/people")
    }
    post("/training/people/clear") {
        roster.clear()
        call.respondRedirect("/training/people")
    }
}

private const val COOKIE = "bwtrain"

private suspend fun ApplicationCall.html(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
    respondText(body, ContentType.Text.Html.withParameter("charset", "utf-8"), status)

/** The address phones on the same Wi-Fi open: this computer's network address when the page was opened on it */
private fun joinUrl(call: ApplicationCall, port: Int, publicUrl: String): String {
    // start-training.bat sets PUBLIC_URL to this computer's Wi-Fi address
    val public = publicUrl.trimEnd('/')
    if (!public.contains("localhost") && !public.contains("127.0.0.1")) return "$public/training"
    val host = call.request.host()
    val usable = host != "localhost" && host != "127.0.0.1" && host != "0.0.0.0"
    val h = if (usable) host else lanAddress() ?: host
    val p = call.request.local.serverPort.takeIf { it > 0 } ?: port
    val scheme = call.request.local.scheme
    val defaultPort = (scheme == "http" && p == 80) || (scheme == "https" && p == 443)
    val forwarded = call.request.headers["X-Forwarded-Proto"]
    return if (forwarded != null) "$forwarded://$host/training"
    else "$scheme://$h${if (defaultPort) "" else ":$p"}/training"
}

/** This computer's address on the local network (Wi-Fi or cable), e.g. 192.168.1.23 */
fun lanAddress(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual && !it.name.startsWith("docker") && !it.displayName.contains("VirtualBox", true) && !it.displayName.contains("VMware", true) && !it.displayName.contains("Hyper-V", true) }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .filter { it.isSiteLocalAddress }
        .sortedBy { a -> if (a.hostAddress.startsWith("192.168.")) 0 else if (a.hostAddress.startsWith("10.")) 1 else 2 }
        .firstOrNull()?.hostAddress
}.getOrNull()

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private val HEAD = """
<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<style>
  :root { --navy:#0b2559; --gold:#c9a227; --crimson:#9b1b30; --bg:#eef1f6; --muted:#5b6475; }
  * { box-sizing:border-box; }
  body { margin:0; font-family:"Segoe UI", Roboto, Arial, sans-serif; background:var(--bg); color:#111; }
  header { background:var(--navy); color:#fff; padding:14px 16px; display:flex; gap:12px; align-items:center; }
  header img { width:38px; height:38px; }
  header h1 { font-size:17px; margin:0; } header p { margin:2px 0 0; font-size:13px; opacity:.85; }
  main { max-width:560px; margin:0 auto; padding:16px; }
  label { display:block; font-weight:600; font-size:15px; margin:14px 0 6px; }
  input { width:100%; font-size:17px; padding:12px; border:1px solid #b9c0cc; border-radius:10px; background:#fff; }
  button, .btn { font-size:16px; border:0; border-radius:10px; padding:12px 18px; background:var(--navy); color:#fff; font-weight:600; cursor:pointer; text-decoration:none; display:inline-block; }
  .err { background:#fde8eb; color:var(--crimson); padding:10px 12px; border-radius:10px; margin-top:12px; }
  .hint { color:var(--muted); font-size:13px; margin-top:6px; }
  .card { background:#fff; border-radius:14px; padding:14px; margin:10px 0; box-shadow:0 1px 2px rgba(0,0,0,.08); }
  .pill { display:inline-block; font-size:12px; padding:3px 9px; border-radius:99px; background:#e3e7ef; color:var(--navy); margin-right:6px; }
  .on { background:#dff3e6; color:#14532d; }
</style>
"""

private fun header(sub: String) = """<header><img src="/static/brand/badge.png" alt=""><div><h1>${esc(School.SHORT_NAME)} - staff training</h1><p>${esc(sub)}</p></div></header>"""

private fun joinPage(error: String?, name: String, phone: String, email: String) = """
<!doctype html><html lang="en"><head>$HEAD<title>Join the training</title></head><body>
${header("Messages to your phone")}
<main>
<p>Type your details. During the training, every SMS and email the system sends to your number or email shows on this phone.</p>
<form method="post" action="/training/join">
<label for="name">Your name</label><input id="name" name="name" value="${esc(name)}" autocomplete="name" required>
<label for="phone">Your phone number</label><input id="phone" name="phone" value="${esc(phone)}" inputmode="tel" autocomplete="tel" placeholder="0772 123456" required>
<label for="email">Your email (optional)</label><input id="email" name="email" value="${esc(email)}" inputmode="email" autocomplete="email" placeholder="name@example.com">
<p class="hint">Use this same phone number and email as the parent's when you fill in a practice application.</p>
${error?.let { "<div class=\"err\">${esc(it)}</div>" } ?: ""}
<p><button type="submit">Join</button></p>
</form>
</main></body></html>
"""

private fun inboxPage(me: TrainingRoster.Person, realSms: Boolean, realEmail: Boolean) = """
<!doctype html><html lang="en"><head>$HEAD<title>My messages</title>
<style>
  .sms { background:#fff; border-radius:16px 16px 16px 4px; padding:12px 14px; margin:10px 0; max-width:92%; box-shadow:0 1px 2px rgba(0,0,0,.08); white-space:pre-wrap; font-size:15px; }
  .meta { font-size:12px; color:var(--muted); margin-bottom:4px; }
  .email { border-left:4px solid var(--gold); }
  .email a { color:var(--navy); font-weight:600; }
  .new { animation: pop .6s ease-out; } @keyframes pop { from { transform:scale(.96); background:#fff7d6; } }
  #empty { color:var(--muted); text-align:center; margin:40px 0; }
</style></head><body>
${header(me.name + " - " + me.phone + (me.email?.let { " - $it" } ?: ""))}
<main>
<p><span class="pill ${if (realSms) "on" else ""}">${if (realSms) "Real SMS: on" else "SMS: shown here only"}</span><span class="pill ${if (realEmail) "on" else ""}">${if (realEmail) "Real email: on" else "Email: shown here only"}</span></p>
<div id="list"></div>
<p id="empty">No messages yet. Fill in a practice application with this phone number as the parent's.</p>
<form method="post" action="/training/leave" style="margin-top:30px"><button type="submit" style="background:#6b7280">Leave the training</button></form>
</main>
<script>
let after = 0, first = true;
const list = document.getElementById('list');
function esc(s) { return (s || '').replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c])); }
function when(iso) { const d = new Date(iso); return d.toLocaleDateString([], {day:'numeric', month:'short'}) + ', ' + d.toLocaleTimeString([], {hour:'2-digit', minute:'2-digit'}); }
async function poll() {
  try {
    const r = await fetch('/training/inbox.json?after=' + after, {cache: 'no-store'});
    if (r.status === 401) { location.href = '/training'; return; }
    const msgs = await r.json();
    for (const m of msgs) {
      after = Math.max(after, m.seq);
      const el = document.createElement('div');
      const realNote = m.real ? (m.realError ? ' - real copy NOT sent: ' + esc(m.realError) : ' - real copy sent') : '';
      if (m.channel === 'sms') {
        el.className = 'sms' + (first ? '' : ' new');
        el.innerHTML = '<div class="meta">SMS - ' + esc(m.kind) + ' - ' + when(m.at) + realNote + '</div>' + esc(m.body);
      } else {
        el.className = 'card email' + (first ? '' : ' new');
        el.innerHTML = '<div class="meta">Email - ' + esc(m.kind) + ' - ' + when(m.at) + realNote + '</div><a href="/demo/messages/email/' + m.seq + '" target="_blank">' + esc(m.subject) + '</a>';
      }
      list.prepend(el);
      document.getElementById('empty').style.display = 'none';
    }
    if (msgs.length && !first && navigator.vibrate) navigator.vibrate(200);
    first = false;
  } catch (e) {}
  setTimeout(poll, 3000);
}
poll();
</script>
</body></html>
"""

private fun peoplePage(people: List<TrainingRoster.Person>, joinUrl: String, realSms: Boolean, realEmail: Boolean) = """
<!doctype html><html lang="en"><head>$HEAD<title>Training phones</title><meta http-equiv="refresh" content="10"></head><body>
${header("Participants' phones")}
<main style="max-width:900px">
<div style="display:flex;gap:24px;flex-wrap:wrap;align-items:flex-start">
<div class="card" style="text-align:center">
<img src="/training/qr.png" alt="QR code to join the training" width="240" height="240">
<p style="font-size:20px;font-weight:700;margin:8px 0">${esc(joinUrl)}</p>
<p class="hint">Scan with the phone's camera, or type the address. Phones must be on the same Wi-Fi as this computer.</p>
</div>
<div style="flex:1;min-width:280px">
<p><span class="pill ${if (realSms) "on" else ""}">${if (realSms) "Real SMS: on (participants only)" else "Real SMS: off - shown on the phones' pages"}</span>
<span class="pill ${if (realEmail) "on" else ""}">${if (realEmail) "Real email: on (participants only)" else "Real email: off - shown on the phones' pages"}</span></p>
<h2 style="font-size:18px">${people.size} joined</h2>
${if (people.isEmpty()) "<p class=\"hint\">Nobody yet.</p>" else people.sortedBy { it.name.lowercase() }.joinToString("") { p ->
    "<div class=\"card\" style=\"display:flex;justify-content:space-between;align-items:center;gap:10px\"><div><b>${esc(p.name)}</b><br><span class=\"hint\">${esc(p.phone)}${p.email?.let { " - " + esc(it) } ?: ""}</span></div>" +
        "<form method=\"post\" action=\"/training/people/${esc(p.id)}/remove\"><button style=\"background:#6b7280;padding:8px 12px;font-size:14px\">Remove</button></form></div>"
}}
${if (people.isNotEmpty()) "<form method=\"post\" action=\"/training/people/clear\" onsubmit=\"return confirm('Remove everyone from the training list?')\"><button style=\"background:var(--crimson)\">Remove everyone</button></form>" else ""}
<p class="hint">Real SMS and emails only ever go to the people on this list. The sample applicants' messages stay on the demo phone (<a href="/demo/messages">/demo/messages</a>).</p>
</div></div>
</main></body></html>
"""
