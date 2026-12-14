/* Aura - provider fixes found by testing in a real browser.
   1) Pollinations without a key is dead from a web page: text.pollinations.ai answers 403
      "Missing Turnstile token" when the request carries a browser Origin. So it is no longer
      offered as a keyless option; it needs a free key from enter.pollinations.ai like the rest.
   2) A 403 used to be reported as "the key is not accepted" even for providers that had no key.
      Now the real status is always shown.
   Loaded after script1.js and before pctg.js. Nothing here touches the repo's original files. */
(function(){
  'use strict';
  var K_POL='polKey', K_POLM='polModel';

  function boot(){
    /* wrap the provider config so pollinations needs a key */
    if(typeof window.provCfg==='function'&&!window.provCfg.__fix){
      var origCfg=window.provCfg;
      var cfg=function(p){
        var c=origCfg(p);
        if(p==='pollinations'&&c){
          var copy={};
          for(var k in c){if(Object.prototype.hasOwnProperty.call(c,k)){copy[k]=c[k];}}
          copy.name='Pollinations (بمفتاح مجاني)';
          copy.needsKey=true;
          copy.keyField=K_POL;
          copy.model=(localStorage.getItem(K_POLM)||'').trim()||'openai';
          return copy;
        }
        return c;
      };
      cfg.__fix=1;
      window.provCfg=cfg;
    }

    /* the first message when nothing is usable should not point at a keyless option */
    if(typeof window.send==='function'&&!window.send.__fix){
      var origSend=window.send;
      var wrapped=function(){
        try{
          if(window.busy){return origSend.apply(this,arguments);}
          var o=window.buildOrder?window.buildOrder():null;
          if(o&&o.length===0){
            if(window.addMsg){window.addMsg('bot','محتاج مفتاح عشان أشتغل: الصق مفتاح Gemini المجاني من ⚙️ (دقيقة واحدة)، أو شغّل Ollama على جهازك واختاره من الإعدادات. خيار "مجاني بدون مفتاح" مابقاش شغال من المتصفح.');}
            return Promise.resolve();
          }
        }catch(e){}
        return origSend.apply(this,arguments);
      };
      wrapped.__fix=1;
      window.send=wrapped;
    }

    /* always show the real HTTP status instead of guessing "bad key" */
    if(typeof window.humanErr==='function'&&!window.humanErr.__fix){
      var origErr=window.humanErr;
      var err=function(s){
        var str=String(s==null?'':s);
        var m=str.match(/\b(4\d\d|5\d\d)\b/);
        if(m&&(m[1]==='401'||m[1]==='403')){
          var tail=(m[1]==='401')
            ? 'المفتاح مش مقبول أو مش موجود. راجعه في ⚙️.'
            : 'المزود رفض الطلب نفسه (مش مشكلة في جهازك). لو عنده مفتاح حطه في ⚙️، وغير كده اختار مزود تاني.';
          return 'المزود رفض الطلب (كود '+m[1]+'). '+tail;
        }
        try{return origErr(str);}catch(e){return 'حصلت مشكلة: '+str;}
      };
      err.__fix=1;
      window.humanErr=err;
    }


    /* 3) the system prompt still describes the phone app. On the PC build it must say so
       and must not offer phone-only tools. chatGemini(sys,msgs) / chatOAI(pv,sys,msgs,...) */
    function fixSys(sys){
      var t=String(sys==null?'':sys);
      t=t.replace('أنت "أورا"، مساعد عربي ذكي على موبايل فتحي.','أنت "أورا"، مساعدة عربية ذكية على كمبيوتر فتحي (نسخة الكمبيوتر).');
      t=t.replace('عندك أدوات على الموبايل (إشعارات، نطق، تنبيهات مجدولة، فتح روابط، مشاركة ونسخ نصوص) استخدمها لما يناسب الطلب.',
        'أدوات الموبايل (الإشعارات، التنبيهات المجدولة، المشاركة، الاتصال) مش موجودة في نسخة الكمبيوتر، فمتستخدمهاش ومتقولش إنك عملتها. اللي عندك: تفتح ملفات ومجلدات من الكمبيوتر وتقراها وتدور جواها وتحفظ ملفات جديدة بعد ما تسأل، تفتح لينكات وتقرا صفحات، تبحث في النت، وتنطق الرد.');
      return t;
    }
    if(typeof window.chatGemini==='function'&&!window.chatGemini.__fix){
      var og=window.chatGemini;
      var wg=function(sys,msgs){return og.call(this,fixSys(sys),msgs);};
      wg.__fix=1;window.chatGemini=wg;
    }
    if(typeof window.chatOAI==='function'&&!window.chatOAI.__fix){
      var oo=window.chatOAI;
      var wo=function(pv,sys,msgs){return oo.call(this,pv,fixSys(sys),msgs);};
      wo.__fix=1;window.chatOAI=wo;
    }

    /* settings: relabel the option, add a key field, and explain what actually works */
    try{
      var sel=document.getElementById('provider');
      if(sel){
        for(var i=0;i<sel.options.length;i++){
          if(sel.options[i].value==='pollinations'){
            sel.options[i].textContent='Pollinations (بمفتاح مجاني من enter.pollinations.ai)';
          }
        }
      }
      if(!document.getElementById('polKey')){
        var anchor=document.getElementById('customKey');
        var box=anchor&&anchor.parentNode?anchor.parentNode:null;
        if(box){
          var lab=document.createElement('label');lab.textContent='مفتاح Pollinations (لو هتستخدمه)';
          var inp=document.createElement('input');inp.type='password';inp.id='polKey';inp.placeholder='pk_...';
          inp.value=localStorage.getItem(K_POL)||'';
          inp.addEventListener('change',function(){localStorage.setItem(K_POL,String(inp.value||'').trim());});
          var mInp=document.createElement('input');mInp.id='polModel';mInp.placeholder='openai';
          mInp.value=localStorage.getItem(K_POLM)||'';
          mInp.addEventListener('change',function(){localStorage.setItem(K_POLM,String(mInp.value||'').trim());});
          box.appendChild(lab);box.appendChild(inp);box.appendChild(mInp);
        }
      }
      var prov=document.getElementById('provider');
      if(prov&&!document.getElementById('polNote')){
        var note=document.createElement('div');note.id='polNote';note.className='note';
        note.textContent='ملحوظة: المزود المجاني بدون مفتاح مابقاش شغال من المتصفح (بيرفض الطلبات اللي جاية من صفحة ويب). أسهل طريق: مفتاح Gemini المجاني، أو Ollama على جهازك.';
        if(prov.parentNode&&prov.parentNode.parentNode){prov.parentNode.parentNode.appendChild(note);}
      }
    }catch(e){}
  }

  window.provFixBoot=boot;
  if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',boot);}else{boot();}
})();
