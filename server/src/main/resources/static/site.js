// Bweranyangi website: photo lightbox (works without it - links open the full photo)
(function () {
  var items = Array.prototype.slice.call(document.querySelectorAll('a[data-lightbox]'));
  if (!items.length) return;
  var box, img, cap, index = 0;
  function show(i) {
    index = (i + items.length) % items.length;
    img.src = items[index].getAttribute('href');
    img.alt = items[index].getAttribute('data-caption') || '';
    cap.textContent = items[index].getAttribute('data-caption') || '';
  }
  function close() { if (box) { box.remove(); box = null; document.removeEventListener('keydown', keys); } }
  function keys(e) {
    if (e.key === 'Escape') close();
    if (e.key === 'ArrowRight') show(index + 1);
    if (e.key === 'ArrowLeft') show(index - 1);
  }
  function open(i) {
    box = document.createElement('div');
    box.className = 'lightbox';
    box.setAttribute('role', 'dialog');
    box.setAttribute('aria-modal', 'true');
    box.innerHTML = '<button class="lb-close" aria-label="Close">×</button><button class="lb-prev" aria-label="Previous">‹</button><img alt=""><p></p><button class="lb-next" aria-label="Next">›</button>';
    img = box.querySelector('img'); cap = box.querySelector('p');
    box.querySelector('.lb-close').onclick = close;
    box.querySelector('.lb-prev').onclick = function () { show(index - 1); };
    box.querySelector('.lb-next').onclick = function () { show(index + 1); };
    box.addEventListener('click', function (e) { if (e.target === box) close(); });
    document.body.appendChild(box);
    document.addEventListener('keydown', keys);
    show(i);
    box.querySelector('.lb-close').focus();
  }
  items.forEach(function (a, i) { a.addEventListener('click', function (e) { e.preventDefault(); open(i); }); });
})();

// Home page photo slideshow: fade from one photo to the next
(function () {
  var hero = document.querySelector('.hero-slideshow');
  if (!hero) return;
  var slides = hero.querySelectorAll('.hero-slide');
  if (slides.length < 2) return;
  var seconds = parseInt(hero.getAttribute('data-seconds') || '6', 10);
  var i = 0;
  // Load the other photos after the page has shown
  setInterval(function () {
    if (document.hidden) return;
    slides[i].classList.remove('active');
    i = (i + 1) % slides.length;
    slides[i].classList.add('active');
  }, Math.max(3, seconds) * 1000);
})();


// S.1 application: live PLE aggregate and the online C4 limit (the form works without it; the server checks again)
(function(){
  var s=[].slice.call(document.querySelectorAll('select[data-ple]'));var o=document.getElementById('ple-agg');
  if(!s.length||!o)return;
  function u(){var t=0;s.forEach(function(x){t+=parseInt(x.value.replace(/\D/g,''))||9});
  var d=t<=12?'1':t<=23?'2':t<=29?'3':t<=34?'4':'U';o.textContent='Aggregate '+t+' • Division '+d;
  var low=s.filter(function(x){return (parseInt(x.value.replace(/\D/g,''))||9)>4}).map(function(x){
  var l=document.querySelector('label[for="'+x.id+'"]');return (l?l.textContent:'')+' ('+x.value+')'});
  var m=document.getElementById('ple-limit');var f=s.length?s[0].form:null;
  if(m){if(low.length){m.textContent='To apply online for S.1, every PLE subject must be C4 or better. Below C4: '+low.join(', ')+'. Please contact the school\'s Admissions Office.';m.hidden=false;}
  else{m.hidden=true;}}
  if(f){[].slice.call(f.querySelectorAll('button[type=submit]')).forEach(function(b){b.disabled=low.length>0;});}}
  s.forEach(function(x){x.addEventListener('change',u)});u();
})();

