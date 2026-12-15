/* ===== provenance filter (nova-prov) =====
   الفكرة: الطلب اللي بيخرج من الموبايل بيتكوّن من حتت من مصادر مختلفة — رسالة فتحي دلوقتي، تاريخ
   المحادثة، كارت سياق الشغل، ذاكرة محفوظة، ومخرجات أدوات. كل حتة لازم يبقى معروف مين شافها قبل كده،
   والوجهة اللي رايحة دلوقتي.

   القاعدة: الحتة بتخرج بس لو الوجهة الحالية هي نفس الجهة اللي شافتها قبل كده، أو فيه إذن صريح
   للانتقال من جهة لجهة. مفيش «سحابة» ككلمة عامة: اللي راح لـGemini مش معناه إنه يروح لـGroq.

   الافتراضي دايماً المنع (fail closed):
   - جهة مش مصرّح بيها في الوضع الحالي = الطلب كله مرفوض، حتى رسالة الدور الحالي.
   - أصل محلي (ما خرجش من الجهاز) = ما بيخرجش غير بإذن صريح للوجهة دي بالذات.
   - أصل مش معروف (ومنه كل التاريخ القديم) = ما بيخرجش غير بإذن صريح للوجهة دي بالذات.
   - إذن لجهة ما بيفتحش غيرها.

   والحتة اللي بتتشال ما بتتمسحش: هي بتفضل على الجهاز، الفلتر بس بيمنعها من الطلب ده وبيبلّغ بيها.

   الملف ده مش بينضّف أسرار: regex مش ضمانة. الضمانة إن الحتة اللي مش مسموح بيها ما بتخرجش أصلاً. */
(function (root) {
  'use strict';

  var LOCAL = 'local';
  var UNKNOWN = 'unknown';

  function id(x) {
    var s = String(x == null ? '' : x).trim().toLowerCase();
    return s;
  }

  /** أصل الحتة: اسم الجهة اللي شافتها (gemini/groq/...) أو 'local' أو 'unknown'. */
  function originOf(x) {
    var s = id(x);
    if (!s) return UNKNOWN;
    return s;
  }

  /** سياسة الإرسال: الجهات المسموح بيها في الوضع الحالي + الإذونات الصريحة. */
  function policy(p) {
    p = p || {};
    var permitted = [];
    if (Array.isArray(p.permitted)) {
      p.permitted.forEach(function (x) { var v = id(x); if (v && permitted.indexOf(v) < 0) permitted.push(v); });
    } else if (typeof p.permitted === 'string' && p.permitted) {
      var one = id(p.permitted);              /* سترينج بدل مصفوفة: بناخدها كقيمة واحدة */
      if (one) permitted.push(one);
    }
    var grants = [];
    if (Array.isArray(p.grants)) {
      p.grants.forEach(function (g) {
        if (!g || typeof g !== 'object') return;
        var from = id(g.from), to = id(g.to);
        if (!from || !to) return;
        grants.push({ from: from, to: to });
      });
    }
    return { permitted: permitted, grants: grants };
  }

  function permits(pol, dest) {
    return !!dest && pol.permitted.indexOf(dest) >= 0;
  }

  function hasGrant(pol, from, to) {
    for (var i = 0; i < pol.grants.length; i++) {
      if (pol.grants[i].from === from && pol.grants[i].to === to) return true;
    }
    return false;
  }

  /** سبب المنع، أو '' لو مسموح. */
  function reasonFor(item, dest, pol) {
    if (!permits(pol, dest)) return 'destination not permitted in the current mode';
    /* المسار المحلي مش تصدير: اللي بيروح للموديل اللي على الموبايل بيفضل على الموبايل. */
    if (dest === LOCAL) return '';
    /* الدور الحالي: بيخرجه فعل فتحي نفسه، بس بشرط إن الوضع والصلاحيات يسمحوا بالوجهة دي. */
    if (String(item.kind || 'history') === 'current') return '';
    /* الهوية/الأسلوب: إعداد التطبيق اللي فتحي كتبه عشان الموديل يعرف يتكلم إزاي، مش تاريخ محادثة.
       بيتبعت للمزود المصرّح بيه في الوضع الحالي، وبنفس النص لكل مزود، فالأسلوب بيفضل واحد. */
    if (String(item.kind || 'history') === 'persona') return '';
    var origin = originOf(item.origin);
    if (origin === dest) return '';                       /* نفس الجهة اللي شافتها */
    if (hasGrant(pol, origin, dest)) return '';           /* إذن صريح للانتقال */
    if (origin === LOCAL) return 'local-only content needs an explicit grant for this destination';
    if (origin === UNKNOWN) return 'unknown origin needs an explicit grant for this destination';
    return 'content seen by ' + origin + ' needs an explicit grant for ' + dest;
  }

  function request(dest, p) {
    var d = id(dest);
    var pol = policy(p);
    var items = [];

    function add(it) {
      if (!it) return;
      items.push({
        role: String(it.role || 'user'),
        content: String(it.content == null ? '' : it.content),
        origin: originOf(it.origin),
        kind: String(it.kind || 'history')
      });
    }

    function build() {
      var kept = [], withheld = [], counts = {};
      var blocked = permits(pol, d) ? '' : 'destination not permitted in the current mode';
      items.forEach(function (it, i) {
        counts[it.origin] = (counts[it.origin] || 0) + 1;
        var why = reasonFor(it, d, pol);
        if (why) withheld.push({ index: i, role: it.role, origin: it.origin, kind: it.kind, why: why });
        else kept.push({ role: it.role, content: it.content });
      });
      return {
        dest: d,
        messages: blocked ? [] : kept,
        withheld: withheld,
        counts: counts,
        blocked: blocked,
        retainedOnDevice: withheld.length,   /* اللي اتشال من الطلب بس، لسه على الجهاز */
        ok: !blocked && withheld.length === 0
      };
    }

    return { add: add, build: build, size: function () { return items.length; }, dest: d, policy: pol };
  }

  var api = {
    LOCAL: LOCAL,
    UNKNOWN: UNKNOWN,
    request: request,
    policy: policy,
    permits: permits,
    hasGrant: hasGrant,
    originOf: originOf
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root) root.NovaProv = api;
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this));
