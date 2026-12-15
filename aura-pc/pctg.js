/* Aura - Telegram bridge (optional, off by default).
   Lets Fathy message his own Aura from his phone through his own bot.
   Token is pasted by him in settings and stays in this browser's localStorage.
   Nothing is sent anywhere except api.telegram.org and the AI provider he chose.
   Messages go through the same chat pipeline as typing, so the same
   permission gates apply to any sensitive tool. */
(function(){
  'use strict';
  var K_TOKEN='tgToken',K_CHAT='tgChatId',K_ON='tgBridgeOn',K_OFF='tgOffset',K_LAST='tgLastErr',K_PEND='tgPending',K_PENDINFO='tgPendingInfo';
  var POLL_MS=4000, MAX_LEN=4000;
  var timer=null, inFlight=false, lastBotEl=null, hooked=false;

  function token(){try{return (localStorage.getItem(K_TOKEN)||'').trim();}catch(e){return '';}}
  function locked(){try{return (localStorage.getItem(K_CHAT)||'').trim();}catch(e){return '';}}
  /* one owner test, used by the registry gate and by handle() so the two can never drift */
  function ownerIs(sender){var l=locked();return !!l&&String(sender||'')===l;}
  function enabled(){return localStorage.getItem(K_ON)==='1'&&!!token();}
  function setStat(t){var e=document.getElementById('tgStat');if(e){e.textContent=t||'';}}
  function offset(){return parseInt(localStorage.getItem(K_OFF)||'0',10)||0;}
  function setOffset(n){try{localStorage.setItem(K_OFF,String(n));}catch(e){}}

  function api(method,params){
    var t=token();
    if(!t){return Promise.resolve({ok:false,description:'no token'});}
    var url='https://api.telegram.org/bot'+t+'/'+method;
    var opt={method:'GET'};
    if(params){opt.method='POST';opt.body=new URLSearchParams(params);}
    return fetch(url,opt).then(function(r){return r.json();});
  }
  function sendMessage(chatId,text){
    var t=String(text||'').trim()||'(مفيش رد)';
    if(t.length>MAX_LEN){t=t.slice(0,MAX_LEN-20)+'\n… (الباقي طويل)';}
    return api('sendMessage',{chat_id:String(chatId),text:t,disable_web_page_preview:'true'});
  }

  function hook(){
    if(hooked||typeof window.addMsg!=='function'){return;}
    var orig=window.addMsg;
    window.addMsg=function(cls,text){
      var el=orig.apply(this,arguments);
      if(cls==='bot'){lastBotEl=el;}
      return el;
    };
    hooked=true;
  }

  async function askAura(text){
    var inp=document.getElementById('input');
    if(!inp||typeof window.send!=='function'){return 'أورا لسه بتفتح، جرب تاني بعد شوية.';}
    lastBotEl=null;
    inp.value=text;
    try{await window.send();}catch(e){return 'حصل خطأ: '+(e&&e.message||'مش معروف');}
    var out=lastBotEl?String(lastBotEl.textContent||'').trim():'';
    return out||'(مفيش رد)';
  }

  async function handle(upd){
    try{
      var msg=upd&&upd.message;
      if(!msg||typeof msg.text!=='string'){return;}
      var chatId=String(msg.chat&&msg.chat.id);
      if(!chatId||chatId==='undefined'){return;}
      /* lock on the sender's own user id: in a group the chat id is shared, the sender is not */
      var senderId=String((msg.from&&msg.from.id)||'');
      if(!senderId){return;}
      var lock=locked();
      if(!lock){
        /* never lock by itself: ask on the PC first. The first stranger wins, later ones do not overwrite. */
        var pend='';
        try{pend=(localStorage.getItem(K_PEND)||'').trim();}catch(e){}
        if(!pend){
          var who=(msg.from&&(msg.from.username||msg.from.first_name))||'';
          try{
            localStorage.setItem(K_PEND,senderId);
            localStorage.setItem(K_PENDINFO,(who?who+' ':'')+'('+senderId+') '+String(msg.text||'').slice(0,60));
          }catch(e){}
          var info='';
          try{info=(localStorage.getItem(K_PENDINFO)||'');}catch(e){}
          setStat('طلب جديد: '+(info||('رقم '+senderId+(who?' ('+who+')':'')))+' - اضغط موافقة على الرقم لو ده انت، أو رفض الرقم. تقدر كمان تكتب رقمك في خانة الشات المسموح.');
        }
        await sendMessage(chatId,'تمام، وصلت.');
        return;
      }
      if(!ownerIs(senderId)){return;}
      var text=String(msg.text).trim();
      if(!text){return;}
      if(text.charAt(0)==='/'&&String(msg.chat&&msg.chat.type)!=='private'){return;} /* commands only work in the owner's private chat */
      if(text==='/start'||text==='/help'){
        await sendMessage(chatId,'اكتب رسالتك وأنا هرد عليك من نفس محادثة أورا على الكمبيوتر.');
        return;
      }
      if(text==='/stop'&&String(msg.chat&&msg.chat.type)==='private'){
        /* handled before the busy check, and polling keeps running during a request, so this is read mid-request */
        window.__auraStopSrc='tg';
        var stopped=(typeof window.pcStop==='function')&&window.busy?window.pcStop():false;
        await sendMessage(chatId,stopped?'وقفت الطلب.':'مفيش طلب شغال دلوقتي.');
        return;
      }
      if(text==='/new'&&String(msg.chat&&msg.chat.type)!=='private'){return;} /* owner's private chat only */
      if(text==='/new'){
        /* fresh context only: clears the on-screen chat and the working history, never the stored memory */
        if(window.busy){await sendMessage(chatId,'مشغولة بطلب تاني دلوقتي، ابعت /new بعد شوية.');return;}
        try{
          if(typeof HIST!=='undefined'){HIST.length=0;}
          var c=document.getElementById('chat');if(c){c.innerHTML='';}
          /* persistent fresh-start marker + reset rolling summary; stored messages and notes stay */
          cancelSummary();await DB.setMeta('freshAt',Date.now());
          summary='';await DB.setMeta('summary','');
          sumCount=await DB.count();await DB.setMeta('sumCount',sumCount);
        }catch(e){}
        await sendMessage(chatId,'بدأنا محادثة جديدة. الذاكرة المحفوظة لسه زي ما هي.');
        return;
      }
      if(window.busy){await sendMessage(chatId,'مشغولة بطلب تاني دلوقتي، ابعت تاني بعد شوية.');return;}
      window.__auraStopSrc='';
      var reply=await askAura(text);
      if(window.__auraStopped&&window.__auraStopSrc==='tg'){setStat('الطلب اتوقف من تيليجرام.');return;} /* the /stop reply already told him */
      await sendMessage(chatId,reply);
      setStat('آخر رسالة اتقرت واترد عليها.');
    }catch(e){
      try{localStorage.setItem(K_LAST,String(e&&e.message||e));}catch(x){}
      setStat('خطأ في المعالجة');
    }
  }

  function pollOnce(){
    if(!enabled()||inFlight){return;}
    inFlight=true;
    api('getUpdates',{offset:String(offset()),timeout:'0',limit:'5',allowed_updates:'["message"]'})
      .then(function(d){
        inFlight=false;
        if(!d||!d.ok){setStat('تيليجرام رفض: '+((d&&d.description)||'مش معروف'));return;}
        var list=d.result||[];
        var i=0;
        function next(){
          if(i>=list.length){return;}
          var u=list[i++];
          if(u&&typeof u.update_id==='number'){setOffset(u.update_id+1);}
          handle(u).then(next,next);
        }
        next();
      })
      .catch(function(){inFlight=false;setStat('مش قادر أوصل لتيليجرام - اتأكد من النت.');});
  }

  function start(){
    hook();
    if(timer){return;}
    timer=setInterval(pollOnce,POLL_MS);
    pollOnce();
    setStat('الجسر شغال. سيب الصفحة مفتوحة عشان يشتغل.');
  }
  function stop(){
    if(timer){clearInterval(timer);timer=null;}
    setStat('الجسر مقفول.');
  }

  /* ---- settings UI (own buttons, does not touch script1 saveSettings) ---- */
  window.tgSave=function(){
    var t=document.getElementById('tgToken');
    var c=document.getElementById('tgChatId');
    if(t){localStorage.setItem(K_TOKEN,String(t.value||'').trim());}
    if(c){localStorage.setItem(K_CHAT,String(c.value||'').trim());}
    setStat(token()?'اتحفظ. دوس تشغيل عشان يبدأ.':'محتاج التوكن الأول.');
    return false;
  };
  window.tgStart=function(){
    var t=document.getElementById('tgToken');
    if(t&&String(t.value||'').trim()){localStorage.setItem(K_TOKEN,String(t.value).trim());}
    if(!token()){setStat('الصق توكن البوت الأول.');return false;}
    var c0=document.getElementById('tgChatId');
    if(c0&&String(c0.value||'').trim()){localStorage.setItem(K_CHAT,String(c0.value).trim());}
    if(!locked()){setStat('شغال بس مستني موافقة: أول رسالة هتوصل ورقمها هيظهر هنا، وتقدر كمان تكتب رقمك في خانة الشات المسموح قبل التشغيل.');}
    localStorage.setItem(K_ON,'1');
    var c=document.getElementById('tgChatId');
    if(c&&String(c.value||'').trim()){localStorage.setItem(K_CHAT,String(c.value).trim());}
    start();
    return false;
  };
  window.tgStop=function(){
    localStorage.setItem(K_ON,'0');
    stop();
    return false;
  };
  window.tgApprove=function(){
    var pend='';
    try{pend=(localStorage.getItem(K_PEND)||'').trim();}catch(e){}
    if(!pend){setStat('مفيش رقم مستني موافقة. خلي حد يبعت للبوت الأول.');return false;}
    try{localStorage.setItem(K_CHAT,pend);localStorage.removeItem(K_PEND);localStorage.removeItem(K_PENDINFO);}catch(e){}
    var c=document.getElementById('tgChatId');if(c){c.value=pend;}
    setStat('اتوافق على الرقم '+pend+'. الرسايل من غيره بتترفض.');
    return false;
  };
  window.tgReject=function(){
    try{localStorage.removeItem(K_PEND);localStorage.removeItem(K_PENDINFO);}catch(e){}
    setStat('الرقم اترفض واتمسح. مفيش حد مستني موافقة.');
    return false;
  };
  window.tgForget=function(){
    localStorage.setItem(K_ON,'0');
    localStorage.removeItem(K_TOKEN);localStorage.removeItem(K_CHAT);localStorage.removeItem(K_OFF);
    var t=document.getElementById('tgToken');if(t){t.value='';}
    var c=document.getElementById('tgChatId');if(c){c.value='';}
    stop();setStat('التوكن والقفل اتمسحوا.');
    return false;
  };


/* ===== channel registry =====
   Every messaging channel plugs in with the same shape:
   {id, ownerOnly, isOwner(sender), start, stop, onMessage, send}.
   The Telegram bridge is the first one. Nothing else here knows about Telegram.
   isOwner is required, not optional: a channel that can drive Aura must never answer a stranger,
   so no future channel can plug in without saying who its owner is. ownerOnly must stay true. */
window.AuraChannels=(function(){
  var list={};
  function add(ch){
    if(!ch||!ch.id||typeof ch.start!=='function'||typeof ch.send!=='function'){return null;}
    if(ch.ownerOnly!==true||typeof ch.isOwner!=='function'){return null;}
    list[ch.id]=ch;return ch;
  }
  function get(id){return list[id]||null;}
  function ids(){return Object.keys(list);}
  function startAll(){ids().forEach(function(k){try{list[k].start();}catch(e){}});}
  function stopAll(){ids().forEach(function(k){try{list[k].stop();}catch(e){}});}
  /* the one gate every inbound message goes through */
  function accept(id,sender){var ch=list[id];if(!ch){return false;}try{return ch.isOwner(sender)===true;}catch(e){return false;}}
  return {add:add,get:get,ids:ids,startAll:startAll,stopAll:stopAll,accept:accept};
})();

  if(window.AuraChannels){
    window.AuraChannels.add({id:'telegram',ownerOnly:true,isOwner:function(sender){return ownerIs(String(sender||''));},start:start,stop:stop,onMessage:handle,send:sendMessage,enabled:enabled});
  }

  window.AuraTg={enabled:enabled,pollOnce:pollOnce,handle:handle,start:start,stop:stop,askAura:askAura,sendMessage:sendMessage,setOffset:setOffset};

  function boot(){
    hook();
    var t=document.getElementById('tgToken'),c=document.getElementById('tgChatId');
    if(t&&token()){t.value=token();}
    if(c&&locked()){c.value=locked();}
    if(enabled()){start();}else{setStat('مقفول.');}
  }
  if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',boot);}else{boot();}
})();
