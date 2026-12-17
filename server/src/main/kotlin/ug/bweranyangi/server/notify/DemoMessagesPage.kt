package ug.bweranyangi.server.notify

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.builtins.ListSerializer
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.school.School

/**
 * Demo mode only: /demo/messages shows a parent's phone (SMS) and an email inbox side by side,
 * updating every two seconds, so the school can watch messages "arrive" during a presentation.
 */
fun Route.demoMessages() {
    get("/demo/messages") {
        call.respondText(PAGE, ContentType.Text.Html.withParameter("charset", "utf-8"))
    }
    get("/demo/messages.json") {
        val after = call.request.queryParameters["after"]?.toLongOrNull() ?: 0
        call.respondText(
            BwerasJson.encodeToString(ListSerializer(DemoOutbox.Message.serializer()), DemoOutbox.list(after)),
            ContentType.Application.Json,
        )
    }
    // One demo email as the parent's mail app shows it: letterhead with the badge, tables, signature
    get("/demo/messages/email/{seq}") {
        val m = call.parameters["seq"]?.toLongOrNull()?.let(DemoOutbox::find)?.takeIf { it.channel == "email" }
        if (m == null) call.respond(HttpStatusCode.NotFound)
        else call.respondText(m.html ?: "<pre style=\"font-family:Arial;white-space:pre-wrap\">" + m.body.replace("&", "&amp;").replace("<", "&lt;") + "</pre>", ContentType.Text.Html.withParameter("charset", "utf-8"))
    }
    post("/demo/messages/clear") {
        DemoOutbox.clear()
        call.respond(HttpStatusCode.NoContent)
    }
}

/** School names with the apostrophe escaped for use inside JavaScript strings */
private val JS_SHORT = School.SHORT_NAME.replace("'", "\\'")

