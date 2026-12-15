/* ===== سياق الشغل الحالي (nova-thread) =====
   المشكلة: لما الموديل يتغيّر في نص مهمة — فتحي بدّله، أو مزود فشل ونوفا بدّلت لواحد تاني — اللي
   بيوصل للموديل الجديد آخر رسايل بس، وعددها بيختلف من مزود لمزود (٢٠ عند Gemini، ١٢ عند غيره،
   صفر على الموبايل). فالشغل بيرجع لورا: الموديل الجديد يبدأ من غير ما يعرف إحنا فين.

   الحل مش تخمين: بنسجّل كلام فتحي نفسه وآخر رد بنفسه، ونعيدهم في كارت صغير.

   الخصوصية هي الحاكم هنا:
   - كل سطر متسجّل معاه الجهة اللي شافته بالاسم: اسم المزود (gemini/groq/...) أو 'local' لو اتولد
     على الموبايل ومخرجش من الجهاز.
   - الكارت لمزود معيّن بياخد سطور نفس المزود بس. يعني اللي اترد عليه Gemini ما بيروحش لـGroq،
     واللي اتقال في دور بدون نت ما بيروحش للسحابة أصلاً.
   - ولمزود سحابي الكارت أصلاً ما بيتحطش غير لما فتحي يكون مفعّل مشاركة الذاكرة. لو مقفولة، مفيش
     كارت خالص.
   - على الموبايل (محلي) الكارت بياخد كل حاجة، لأن مفيش حاجة بتخرج من الجهاز.
   - الأسرار: فيه تشييك بسيط على المفاتيح والأرقام الطويلة وقت التسجيل، وده **نضافة مش ضمانة**.
     الضمانة الحقيقية إن الحتة اللي أصلها محلي ما بتخرجش للسحابة أصلاً (nova-prov.js).
   - الكارت مربوط بالمحادثة: محادثة جديدة = سياق جديد.
   - مفيش أبدًا محتوى محادثة تانية، ولا مخرجات أدوات، ولا ذاكرة محفوظة — الكارت من كلامه هو ومن رد
     نوفا النهائي بس. */
