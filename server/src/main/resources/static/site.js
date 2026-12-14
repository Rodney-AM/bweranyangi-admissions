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
