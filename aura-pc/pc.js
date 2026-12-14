/* ===== PC layer: desktop layout, keyboard, browser mic, PWA ===== */
(function(){
var ISPC=!(window.Android&&Android.startVoiceInput);
window.ISPC=ISPC;
function $id(i){return document.getElementById(i);}
function pcToast(t){try{var e=$id('toast');if(e){e.textContent=String(t);e.classList.add('show');if(e.__t){clearTimeout(e.__t);}e.__t=setTimeout(function(){e.classList.remove('show');},1800);}else{console.log('[aura]',t);}}catch(x){}}
window.pcToast=pcToast;
function pcSetInput(){var o=$id('input');if(!o||o.tagName==='TEXTAREA'){return o;}
  var ta=document.createElement('textarea');ta.id='input';ta.rows=1;ta.placeholder='اكتب رسالتك... (Enter يرسل، Shift+Enter سطر جديد)';
  o.parentNode.replaceChild(ta,o);return ta;}
function pcWireInput(){
  var inp=$id('input');if(!inp||inp.__pc){return;}inp.__pc=1;
  inp.addEventListener('keydown',function(e){
    if(e.key==='Enter'&&!e.shiftKey&&!e.isComposing){e.preventDefault();e.stopPropagation();if(typeof send==='function'){send();}}
    else if(e.key==='Enter'&&e.shiftKey){e.stopPropagation();}
  },true);
  inp.addEventListener('input',function(){inp.style.height='auto';inp.style.height=Math.min(180,Math.max(46,inp.scrollHeight))+'px';});
  inp.focus();
}
var rec=null,pcMicConsent=false,pcMicAsking=false;
async function pcMic(){
  var SR=window.SpeechRecognition||window.webkitSpeechRecognition;
  var b=$id('micBtn');
  if(!SR){pcToast('المتصفح ده مش بيدعم الكلام لنص. جرّب Chrome أو Edge.');return;}
  if(rec){try{rec.stop();}catch(e){}rec=null;if(b){b.classList.remove('on');}return;}
  if(pcMicAsking){return;}
  if(!pcMicConsent){
    pcMicAsking=true;
    try{pcMicConsent=await confirmCard('قبل استخدام المايك','تحويل الصوت لنص هنا بيستخدم خدمة المتصفح، وممكن يبعت صوتك لمزود المتصفح حتى لو مختار Ollama. الإذن ده للجلسة دي بس. لو عايز تفضل محلي، الغي واكتب رسالتك.','موافق، شغّل المايك');}
    finally{pcMicAsking=false;}
    if(!pcMicConsent){pcToast('المايك مشتغلش. تقدر تكتب رسالتك.');return;}
  }
  rec=new SR();rec.lang='ar-EG';rec.interimResults=true;rec.continuous=false;
  var base=($id('input')&&$id('input').value)||'';
  rec.onresult=function(ev){var parts=[];for(var i=0;i<ev.results.length;i++){var part=String(ev.results[i][0].transcript||'').trim();if(part){parts.push(part);}}var t=parts.join(' ');var el=$id('input');if(el){el.value=(base?base+' ':'')+t;el.dispatchEvent(new Event('input'));}};
  rec.onerror=function(e){pcToast('مشكلة في المايك: '+(e.error||'unknown'));};
  rec.onend=function(){rec=null;if(b){b.classList.remove('on');}};
  try{rec.start();if(b){b.classList.add('on');}pcToast('اتكلم...');}catch(e){pcToast('المايك مش متاح: '+e.message);}
}
function pcRebind(){
  var mb=$id('micBtn');if(mb){mb.onclick=pcMic;}
  var cb=$id('camBtn');if(cb){cb.style.display='none';}
  var sb=$id('studyBtn');if(sb){sb.style.display='';sb.title='وضع الدراسة (يحفظ أي ملف ترفقه كمرجع)';}
}
var CMDS=[
  ['إعدادات','Ctrl+,',function(){toggleSettings();}],
  ['محادثة جديدة (من غير مسح الذاكرة)','',function(){pcNewChat();}],
  ['مسح كل المحادثات والذاكرة','',function(){pcWipeAll();}],
  ['الذاكرة','Alt+M',function(){openMemory();}],
  ['فتح ملف','Ctrl+O',function(){pcOpenFile();}],
  ['فتح مجلد','Ctrl+Shift+O',function(){pcOpenFolder();}],
  ['تثبيت التطبيق','',function(){pcInstall();pcToast('لو مفيش زرار تثبيت في شريط العنوان، التطبيق مش جاهز للتثبيت من العنوان ده (لازم http أو https).');}],
  ['الاختصارات','?',function(){pcKeys();}],
  ['وضع الصوت','',function(){toggleVoice();pcToast('وضع الصوت: '+((typeof voiceOn!=='undefined'&&voiceOn)?'شغال':'مقفول'));}],
  ['بحث في المحادثة','Ctrl+Shift+F',function(){pcSearch(true);}],
  ['لوحة الملفات','',function(){pcFilesPanelToggle();}],
  ['المهارات','',function(){toggleSettings();setTimeout(function(){var e=document.getElementById('skills');if(e){e.scrollIntoView({block:'center'});e.focus();}},450);}],
  ['فحص الإعدادات','',function(){pcHealth();}],
  ['تبديل الثيم (فاتح/غامق)','',function(){pcTheme();}],
  ['إيقاف الطلب الشغال','Esc',function(){pcStop();}],
  ['تصدير المحادثة (ملف)','',function(){pcExportChat();}],
  ['المهام','',function(){pcTasks();}],
  ['الروتين اليومي','',function(){pcRoutines();}],
  ['وضع الدراسة','',function(){toggleStudy();pcToast('وضع الدراسة: '+((typeof studyMode!=='undefined'&&studyMode)?'شغال':'مقفول'));}]
];
function pcChatMarkdown(all){
  var out=['# محادثة أورا','','تاريخ التصدير: '+new Date().toLocaleString('ar-EG'),''];
  all.forEach(function(m){
    if(!m||!m.text||m.role==='day'){return;}
    var who=m.role==='user'?'فتحي':'أورا';
    var t=m.ts?(' ('+new Date(m.ts).toLocaleString('ar-EG')+')'):'';
    out.push('**'+who+'**'+t+':','',String(m.text),'');
  });
  return out.join('\n');
}
async function pcExportChat(){
  try{
    var all=(typeof DB!=='undefined'&&DB.all)?await DB.all():[];
    if(!all.length){pcToast('مفيش رسايل محفوظة تتصدر.');return;}
    var blob=new Blob([pcChatMarkdown(all)],{type:'text/markdown;charset=utf-8'});
    var a=document.createElement('a');a.href=URL.createObjectURL(blob);
    a.download='aura-chat-'+new Date().toISOString().slice(0,10)+'.md';
    document.body.appendChild(a);a.click();a.remove();
    setTimeout(function(){try{URL.revokeObjectURL(a.href);}catch(e){}},4000);
    pcToast('اتصدّرت '+all.length+' رسالة. الملف اتحفظ على جهازك بس.');
  }catch(e){pcToast('التصدير فشل: '+(e&&e.message||e));}
}
window.pcExportChat=pcExportChat;window.pcChatMarkdown=pcChatMarkdown;
/* Stop: every provider call goes through fetchT, so one registry of live controllers cancels the request.
   After a stop, fetchT refuses new calls until the next send() resets the flag, so a tool loop cannot keep going. */
var __live=[];
(function(){
  var orig=window.fetchT;if(typeof orig!=='function'||orig.__stopWrapped){return;}
  var w=function(url,opts,ms){
    if(window.__auraStopped){return Promise.reject(new DOMException('stopped','AbortError'));}
    var ac=new AbortController();opts=opts||{};
    var outer=opts.signal;if(outer){try{outer.addEventListener('abort',function(){ac.abort();});}catch(e){}}
    var t=setTimeout(function(){ac.abort();},ms);opts.signal=ac.signal;__live.push(ac);
    return fetch(url,opts).finally(function(){clearTimeout(t);var i=__live.indexOf(ac);if(i>=0){__live.splice(i,1);}});
  };
  w.__stopWrapped=true;window.fetchT=w;
})();
function pcStop(){
  if(!window.busy){pcToast('مفيش طلب شغال دلوقتي.');return false;}
  cancelSummary();window.__auraStopped=true;
  __live.slice().forEach(function(ac){try{ac.abort();}catch(e){}});
  try{if(typeof stopSpeech==='function'){stopSpeech();}}catch(e){}
  pcToast('وقفت الطلب.');return true;
}
window.pcStop=pcStop;
function pcStopBtn(){
  if($id('pcStopBtn')){return;}
  var b=document.createElement('button');b.id='pcStopBtn';b.type='button';b.textContent='إيقاف (Esc)';
  b.style.cssText='display:none;position:fixed;left:50%;transform:translateX(-50%);bottom:84px;z-index:45;background:#7f1d1d;color:#fff;border:0;border-radius:999px;padding:8px 18px;font-size:13px;cursor:pointer;box-shadow:0 6px 20px rgba(0,0,0,.45)';
  b.onclick=function(){pcStop();};document.body.appendChild(b);
  setInterval(function(){b.style.display=window.busy?'block':'none';},300);
}
/* Setup check. Runs only when he asks (palette). Ollama/custom: local calls only. Cloud: one read-only
   model-list request to the provider he picked, never a chat message and never to any other provider. */
async function pcHealth(){
  var sel=localStorage.getItem('aiProvider')||'gemini';var rows=[];
  function add(ok,t,m){rows.push([(ok===true?'تمام: ':ok===false?'ناقص: ':'')+t,m||'']);}
  function get(k){return (localStorage.getItem(k)||'').trim();}
  async function tryGet(url,headers){
    try{var r=await fetchT(url,{headers:headers||{}},8000);return {ok:r.ok,status:r.status,json:r.ok?await r.json().catch(function(){return null;}):null};}
    catch(e){return {ok:false,status:0,err:String(e&&e.name||e)};}
  }
  if(sel==='ollama'){
    var base=(get('ollamaUrl')||'http://localhost:11434').replace(/\/+$/,'');var model=get('ollamaModel')||'llama3.2';
    var r=await tryGet(base+'/api/tags');
    if(!r.ok){add(false,'Ollama مش بيرد على '+base,'اتأكد إنه شغال. ولو شغال، شغّله بالمتغير OLLAMA_ORIGINS='+location.origin+' عشان المتصفح يسمح.');}
    else{
      var names=((r.json&&r.json.models)||[]).map(function(m){return String(m.name||'');});
      add(true,'Ollama شغال ('+names.length+' موديل)','');
      var has=names.some(function(n){return n===model||n.split(':')[0]===model||n.indexOf(model+':')===0;});
      add(has,has?'الموديل '+model+' موجود':'الموديل '+model+' مش منزّل','لو ناقص: ollama pull '+model);
    }
    if(window.pcIsLocalProvider&&pcIsLocalProvider()){add(null,'الشات مش بيخرج من الكمبيوتر','ده عنوان محلي. المايك له إذن منفصل.');}else{add(null,'عنوان Ollama مش على نفس الكمبيوتر','الشات ومحتوى الملفات هيروحوا للعنوان اللي حطيته.');}
  }else if(sel==='custom'){
    var cu=get('customUrl');
    if(cu.indexOf('http')!==0){add(false,'عنوان السيرفر الخاص مش متحط','حطه في الإعدادات.');}
    else{var o;try{o=new URL(cu).origin;}catch(e){o='';}
      var r2=o?await tryGet(o+'/v1/models',get('customKey')?{Authorization:'Bearer '+get('customKey')}:{}):{ok:false};
      add(r2.ok,r2.ok?'السيرفر الخاص بيرد':'السيرفر الخاص مبيردش على '+(o||cu),r2.ok?'':'اتأكد من العنوان ومن إن السيرفر بيسمح للمتصفح (CORS).');}
  }else if(sel==='gemini'){
    var gk=get('geminiKey');
    if(!gk){add(false,'مفتاح Gemini مش متحط','الصقه في الإعدادات.');}
    else{var r3=await tryGet('https://generativelanguage.googleapis.com/v1beta/models?pageSize=1',{'x-goog-api-key':gk});
      add(r3.ok,r3.ok?'مفتاح Gemini اشتغل':'مفتاح Gemini مرفوض أو مفيش نت',r3.ok?'':'الحالة: '+(r3.status||r3.err||'؟'));}
  }else if(sel==='groq'||sel==='openrouter'){
    var kf=sel==='groq'?'groqKey':'orKey';var nm=sel==='groq'?'Groq':'OpenRouter';
    add(!!get(kf),get(kf)?'مفتاح '+nm+' متحط':'مفتاح '+nm+' مش متحط',get(kf)?'الاختبار الحقيقي إنك تبعت رسالة.':'الصقه في الإعدادات.');
  }else if(sel==='pollinations'){
    add(null,'Pollinations بدون مفتاح ممكن مايردش من المتصفح','الأضمن Ollama أو مفتاح Gemini مجاني.');
  }else{add(null,'مزود غير معروف: '+sel,'');}
  pcCard('فحص الإعدادات ('+sel+')',rows);
  return rows;
}
window.pcHealth=pcHealth;
/* Non-destructive new chat: same marker as Telegram /new. Stored messages, notes and tasks stay. */
async function pcNewChat(){
  if(window.busy){pcToast('في طلب شغال. وقّفه الأول.');return;}
  try{
    cancelSummary();if(typeof HIST!=='undefined'){HIST.length=0;}
    var c=$id('chat');if(c){c.innerHTML='';}
    await DB.setMeta('freshAt',Date.now());
    summary='';await DB.setMeta('summary','');
    sumCount=await DB.count();await DB.setMeta('sumCount',sumCount);
    pcToast('محادثة جديدة. الذاكرة المحفوظة زي ما هي.');
  }catch(e){pcToast('معرفتش أبدأ محادثة جديدة: '+(e&&e.message||e));}
}
async function pcWipeAll(){
  var ok=await confirmCard('مسح كل المحادثات والذاكرة','ده هيمسح كل الرسايل المحفوظة والملخص والذاكرة على الجهاز، ومفيش رجوع. الملاحظات والمهام مش هتتمسح. متأكد؟','امسح كل حاجة');
  if(!ok){pcToast('اتلغى. مفيش حاجة اتمسحت.');return;}
  try{await clearChat();}catch(e){pcToast('المسح فشل: '+(e&&e.message||e));}
}
window.pcNewChat=pcNewChat;window.pcWipeAll=pcWipeAll;
function pcApplyTheme(){try{document.documentElement.classList.toggle('auraLight',localStorage.getItem('aiTheme')==='light');}catch(e){}}
function pcTheme(){
  var light=localStorage.getItem('aiTheme')==='light';
  localStorage.setItem('aiTheme',light?'dark':'light');pcApplyTheme();
  pcToast(light?'الثيم الغامق.':'الثيم الفاتح (تجريبي).');
}
window.pcTheme=pcTheme;pcApplyTheme();
function pcCard(title,rows){
  var chat=$id('chat');if(!chat){return;}
  var d=document.createElement('div');d.className='msg bot pcCard';
  var h=document.createElement('div');h.className='pcCardH';h.textContent=title;d.appendChild(h);
  if(!rows.length){var e=document.createElement('div');e.className='pcCardE';e.textContent='مفيش حاجة هنا دلوقتي.';d.appendChild(e);}
  rows.forEach(function(r){var row=document.createElement('div');row.className='pcCardR';
    var a=document.createElement('span');a.className='t';a.textContent=r[0];
    var b=document.createElement('span');b.className='m';b.textContent=r[1]||'';
    row.appendChild(a);row.appendChild(b);d.appendChild(row);});
  chat.appendChild(d);chat.scrollTop=chat.scrollHeight;
}
function pcTasks(){
  var ts=[];try{ts=(typeof openTasks==='function')?openTasks():JSON.parse(localStorage.getItem('aiTasks')||'[]').filter(function(t){return !t.done;});}catch(e){ts=[];}
  pcCard('المهام المفتوحة ('+ts.length+')',ts.map(function(t,i){
    return [(i+1)+'. '+(t.title||'بدون عنوان'),['','عالية','متوسطة','منخفضة'][t.p||2]+(t.due?' · لحد '+t.due:'')];}));
}
function pcRoutines(){
  var rt=[];try{rt=JSON.parse(localStorage.getItem('aiRoutines')||'[]');}catch(e){rt=[];}
  pcCard('الروتين اليومي ('+rt.length+')',rt.map(function(r,i){return [(i+1)+'. '+r.time+' — '+(r.prompt||''),''];}));
}
window.pcTasks=pcTasks;window.pcRoutines=pcRoutines;
function pcPal(show){
  var p=$id('pcPal');if(!p){return;}
  if(!show){p.style.display='none';return;}
  p.style.display='flex';var q=$id('pcPalQ');q.value='';pcPalFilter('');q.focus();
}
function pcPalFilter(q){
  var list=$id('pcPalList');if(!list){return;}list.innerHTML='';
  q=String(q||'').trim().toLowerCase();
  CMDS.filter(function(c){return !q||c[0].toLowerCase().indexOf(q)>=0;}).forEach(function(c,i){
    var d=document.createElement('div');d.className='it'+(i===0?' sel':'');
    var a=document.createElement('span'),b=document.createElement('span');b.className='k';
    a.textContent=c[0];b.textContent=c[1]||'';d.appendChild(a);d.appendChild(b);
    d.onclick=function(){pcPal(false);c[2]();};
    list.appendChild(d);
  });
}
function pcRunFirst(){var list=$id('pcPalList');if(list&&list.firstChild){list.firstChild.click();}}
function pcKeys(){
  var box=$id('pcKeysBox');if(!box){return;}box.style.display='flex';
  var rows=[['Enter','إرسال'],['Shift+Enter','سطر جديد'],['Ctrl+K','لوحة الأوامر'],['Ctrl+,','الإعدادات'],['Ctrl+O','فتح ملف'],['Ctrl+Shift+O','فتح مجلد'],['Alt+M','الذاكرة'],['Esc','إغلاق']];
  var t=$id('pcKeysList');t.innerHTML='';
  rows.forEach(function(r){var d=document.createElement('div');d.className='it';var a=document.createElement('span'),b=document.createElement('span');b.className='k';a.textContent=r[1];b.textContent=r[0];d.appendChild(a);d.appendChild(b);t.appendChild(d);});
}
document.addEventListener('keydown',function(e){
  var k=String(e.key||'').toLowerCase();
  if((e.ctrlKey||e.metaKey)&&k==='k'){e.preventDefault();pcPal(true);return;}
  if((e.ctrlKey||e.metaKey)&&e.shiftKey&&k==='f'){e.preventDefault();if(window.pcSearch){pcSearch(true);}return;}
  if((e.ctrlKey||e.metaKey)&&e.key===','){e.preventDefault();toggleSettings();return;}
  if((e.ctrlKey||e.metaKey)&&k==='o'){e.preventDefault();if(e.shiftKey){pcOpenFolder();}else{pcOpenFile();}return;}
  if(e.altKey&&k==='m'){e.preventDefault();openMemory();return;}
  if(e.key==='Escape'){var skillCancel=$id('pcSkillsPreviewCancel');if(skillCancel){e.preventDefault();skillCancel.click();return;}var p=$id('pcPal');if(p&&p.style.display==='flex'){pcPal(false);return;}var kb=$id('pcKeysBox');if(kb&&kb.style.display==='flex'){kb.style.display='none';return;}if(typeof setOpen!=='undefined'&&setOpen){toggleSettings();return;}var mp=$id('memPage');if(mp&&mp.classList.contains('open')){closeMemory();return;}if(window.busy){pcStop();return;}try{closeDrawer();}catch(x){return;}}
  if(e.key==='?'&&!(e.target&&/INPUT|TEXTAREA/.test(e.target.tagName))){pcKeys();}
},true);
var deferred=null;
window.addEventListener('beforeinstallprompt',function(e){e.preventDefault();deferred=e;var b=$id('pcInstall');if(b){b.style.display='';}});
function pcInstall(){if(deferred){
    var d=deferred;deferred=null;
    try{d.prompt();}catch(e){}
    /* the install prompt takes focus to the toolbar; hand it back so Ctrl+K / Ctrl+Shift+F keep working */
    try{if(d.userChoice&&d.userChoice.then){d.userChoice.then(function(){var i=$id('input');if(i){setTimeout(function(){i.focus();},80);}});}}catch(e){}
    setTimeout(function(){var i=$id('input');if(i){i.focus();}},250);
    return;}pcToast('التثبيت بيشتغل لما الصفحة تتفتح من سيرفر (http/https) في Chrome أو Edge. من ملف مباشر مفيش تثبيت.');}
window.pcSpeak=function(text){
  if(window.Android&&Android.speak){try{Android.speak(text);return true;}catch(e){}}
  if('speechSynthesis' in window){try{var u=new SpeechSynthesisUtterance(String(text||'').slice(0,600));u.lang='ar-EG';u.rate=1;speechSynthesis.cancel();speechSynthesis.speak(u);return true;}catch(e){}}
  return false;
};

/* service worker: offline cache + install, only on http(s) */
if('serviceWorker' in navigator && location.protocol.indexOf('http')===0){
  window.addEventListener('load',function(){navigator.serviceWorker.register('sw.js').catch(function(e){console.log('[aura] sw',e&&e.message);});});
}

function pcAttachUI(){
  var chip=$id('attachChip'),row=$id('inputRow');if(!chip||!row||$id('pcAttachWrap')){return;}
  var wrap=document.createElement('div');wrap.id='pcAttachWrap';chip.parentNode.insertBefore(wrap,chip);wrap.appendChild(chip);
  var remove=document.createElement('button');remove.type='button';remove.id='pcAttachRemove';remove.textContent='×';remove.title='إزالة الملف المرفق';remove.setAttribute('aria-label','إزالة الملف المرفق');
  remove.onclick=function(){clearAttach();};wrap.appendChild(remove);
  function sync(){wrap.style.display=chip.style.display==='none'||!chip.textContent?'none':'flex';
    var r=row.getBoundingClientRect();wrap.style.bottom=Math.max(16,window.innerHeight-r.top+8)+'px';}
  new MutationObserver(sync).observe(chip,{attributes:true,childList:true,subtree:true,characterData:true});
  if(window.ResizeObserver){new ResizeObserver(sync).observe(row);}window.addEventListener('resize',sync);sync();
}
function pcBoot(){
  pcSetInput();pcWireInput();pcRebind();pcStopBtn();pcAttachUI();
  if(!$id('pcTip')){var t=document.createElement('div');t.id='pcTip';t.textContent='نسخة الكمبيوتر: Ctrl+K للأوامر، Enter يرسل، Shift+Enter سطر جديد';document.body.appendChild(t);setTimeout(function(){try{var e=$id('pcTip');if(e){e.style.opacity='0';setTimeout(function(){if(e&&e.parentNode){e.parentNode.removeChild(e);}},900);}}catch(x){}},7000);}
}

/* ===== skill pack from a local file (researcher idea: a loader, never a remote install) =====
   He picks a .md/.txt from his own computer and it is appended to his skills box.
   Nothing is fetched from the internet and nothing runs. */
window.pcReviewSkillsText=function(name,text){
  if($id('pcSkillsPreview')){return Promise.resolve(false);}
  return new Promise(function(resolve){
    var previous=document.activeElement,overlay=document.createElement('div');overlay.id='pcSkillsPreview';
    overlay.setAttribute('role','dialog');overlay.setAttribute('aria-modal','true');overlay.setAttribute('aria-labelledby','pcSkillsPreviewTitle');
    overlay.style.cssText='position:fixed;inset:0;background:rgba(2,6,23,.8);z-index:90;display:flex;align-items:center;justify-content:center;padding:20px;box-sizing:border-box;direction:rtl';
    var box=document.createElement('div');box.className='pcSkillsPreviewBox';box.style.cssText='width:min(760px,96vw);max-height:86vh;display:flex;flex-direction:column;background:#111a2b;color:#e2e8f0;border:1px solid #334155;border-radius:14px;padding:18px;box-sizing:border-box';
    var title=document.createElement('h3');title.id='pcSkillsPreviewTitle';title.textContent='مراجعة المهارات: '+name;title.style.cssText='margin:0 0 10px;font-size:17px;overflow-wrap:anywhere';
    var note=document.createElement('p');note.textContent='ده النص الكامل للملف. لو ضفته، هيوجّه ردود أورا وهيتبعت مع كلامك للمزود المختار. راجعه، ومتضيفش ملف مش واثق فيه.';note.style.cssText='font-size:14px;line-height:1.6;margin:0 0 10px';
    var body=document.createElement('pre');body.id='pcSkillsPreviewText';body.textContent=text;body.tabIndex=0;body.style.cssText='white-space:pre-wrap;overflow-wrap:anywhere;overflow:auto;min-height:80px;max-height:52vh;background:#0b1220;padding:12px;border:1px solid #334155;border-radius:10px;margin:0 0 12px;font-size:13px;line-height:1.6';
    var actions=document.createElement('div');actions.style.cssText='display:flex;gap:10px;flex-shrink:0';
    function button(label,id){var b=document.createElement('button');b.textContent=label;b.id=id;b.type='button';b.style.cssText='padding:10px 16px;border-radius:10px;border:1px solid #64748b;background:#334155;color:#fff;cursor:pointer';return b;}
    var cancel=button('إلغاء','pcSkillsPreviewCancel'),add=button('ضيف المهارات','pcSkillsPreviewAdd');
    function captureFocus(e){if(!overlay.contains(e.target)){cancel.focus();}}
    document.addEventListener('focusin',captureFocus);
    function finish(yes){document.removeEventListener('focusin',captureFocus);overlay.remove();if(previous&&previous.focus){previous.focus();}resolve(yes);}
    cancel.onclick=function(){finish(false);};add.onclick=function(){finish(true);};
    overlay.addEventListener('keydown',function(e){if(e.key!=='Tab'){return;}var focus=[body,cancel,add],i=focus.indexOf(document.activeElement);if(e.shiftKey&&i<=0){e.preventDefault();add.focus();}else if(!e.shiftKey&&i===2){e.preventDefault();body.focus();}});
    actions.appendChild(cancel);actions.appendChild(add);[title,note,body,actions].forEach(function(n){box.appendChild(n);});overlay.appendChild(box);document.body.appendChild(overlay);cancel.focus();
  });
};
window.pcLoadSkillsFile=function(){
  var inp=document.getElementById('pcSkillsFile');
  if(!inp){inp=document.createElement('input');inp.type='file';inp.id='pcSkillsFile';inp.accept='.md,.txt,text/plain,text/markdown';inp.style.display='none';document.body.appendChild(inp);
    inp.addEventListener('change',function(){
      var f=inp.files&&inp.files[0];
      if(!f){return;}
      if(f.size>200*1024){pcToast('الملف كبير أوي للمهارات (الحد 200 كيلو).');inp.value='';return;}
      var r=new FileReader();
      r.onload=async function(){
        var txt=String(r.result||'').trim();
        if(!txt){pcToast('الملف فاضي.');inp.value='';return;}
        var box=document.getElementById('skills');
        if(!box){pcToast('مفيش خانة مهارات.');inp.value='';return;}
        if(!await pcReviewSkillsText(f.name,txt)){pcToast('اتلغى. المهارات زي ما هي.');inp.value='';return;}
        var sep=box.value.trim()?'\n':'';
        box.value=box.value+sep+txt;
        try{localStorage.setItem('aiSkills',String(box.value||'').trim());}catch(e){}
        pcToast('اتضافت مهارات من '+f.name+' ('+txt.length+' حرف).');
        inp.value='';
      };
      r.onerror=function(){pcToast('مقدرتش أقرا الملف.');inp.value='';};
      r.readAsText(f,'utf-8');
    });
  }
  inp.click();
};
window.pcLoadSkills=window.pcLoadSkillsFile;


/* ===== search the conversation (PC feature): Ctrl+Shift+F =====
   Searches every message stored on this computer, newest first, and shows a snippet.
   The pure filter is exposed as pcSearchFilter so it can be tested without IndexedDB. */
function pcSearchFilter(all,q,limit){
  var needle=String(q||'').trim().toLowerCase();
  if(!needle){return [];}
  var out=[];
  for(var i=(all||[]).length-1;i>=0&&out.length<(limit||40);i--){
    var m=all[i];if(!m||!m.text){continue;}
    var t=String(m.text);
    var at=t.toLowerCase().indexOf(needle);
    if(at<0){continue;}
    var from=Math.max(0,at-40),to=Math.min(t.length,at+needle.length+60);
    out.push({role:m.role,ts:m.ts,snippet:(from>0?'…':'')+t.slice(from,to).replace(/\s+/g,' ')+(to<t.length?'…':''),text:t});
  }
  return out;
}
window.pcSearchFilter=pcSearchFilter;

window.pcSearch=async function(show){
  var box=$id('pcSearchBox');
  if(box){
    if(show===false){box.style.display='none';}
    else{box.style.display='flex';var i0=$id('pcSearchIn');if(i0){i0.value='';i0.focus();}}
    return;
  }
  box=document.createElement('div');box.id='pcSearchBox';
  box.style.cssText='position:fixed;inset:0;background:rgba(2,6,23,.72);display:flex;align-items:flex-start;justify-content:center;padding-top:10vh;z-index:70;direction:rtl';
  box.innerHTML='<div style="width:min(720px,92vw);background:#111a2b;border:1px solid #24314a;border-radius:14px;padding:12px;box-shadow:0 10px 40px rgba(0,0,0,.5)">'+
    '<input id="pcSearchIn" placeholder="دور في المحادثة..." style="width:100%;padding:12px;border:1px solid #334155;border-radius:10px;background:#0f172a;color:#e2e8f0;font-size:15px;box-sizing:border-box">'+
    '<div id="pcSearchList" style="margin-top:10px;max-height:52vh;overflow:auto;color:#cbd5e1;font-size:13.5px"></div></div>';
  document.body.appendChild(box);
  box.addEventListener('click',function(e){if(e.target===box){box.style.display='none';}});
  var inp=$id('pcSearchIn'),list=$id('pcSearchList'),t0=0;
  async function run(){
    var q=inp.value;
    if(!String(q).trim()){list.innerHTML='<div style="padding:6px;opacity:.7">اكتب كلمة وانا ادور في كل الرسايل المحفوظة على الجهاز</div>';return;}
    var all=[];try{all=await DB.all();}catch(e){}
    var hits=pcSearchFilter(all,q,40);
    list.innerHTML='';
    if(!hits.length){list.innerHTML='<div style="padding:6px;opacity:.7">مفيش نتائج.</div>';return;}
    var head=document.createElement('div');head.style.cssText='opacity:.7;margin-bottom:6px';
    head.textContent=hits.length+' نتيجة (الأحدث الأول)';
    list.appendChild(head);
    hits.forEach(function(h){
      var row=document.createElement('div');
      row.style.cssText='padding:8px 10px;border:1px solid #1f2a3d;border-radius:10px;margin-bottom:6px;cursor:pointer;background:#0f172a';
      var who=document.createElement('div');who.style.cssText='font-size:11.5px;opacity:.7;margin-bottom:3px';
      who.textContent=(h.role==='user'?'انا':(h.role==='model'?'أورا':'ملاحظة'))+(h.ts?' · '+new Date(h.ts).toLocaleString('ar-EG'):'');
      var sn=document.createElement('div');sn.textContent=h.snippet;
      row.appendChild(who);row.appendChild(sn);
      row.onclick=function(){try{if(typeof copyTxt==='function'){copyTxt(h.text);}else{navigator.clipboard.writeText(h.text);}pcToast('اتنسخت الرسالة كاملة.');}catch(e){}};
      list.appendChild(row);
    });
  }
  inp.addEventListener('input',function(){clearTimeout(t0);t0=setTimeout(run,180);});
  inp.addEventListener('keydown',function(e){if(e.key==='Escape'){box.style.display='none';}});
  list.innerHTML='<div style="padding:6px;opacity:.7">اكتب كلمة وانا ادور في كل الرسايل المحفوظة على الجهاز</div>';
  inp.focus();
  return true;
};

window.pcPal=pcPal;window.pcPalFilter=pcPalFilter;window.pcRunFirst=pcRunFirst;window.pcKeys=pcKeys;window.pcInstall=pcInstall;window.pcMic=pcMic;
if(!window.pcOpenFile){window.pcOpenFile=function(){pcToast('فتح الملفات هيتضاف في النسخة الجاية.');};}
if(!window.pcOpenFolder){window.pcOpenFolder=function(){pcToast('فتح المجلدات هيتضاف في النسخة الجاية.');};}
if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',pcBoot);}else{pcBoot();}
})();