private val PAGE = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Demo messages - ${School.SHORT_NAME}</title>
<style>
  :root { --navy:#0b2559; --gold:#c9a227; --crimson:#9b1b30; --bg:#eef1f6; --muted:#5b6475; }
  * { box-sizing: border-box; }
  body { margin:0; font-family: "Segoe UI", Arial, sans-serif; background: var(--bg); color:#111; }
  header { background: var(--navy); color:#fff; padding: 12px 20px; display:flex; align-items:center; gap:14px; flex-wrap:wrap; }
  header img { width:40px; height:40px; }
  header h1 { font-size:18px; margin:0; }
  header p { margin:0; font-size:13px; opacity:.85; }
  header .sp { flex:1; }
  header button, header select { font-size:13px; border-radius:6px; border:0; padding:7px 12px; }
  header button { background:#fff; color:var(--navy); font-weight:bold; cursor:pointer; }
  .badge { background: var(--gold); color: var(--navy); font-weight:bold; font-size:12px; padding:3px 8px; border-radius:20px; }
  main { display:grid; grid-template-columns: 400px 1fr; gap: 24px; padding: 24px; max-width: 1400px; margin: 0 auto; }
  @media (max-width: 900px) { main { grid-template-columns: 1fr; } }
  h2 { font-size:15px; color:var(--navy); margin:0 0 10px; text-transform:uppercase; letter-spacing:1px; }

  /* Phone */
  .phone { width: 360px; height: 720px; margin: 0 auto; background:#111; border-radius: 44px; padding: 14px; box-shadow: 0 18px 40px rgba(0,0,0,.25); position:relative; }
  .screen { background:#f2f2f7; height:100%; border-radius: 32px; overflow:hidden; display:flex; flex-direction:column; }
  .status { display:flex; justify-content:space-between; padding: 10px 22px 4px; font-size:12px; font-weight:600; }
  .chat-head { background:#fff; border-bottom:1px solid #ddd; padding: 8px 14px 10px; text-align:center; }
  .avatar { width:42px; height:42px; border-radius:50%; background: var(--navy); color:#fff; display:inline-flex; align-items:center; justify-content:center; font-weight:bold; }
  .chat-head .who { font-size:13px; font-weight:600; margin-top:4px; }
  .chat-head .num { font-size:11px; color:var(--muted); }
  .bubbles { flex:1; overflow-y:auto; padding: 12px; display:flex; flex-direction:column; gap: 10px; }
  .when { text-align:center; font-size:11px; color:var(--muted); }
  .bubble { background:#e5e5ea; border-radius: 18px; border-bottom-left-radius: 4px; padding: 9px 12px; font-size:13.5px; line-height:1.35; max-width: 88%; white-space: pre-wrap; word-wrap: break-word; }
  .bubble.new { animation: pop .5s ease-out; }
  @keyframes pop { from { transform: scale(.85); opacity: 0; } to { transform: scale(1); opacity: 1; } }
  .pages { font-size:10.5px; color:var(--muted); margin-top:3px; }
  .phone-pick { text-align:center; margin: 0 0 10px; }
  .phone-pick select { font-size:13px; padding:6px; border-radius:6px; }
  .empty { color: var(--muted); font-size: 13px; text-align:center; margin-top: 40px; padding: 0 20px; }

  /* Inbox */
  .mail { background:#fff; border-radius:14px; box-shadow: 0 4px 18px rgba(0,0,0,.08); display:grid; grid-template-columns: 340px 1fr; height: 720px; overflow:hidden; }
  @media (max-width: 1200px) { .mail { grid-template-columns: 1fr; height:auto; } }
  .list { border-right:1px solid #e3e6ee; overflow-y:auto; }
  .item { padding: 12px 14px; border-bottom: 1px solid #eef0f5; cursor:pointer; }
  .item:hover { background:#f6f8fc; }
  .item.sel { background:#e8edf7; }
  .item.unread .subj { font-weight:700; }
  .item .from { font-size:12px; color:var(--muted); display:flex; justify-content:space-between; }
  .item .subj { font-size:13.5px; margin-top:3px; }
  .item .to { font-size:12px; color:var(--muted); margin-top:2px; }
  .read { padding: 22px 26px; overflow-y:auto; display:flex; flex-direction:column; }
  .read iframe { flex:1; width:100%; min-height: 640px; border: 1px solid #e3e6ef; border-radius: 10px; background:#F4F3F9; }
  .read h3 { margin: 0 0 6px; font-size: 18px; color: var(--navy); }
  .meta { font-size: 12.5px; color: var(--muted); margin-bottom: 16px; line-height:1.6; }
  .letter { border-top: 3px solid var(--navy); padding-top: 14px; }
  .letter .lh { display:flex; align-items:center; gap:10px; margin-bottom: 14px; }
  .letter .lh img { width:44px; height:44px; }
  .letter .lh b { color: var(--navy); }
  .body { white-space: pre-wrap; font-size: 14px; line-height: 1.55; font-family: "Segoe UI", Arial, sans-serif; }
  .toast { position: fixed; right: 20px; bottom: 20px; background: var(--navy); color:#fff; padding: 12px 16px; border-radius: 10px; font-size: 14px; box-shadow: 0 6px 18px rgba(0,0,0,.25); opacity:0; transform: translateY(10px); transition: all .3s; max-width: 360px; }
  .toast.show { opacity:1; transform:none; }
</style>
</head>
<body>
<header>
  <img src="/static/brand/badge.png" alt="">
  <div>
    <h1>${School.SHORT_NAME} - demo messages</h1>
    <p>What parents receive by SMS and email. <b>Demo mode: nothing is really sent.</b></p>
  </div>
  <span class="badge" id="count">0 messages</span>
  <span class="sp"></span>
  <button onclick="clearAll()">Clear</button>
</header>
<main>
  <section>
    <h2>Parent's phone - SMS</h2>
    <div class="phone-pick">
      <select id="pick" onchange="follow=false; renderPhone()"><option value="">Latest message</option></select>
    </div>
    <div class="phone"><div class="screen">
      <div class="status"><span id="clock">9:41</span><span>MTN UG &nbsp;4G &nbsp;▮▮▮</span></div>
      <div class="chat-head">
        <div class="avatar">BG</div>
        <div class="who">BWERANYANGI</div>
        <div class="num" id="phoneNum">No messages yet</div>
      </div>
      <div class="bubbles" id="bubbles"><p class="empty">Submit an application or admit a learner - the SMS appears here.</p></div>
    </div></div>
  </section>
  <section>
    <h2>Parent's email inbox</h2>
    <div class="mail">
      <div class="list" id="list"><p class="empty">Emails appear here when the parent gave an email address.</p></div>
      <div class="read" id="read"><p class="empty">Select an email to read it.</p></div>
    </div>
  </section>
</main>
<div class="toast" id="toast"></div>
<script>
  let all = [], last = 0, follow = true, selected = null, firstLoad = true;
  const seen = new Set();
  const esc = s => (s || '').replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
  const time = iso => new Date(iso).toLocaleTimeString([], {hour:'2-digit', minute:'2-digit'});
  const day = iso => new Date(iso).toLocaleDateString([], {day:'numeric', month:'short'});

  async function poll() {
    try {
      const r = await fetch('/demo/messages.json?after=' + last);
      const fresh = await r.json();
      if (fresh.length) {
        all = all.concat(fresh);
        last = fresh[fresh.length - 1].seq;
        if (!firstLoad) fresh.forEach(m => toast(m));
        if (follow) selected = null;
        render();
      }
      firstLoad = false;
    } catch (e) { /* server restarting */ }
  }

  function toast(m) {
    const t = document.getElementById('toast');
    t.innerHTML = (m.channel === 'sms' ? '📱 New SMS to ' : '✉️ New email to ') + esc(m.toName) + '<br><small>' + esc(m.kind) + '</small>';
    t.classList.add('show');
    clearTimeout(t._h); t._h = setTimeout(() => t.classList.remove('show'), 3500);
  }

  function render() {
    document.getElementById('count').textContent = all.length + ' message' + (all.length === 1 ? '' : 's');
    // phone picker
    const sel = document.getElementById('pick'), cur = sel.value;
    const phones = [...new Map(all.filter(m => m.channel === 'sms').map(m => [m.to, m.toName])).entries()];
    sel.innerHTML = '<option value="">Latest message</option>' + phones.map(([n, name]) => '<option value="' + esc(n) + '">' + esc(name) + ' - ' + esc(n) + '</option>').join('');
    sel.value = follow ? '' : cur;
    renderPhone();
    renderMail();
  }

  function renderPhone() {
    const pick = document.getElementById('pick').value;
    const sms = all.filter(m => m.channel === 'sms');
    if (!pick) follow = true;
    const number = pick || (sms.length ? sms[sms.length - 1].to : null);
    const box = document.getElementById('bubbles');
    if (!number) return;
    const mine = sms.filter(m => m.to === number);
    document.getElementById('phoneNum').textContent = (mine[0] ? mine[0].toName + ' • ' : '') + number;
    box.innerHTML = mine.map(m => {
      const isNew = !seen.has('s' + m.seq); seen.add('s' + m.seq);
      const pages = m.body.length <= 160 ? 1 : Math.ceil(m.body.length / 153);
      return '<div class="when">' + day(m.at) + ', ' + time(m.at) + '</div>' +
        '<div class="bubble' + (isNew && !firstLoad ? ' new' : '') + '">' + esc(m.body) +
        '<div class="pages">' + m.body.length + ' characters • ' + pages + ' SMS page' + (pages === 1 ? '' : 's') + '</div></div>';
    }).join('');
    box.scrollTop = box.scrollHeight;
  }

  function renderMail() {
    const mails = all.filter(m => m.channel === 'email').slice().reverse();
    const list = document.getElementById('list');
    if (!mails.length) return;
    if (!selected) selected = mails[0].seq;
    list.innerHTML = mails.map(m =>
      '<div class="item' + (m.seq === selected ? ' sel' : '') + (seen.has('e' + m.seq) ? '' : ' unread') + '" onclick="openMail(' + m.seq + ')">' +
      '<div class="from"><span>${JS_SHORT} Admissions</span><span>' + time(m.at) + '</span></div>' +
      '<div class="subj">' + esc(m.subject) + '</div><div class="to">To: ' + esc(m.toName) + ' &lt;' + esc(m.to) + '&gt;</div></div>'
    ).join('');
    const m = mails.find(x => x.seq === selected);
    if (m) {
      seen.add('e' + m.seq);
      document.getElementById('read').innerHTML =
        '<h3>' + esc(m.subject) + '</h3>' +
        '<div class="meta">From: ${JS_SHORT} Admissions &lt;admissions@bweranyangigirls.sc.ug&gt;<br>To: ' + esc(m.toName) + ' &lt;' + esc(m.to) + '&gt;<br>' + day(m.at) + ', ' + time(m.at) + ' • Ref ' + esc(m.reference) + '</div>' +
        '<iframe title="Email" sandbox src="/demo/messages/email/' + m.seq + '"></iframe>';
    }
  }

  function openMail(seq) { selected = seq; follow = false; renderMail(); }

  async function clearAll() {
    await fetch('/demo/messages/clear', {method: 'POST'});
    all = []; last = 0; selected = null; seen.clear();
    document.getElementById('bubbles').innerHTML = '<p class="empty">Submit an application or admit a learner - the SMS appears here.</p>';
    document.getElementById('list').innerHTML = '<p class="empty">Emails appear here when the parent gave an email address.</p>';
    document.getElementById('read').innerHTML = '<p class="empty">Select an email to read it.</p>';
    document.getElementById('phoneNum').textContent = 'No messages yet';
    render();
  }

  setInterval(() => { document.getElementById('clock').textContent = new Date().toLocaleTimeString([], {hour:'2-digit', minute:'2-digit'}); }, 10000);
  document.getElementById('clock').textContent = new Date().toLocaleTimeString([], {hour:'2-digit', minute:'2-digit'});
  poll(); setInterval(poll, 2000);
</script>
</body>
</html>
""".trimIndent()