(function (root) {
  'use strict';

  var KEY = 'novaThread.v1';
  var MAX_TEXT = 160;
  var MAX_GOALS = 3;

  var ASK = /(?:^|\s)(?:اعمل|إعمل|اعملي|عايز|عاوز|محتاج|فكرني|فكّرني|ابعت|إبعت|ظبط|صلّح|صلح|دور|دوّر|اكتب|وريني|ورّيني|كمّل|كمل|خلص|جهّز|جهز|نفّذ|نفذ|شوف|جرّب|جرب|افتح|اقرا|اقرأ|راجع|احسب|قارن|اختار|احجز|اطلب)(?:\s|$)/;

  /* نضافة، مش حماية: لو سطر فيه شكل مفتاح أو رقم طويل ما يتخزنش. ده مش ضمانة إن السر مش هيمشي —
     الضمانة هي فلتر الأصل في nova-prov.js. */
  var SECRET = /(?:sk-[A-Za-z0-9_\-]{12,}|ghp_[A-Za-z0-9]{16,}|gh[pousr]_[A-Za-z0-9]{16,}|AKIA[0-9A-Z]{12,}|[A-Fa-f0-9]{32,}|\d{12,})/;

  function ls() { try { return root.localStorage; } catch (e) { return null; } }

  function empty() {
    return { v: 2, cid: '', goals: [], lastUser: null, lastReply: null, switchFrom: '', switchTo: '', switchTs: 0 };
  }

  function line(x) {
    if (!x || typeof x !== 'object' || typeof x.text !== 'string' || !x.text) return null;
    return { text: x.text, dest: String(x.dest || 'local').toLowerCase(), ts: Number(x.ts) || 0 };
  }

  function load() {
    var s = ls();
    if (!s) return empty();
    var raw = null;
    try { raw = s.getItem(KEY); } catch (e) { return empty(); }
    if (!raw) return empty();
    var o = null;
    try { o = JSON.parse(raw); } catch (e) { return empty(); }
    if (!o || typeof o !== 'object') return empty();
    var d = empty();
    d.cid = String(o.cid || '');
    d.goals = Array.isArray(o.goals) ? o.goals.map(line).filter(Boolean).slice(0, MAX_GOALS) : [];
    d.lastUser = line(o.lastUser);
    d.lastReply = line(o.lastReply);
    d.switchFrom = String(o.switchFrom || '');
    d.switchTo = String(o.switchTo || '');
    d.switchTs = Number(o.switchTs) || 0;
    return d;
  }

  function save(d) {
    var s = ls();
    if (!s) return false;
    try { s.setItem(KEY, JSON.stringify(d)); return true; } catch (e) { return false; }
  }

  function clean(t, max) {
    var s = String(t == null ? '' : t).replace(/\s+/g, ' ').trim().slice(0, max || MAX_TEXT);
    return SECRET.test(s) ? '' : s;   /* سطر فيه سر ما بيتخزنش أصلاً */
  }

  function begin(cid) {
    var d = load();
    var c = String(cid == null ? '' : cid);
    if (d.cid !== c) { d = empty(); d.cid = c; save(d); }
    return d;
  }

  function isAsk(text) { return ASK.test(clean(text, 400)); }

  function markSwitch(prov, d) {
    d = d || load();
    var last = '';
    try { last = String(ls() ? (ls().getItem('novaThread.lastProv') || '') : ''); } catch (e) { last = ''; }
    if (last && prov && last !== prov) { d.switchFrom = last; d.switchTo = prov; d.switchTs = Date.now(); }
    try { if (ls()) ls().setItem('novaThread.lastProv', prov || ''); } catch (e) {}
    return d;
  }

  function markProvider(prov) {
    var d = load();
    markSwitch(String(prov || ''), d);
    save(d);
    return d;
  }

  /** o = {user, reply, prov, dest:'gemini'|'groq'|...|'local', ts} */
  function observe(o) {
    o = o || {};
    var d = load();
    var route = String(o.dest || 'local').toLowerCase() || 'local';
    var ts = Number(o.ts) || Date.now();
    var u = clean(o.user);
    var r = clean(o.reply);
    if (u) {
      d.lastUser = { text: u, dest: route, ts: ts };
      if (isAsk(u)) {
        d.goals = d.goals.filter(function (g) { return g.text !== u; });
        d.goals.unshift({ text: u, dest: route, ts: ts });
        d.goals = d.goals.slice(0, MAX_GOALS);
      }
    }
    if (r) d.lastReply = { text: r, dest: route, ts: ts };
    if (o.prov) markSwitch(String(o.prov), d);
    save(d);
    return d;
  }

  /** to:'gemini' (أو أي مزود) بياخد سطور نفس المزود بس. to:'local' بياخد كل حاجة. */
  function block(opts) {
    opts = opts || {};
    var to = String(opts.to || 'local').toLowerCase() || 'local';
    var cap = Math.max(120, Math.min(Number(opts.max) || 700, 1400));
    var d = load();
    var ok = function (x) { return !!x && (to === 'local' || x.dest === to); };
    var lines = [];
    var goal = d.goals.filter(ok)[0];
    if (goal) lines.push('- المهمة اللي ماسكها: ' + goal.text);
    if (ok(d.lastUser) && (!goal || goal.text !== d.lastUser.text)) lines.push('- آخر طلب منه: ' + d.lastUser.text);
    if (ok(d.lastReply)) lines.push('- آخر حاجة أنت قلتها: ' + d.lastReply.text);
    if (d.switchFrom && d.switchTo && lines.length) {
      lines.push('- الموديل اتغيّر في نص الشغل (' + d.switchFrom + ' ← ' + d.switchTo + '): كمّل من آخر خطوة، وما تعيدش التعريف بنفسك ولا تبدأ من الأول.');
    }
    if (!lines.length) return '';
    var out = 'سياق الشغل الحالي (ده كلام فتحي نفسه وآخر رد لك، مش تخمين):\n' + lines.join('\n');
    if (out.length > cap) out = out.slice(0, cap - 1).replace(/\s+\S*$/, '') + '…';
    return out;
  }

  function ackSwitch() {
    var d = load();
    d.switchFrom = '';
    d.switchTo = '';
    d.switchTs = 0;
    save(d);
  }

  function clear() { save(empty()); }
  function all() { return load(); }

  var api = {
    KEY: KEY, begin: begin, observe: observe, markProvider: markProvider,
    ackSwitch: ackSwitch, block: block, isAsk: isAsk, clear: clear, all: all
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root) root.NovaThread = api;
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this));