// S.5 application: works out the level of each subject from her mark, and lists only the combinations she
// qualifies for (sciences B or better, humanities C or better, Economics needs C or better in Mathematics).
// The form works without it (all combinations shown); the server checks again.
(function(){
  var radios=[].slice.call(document.querySelectorAll('input[data-req]'));var note=document.getElementById('uce-eligible');
  if(!radios.length||!note)return;
  var L='ABCDE';
  function lvl(v){if(v===''||v==null)return '';var m=parseInt(v,10);if(isNaN(m)||m<0||m>100)return '';return m>=80?'A':m>=70?'B':m>=60?'C':m>=50?'D':'E';}
  function u(){
    var g={},done=true;
    [].slice.call(document.querySelectorAll('input[data-uce-mark]')).forEach(function(x){var l=lvl(x.value);
      var o=document.getElementById(x.id.replace('mark','level'));if(o)o.textContent=l?'Grade '+l:'';
      if(l)g[x.getAttribute('data-uce-mark')]=l;else done=false;});
    var opts=0;
    [].slice.call(document.querySelectorAll('select[data-uce-opt]')).forEach(function(s){var j=s.getAttribute('data-uce-opt');
      var mk=document.getElementById('uce-opt-mark-'+j),l=lvl(mk?mk.value:''),o=document.getElementById('uce-opt-level-'+j);
      if(o)o.textContent=(s.value&&l)?'Grade '+l:'';if(s.value&&l){g[s.value]=l;opts++;}});
    if(!opts)done=false;
    if(!done){radios.forEach(function(r){r.parentNode.hidden=false;});note.hidden=false;
      note.textContent='Enter her marks in all the compulsory subjects and at least one optional subject to see the combinations she qualifies for.';show();return;}
    var n=0;
    radios.forEach(function(r){var ok=r.getAttribute('data-req').split('|').every(function(q){var p=q.split(':');var h=g[p[0]];
      return h&&L.indexOf(h)<=L.indexOf(p[1]);});r.parentNode.hidden=!ok;if(!ok&&r.checked)r.checked=false;if(ok)n++;});
    note.hidden=false;
    note.textContent=n?'She qualifies for '+n+' combination'+(n>1?'s':'')+'. Choose the one for this application.':'With these results she does not qualify for any combination online. Please contact the school\'s Admissions Office.';
    show();
  }
  function show(){[].slice.call(document.querySelectorAll('div[data-uce-section]')).forEach(function(d){
    var any=[].slice.call(d.querySelectorAll('label')).some(function(l){return !l.hidden;});d.hidden=!any;
    var h=document.querySelector('p[data-uce-section="'+d.getAttribute('data-uce-section')+'"]');if(h)h.hidden=!any;});}
  [].slice.call(document.querySelectorAll('[data-uce-mark],[data-uce-opt],[data-uce-opt-mark]')).forEach(function(x){
    x.addEventListener('input',u);x.addEventListener('change',u);});
  u();
})();

// Application form: what the parent types is kept on this device, so a dropped connection or a closed page does
// not lose it. Files and the consent tick are not kept. Cleared once the application is received, after 30 days,
// or with "Start again".
(function(){
  var PREFIX='bw-apply-draft-', DAYS=30;
  function store(){try{return window.localStorage;}catch(e){return null;}}
  var ls=store();
  if(!ls)return;
  if(location.pathname.indexOf('/apply/done/')===0){
    try{Object.keys(ls).forEach(function(k){if(k.indexOf(PREFIX)===0)ls.removeItem(k);});}catch(e){}
    return;
  }
  var form=document.querySelector('form[data-draft]');
  if(!form)return;
  var key=PREFIX+form.getAttribute('data-draft');
  function fields(){return [].slice.call(form.elements).filter(function(el){
    return el.name&&el.type!=='file'&&el.type!=='checkbox'&&el.type!=='radio'&&el.type!=='hidden'&&el.type!=='submit'&&el.type!=='button';});}
  var saved=null;
  try{saved=JSON.parse(ls.getItem(key)||'null');}catch(e){saved=null;}
  if(saved&&(Date.now()-(saved._at||0)>DAYS*86400000)){ls.removeItem(key);saved=null;}
  if(saved&&saved.v){
    var used=false;
    fields().forEach(function(el){
      var v=saved.v[el.name];
      // Only fill what is still empty (after a refused submit the page already shows what was sent)
      if(v!=null&&v!==''&&!el.value){el.value=v;used=true;el.dispatchEvent(new Event('change'));}
    });
    if(used){
      var note=document.createElement('p');
      note.className='draft-note';
      note.textContent='We kept what you typed earlier on this device. Check it, attach the document again, and continue. ';
      var again=document.createElement('button');
      again.type='button';again.textContent='Start again';again.className='btn-link';
      again.onclick=function(){ls.removeItem(key);location.reload();};
      note.appendChild(again);
      form.insertBefore(note,form.firstChild);
    }
  }
  var t=null;
  function save(){clearTimeout(t);t=setTimeout(function(){
    var v={};fields().forEach(function(el){if(el.value)v[el.name]=el.value;});
    try{ls.setItem(key,JSON.stringify({_at:Date.now(),v:v}));}catch(e){}
  },400);}
  form.addEventListener('input',save);form.addEventListener('change',save);
})();
