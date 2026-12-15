/* ===== AI providers ===== */
var PROVIDER_ORDER=['gemini','groq','openrouter','pollinations','custom','ollama'];
var currentProv='gemini';
function provCfg(p){
  var cfgs={
    gemini:{name:'Gemini',needsKey:true,keyField:'geminiKey',maxOut:2500,convMsgs:20,pageChars:9000},
    groq:{name:'Groq',needsKey:true,keyField:'groqKey',model:localStorage.getItem('groqModel')||'openai/gpt-oss-120b',url:'https://api.groq.com/openai/v1/chat/completions',maxOut:1500,convMsgs:12,pageChars:3000},
    openrouter:{name:'OpenRouter',needsKey:true,keyField:'orKey',model:localStorage.getItem('orModel')||'google/gemma-4-31b-it:free',url:'https://openrouter.ai/api/v1/chat/completions',maxOut:1500,convMsgs:12,pageChars:4000},
    pollinations:{name:'المجاني بدون مفتاح',needsKey:false,model:'openai',url:'https://text.pollinations.ai/openai',maxOut:500,convMsgs:12,pageChars:3000},
    ollama:{name:'Ollama على جهازك',needsKey:false,model:localStorage.getItem('ollamaModel')||'llama3.2',url:(localStorage.getItem('ollamaUrl')||'http://localhost:11434').replace(/\/+$/,'')+'/v1/chat/completions',maxOut:1500,convMsgs:12,pageChars:8000},
    custom:(function(){
      var cu=(localStorage.getItem('customUrl')||'').replace(/\/+$/,'');
      var u=/chat\/completions$/.test(cu)?cu:cu+'/chat/completions';
      return {name:'السيرفر الخاص',needsKey:false,keyField:'customKey',model:localStorage.getItem('customModel')||'qwen3:8b',url:u,maxOut:1500,convMsgs:12,pageChars:4000};
    })()
  };
  return cfgs[p];
}
function usable(p){
  var c=provCfg(p);
  if(!c){return false;}
  if(p==='custom'){return (localStorage.getItem('customUrl')||'').indexOf('http')===0;}
  if(p==='ollama'){return (localStorage.getItem('aiProvider')||'')==='ollama';} /* local server: only when he picks it, never as a silent fallback */
  if(!c.needsKey){return true;}
  return (localStorage.getItem(c.keyField)||'').length>8;
}
function buildOrder(){
  var sel=localStorage.getItem('aiProvider')||'gemini';
  var order=[];
  if(sel==='ollama'||sel==='custom'){
    /* local only: never fall through to a cloud provider, or file text would leave the PC */
    if(usable(sel)){order.push(sel);}
    return order;
  }
  if(usable(sel)){order.push(sel);}
  PROVIDER_ORDER.forEach(function(p){if(order.indexOf(p)<0&&usable(p)){order.push(p);}});
  return order;
}
function oaiTools(){
  return TOOLS[0].function_declarations.map(function(f){return {type:'function',function:{name:f.name,description:f.description,parameters:f.parameters}};});
}
var spokeThisReply=false;
var sq=[],sqBuf='',sqActive=false,sqSpeaking=false,sqDone=false,sqStarted=false,tmSend=0,tmChunk=0,tmDisp=0,tmAudio=0;
function sqReset(){sq=[];sqBuf='';sqActive=false;sqSpeaking=false;sqDone=false;sqStarted=false;}
function sqBegin(){if(sqActive){return;}sq=[];sqBuf='';sqActive=true;sqSpeaking=false;sqDone=false;sqStarted=false;}
function sqPump(){
  if(!sq.length){return;}
  var t=sq.splice(0).join(' ');sqSpeaking=true;
  if(!sqStarted){sqStarted=true;spokeThisReply=true;tmDisp=Date.now();dbg();}
  speakReply(t);
}
function sqPush(s){sq.push(s);if(!sqSpeaking){sqPump();}}
function sqFeed(txt){
  sqBuf+=txt;
  var re=/[.!?\u061F\u2026\n]+(?=\s)/g,m,cut=-1;
  while((m=re.exec(sqBuf))){var e=m.index+m[0].length;if(e>=14){cut=e;break;}}
  if(cut>0){var s=sqBuf.slice(0,cut).trim();sqBuf=sqBuf.slice(cut);if(s){sqPush(s);sqFeed('');}}
}
function sqFinish(){
  if(!sqActive){return;}
  var rest=sqBuf.trim();sqBuf='';if(rest){sq.push(rest);}
  sqDone=true;
  if(!sqSpeaking){
    if(sq.length){sqPump();}
    else if(sqStarted){sqActive=false;if(window.__onSpeakDone){window.__onSpeakDone();}}
    else{sqActive=false;}
  }
}
window.__onSpeakStart=function(){if(!tmAudio){tmAudio=Date.now();dbg();}};
async function readSSE(r){
  var rd=r.body.getReader(),dec=new TextDecoder(),buf='',parts=[],got=false;
  sqBegin();
  try{
    for(;;){
      var x=await rd.read();if(x.done){break;}
      buf+=dec.decode(x.value,{stream:true});
      var idx;
      while((idx=buf.indexOf('\n'))>=0){
        var line=buf.slice(0,idx).trim();buf=buf.slice(idx+1);
        if(line.indexOf('data:')!==0){continue;}
        var js=line.slice(5).trim();if(!js||js==='[DONE]'){continue;}
        var ev;try{ev=JSON.parse(js);}catch(e){continue;}
        var ps=(ev.candidates&&ev.candidates[0]&&ev.candidates[0].content&&ev.candidates[0].content.parts)||[];
        for(var pi=0;pi<ps.length;pi++){
          var p=ps[pi];
          if(p.functionCall){got=true;parts.push(p);}
          else if(p.text){
            got=true;
            if(!tmChunk){tmChunk=Date.now();dbg();}
            var last=parts[parts.length-1];
            if(last&&last.text!==undefined&&!last.functionCall){last.text+=p.text;}else{parts.push({text:p.text});}
            sqFeed(p.text);
          }
        }
      }
    }
  }catch(e){if(!got){throw e;}}
  if(!got){throw new Error('empty stream');}
  return {parts:parts};
}
async function chatGemini(sys,msgs,key){
  try{return await chatGeminiInner(sys,msgs,key);}
  finally{sqFinish();}
}
var GBAD={};
var AG_FINAL_HINT='المرحلة النهائية: مفيش أدوات تانية متاحة. لخّص لفتحي النتيجة من اللي جمعته في المحادثة، قول اللي نفع واللي فشل، ولو محتاج حاجة منه اسأله. متخترعش تفاصيل مش موجودة.';
async function agFinalGem(sys,conv,key){
  try{
    var mdl=GMODELS[gmIdx]||GMODELS[0];
    var r=await fetchT('https://generativelanguage.googleapis.com/v1beta/models/'+mdl+':generateContent',{
      method:'POST',headers:{'Content-Type':'application/json','x-goog-api-key':key},
      body:JSON.stringify({system_instruction:{parts:[{text:sys+'\n\n'+AG_FINAL_HINT}]},contents:conv,generationConfig:{maxOutputTokens:1200}})
    },25000);
    if(!r.ok){return '';}
    var j=await r.json();
    var parts=(j.candidates&&j.candidates[0]&&j.candidates[0].content&&j.candidates[0].content.parts)||[];
    return parts.filter(function(p){return p.text;}).map(function(p){return p.text;}).join('\n');
  }catch(e){return '';}
}
async function chatGeminiInner(sys,msgs,key){
  key=cleanKey(key);
  if(!modelsChecked){
    modelsChecked=true;
    var lr=await listGModels(key);
    if(lr.ok&&lr.list.length){GMODELS=lr.list;gmIdx=0;localStorage.setItem('aiGModels2',JSON.stringify(lr.list));addStep('🤖 '+lr.list[0]);}
    else if(!lr.ok&&lr.status>0){return {ok:false,err:'Gemini '+lr.msg};}
  }
  (function(){var gk2=liveOn?'aiGoodLive':'aiGoodChat';var gm=localStorage.getItem(gk2);var gi=gm?GMODELS.indexOf(gm):-1;
    if(gi>=0){gmIdx=gi;}
    else if(liveOn){var li=GMODELS.findIndex(function(n){return /lite/.test(n)&&!/latest/.test(n);});if(li>=0){gmIdx=li;}}})();
  (function(){var k=modeIdx();if(k>=0){gmIdx=k;}})();
  (function(){for(var q=0;q<GMODELS.length&&GBAD[GMODELS[gmIdx]]&&Date.now()-GBAD[GMODELS[gmIdx]]<90000;q++){gmIdx=(gmIdx+1)%GMODELS.length;}})();
  var conv=msgs.map(function(m){return {role:m.role,parts:[{text:m.text}]};});
  var reply='';
  try{
  agReset();
  for(var round=0;round<AG.maxSteps;round++){
    AGRUN.steps++;
    var r=null,tx='',sres=null;
    for(var mi=0;mi<GMODELS.length;mi++){
      try{
        r=await fetchT('https://generativelanguage.googleapis.com/v1beta/models/'+GMODELS[gmIdx]+(liveOn?':streamGenerateContent?alt=sse':':generateContent'),{
          method:'POST',headers:{'Content-Type':'application/json','x-goog-api-key':key},
          body:JSON.stringify({system_instruction:{parts:[{text:sys}]},contents:conv,tools:TOOLS,generationConfig:{maxOutputTokens:liveOn?400:1500}})
        },liveOn?6000:(mi<2?10000:25000));
      }catch(fe){
        if(spokeThisReply){return {ok:true,reply:reply};}
        if(fe&&fe.name==='AbortError'&&mi<GMODELS.length-1){GBAD[GMODELS[gmIdx]]=Date.now();addStep('⏱️ '+GMODELS[gmIdx]+' اتأخر، بجرب غيره');gmIdx=(gmIdx+1)%GMODELS.length;continue;}
        return {ok:false,err:'network '+(fe&&fe.name==='AbortError'?'انتهت المهلة':fe.message)};
      }
      if(r.ok){
        if(liveOn){try{sres=await readSSE(r);}catch(se){if(mi<GMODELS.length-1){addStep('stream '+GMODELS[gmIdx]+' '+((se&&se.message)||'')+', بجرب غيره');gmIdx=(gmIdx+1)%GMODELS.length;continue;}return {ok:false,err:'stream '+((se&&se.message)||se)};}}
        try{localStorage.setItem(liveOn?'aiGoodLive':'aiGoodChat',GMODELS[gmIdx]);}catch(e){}break;}
      tx=await r.text();
      if(spokeThisReply){return {ok:true,reply:reply};}
      if(/^(404|429|500|502|503|504)$/.test(String(r.status))||(r.status===400&&/model/i.test(tx))){GBAD[GMODELS[gmIdx]]=Date.now();gmIdx=(gmIdx+1)%GMODELS.length;if(mi<GMODELS.length-1){addStep('🔁 '+GMODELS[(gmIdx+GMODELS.length-1)%GMODELS.length]+': '+gerr(r.status,tx)+' | بجرب '+GMODELS[gmIdx]);continue;}}
      break;
    }
    if(!r.ok){return {ok:false,err:'Gemini '+gerr(r.status,tx)};}
    var parts;
    if(sres){parts=sres.parts;}else{var j=await r.json();parts=(j.candidates&&j.candidates[0]&&j.candidates[0].content&&j.candidates[0].content.parts)||[];}
    var calls=parts.filter(function(p){return p.functionCall;});
    var txt=parts.filter(function(p){return p.text;}).map(function(p){return p.text;}).join('\n');
    if(txt){reply=txt;}
    conv.push({role:'model',parts:parts});
    if(!calls.length){return {ok:true,reply:agFooter(reply)};}
    var resps=[];
    for(var ci=0;ci<calls.length;ci++){
      var fc=calls[ci].functionCall;
      var lbl=(STEP_LABELS[fc.name]||function(){return '⚙️ '+fc.name;})(fc.args||{});
      var st=addStep(lbl);
      var result=await agRunTool(fc.name,fc.args||{});
      st.textContent+=' ✓';
      resps.push({functionResponse:{name:fc.name,response:{result:typeof result==='string'?result:JSON.stringify(result)}}});
    }
    if(agLeft()<=1){resps.push({text:agNote()});}
    conv.push({role:'user',parts:resps});
  }
  var fin=await agFinalGem(sys,conv,key);
  return {ok:true,reply:agFooter(fin||reply||'(تم)')};
  }catch(e){return {ok:false,err:''+(e&&e.message||e)};}

}
async function agFinalOAI(P,convo,key,p){
  try{
    var headers={'Content-Type':'application/json'};
    if(key){headers['Authorization']='Bearer '+key;}
    if(p==='openrouter'){headers['HTTP-Referer']='https://github.com/fathy8111995555/nova-factory';headers['X-Title']='Mosaadi';}
    var body={model:P.model,messages:convo.concat([{role:'user',content:AG_FINAL_HINT}]),max_tokens:P.maxOut};
    var r=await fetchT(P.url,{method:'POST',headers:headers,body:JSON.stringify(body)},25000);
    if(!r.ok){return '';}
    var j=await r.json();
    var m=j.choices&&j.choices[0]&&j.choices[0].message;
    return (m&&m.content)||'';
  }catch(e){return '';}
}
async function chatOAI(p,sys,msgs,key){
  var P=provCfg(p);
  var convo=[{role:'system',content:sys}];
  msgs.forEach(function(m){convo.push({role:m.role==='model'?'assistant':'user',content:m.text});});
  var reply='';
  try{
  agReset();
  for(var round=0;round<AG.maxSteps;round++){
    AGRUN.steps++;
    var body={model:P.model,messages:convo,max_tokens:P.maxOut};
    if(!P.noTools){body.tools=oaiTools();body.tool_choice='auto';}
    var headers={'Content-Type':'application/json'};
    if(key){headers['Authorization']='Bearer '+key;}
    if(p==='openrouter'){headers['HTTP-Referer']='https://github.com/fathy8111995555/nova-factory';headers['X-Title']='Mosaadi';}
    var r=await fetchT(P.url,{method:'POST',headers:headers,body:JSON.stringify(body)},20000);
    if(!r.ok){var tx=await r.text();return {ok:false,err:P.name+' '+r.status+': '+tx.slice(0,100)};}
    var j=await r.json();
    var msg=j.choices&&j.choices[0]&&j.choices[0].message;
    if(!msg){return {ok:false,err:P.name+': رد فاضي'};}
    if(msg.content){reply=msg.content;}
    convo.push(msg);
    var calls=msg.tool_calls||[];
    if(!calls.length){return {ok:true,reply:agFooter(reply)};}
    for(var ci=0;ci<calls.length;ci++){
      var tc=calls[ci];
      var args={};try{args=JSON.parse(tc.function.arguments||'{}');}catch(pe){}
      var lbl=(STEP_LABELS[tc.function.name]||function(){return '⚙️ '+tc.function.name;})(args);
      var st=addStep(lbl);
      var result=await agRunTool(tc.function.name,args);
      st.textContent+=' ✓';
      convo.push({role:'tool',tool_call_id:tc.id,content:typeof result==='string'?result:JSON.stringify(result)});
    }
    if(agLeft()<=1){convo.push({role:'user',content:agNote()});}
  }
  var fin2=await agFinalOAI(P,convo,key,p);
  return {ok:true,reply:agFooter(fin2||reply||'(تم)')};
  }catch(e){return {ok:false,err:''+(e&&e.message||e)};}
}

/* ===== voice ===== */
var voiceOn=localStorage.getItem('aiVoice')!=='0';
setVoiceIcon();
function toggleVoice(){
  voiceOn=!voiceOn;
  localStorage.setItem('aiVoice',voiceOn?'1':'0');
  setVoiceIcon();
  if(!voiceOn&&window.Android&&Android.stopSpeaking){stopSpeech();}
}
var listening=false;
function setMic(on){
  listening=on;
  var b=document.getElementById('micBtn');
  setIcon('micBtn',on?'stop':'mic');b.classList.toggle('on',on);
}
function toggleMic(){openLive();}
var naturalOn=localStorage.getItem('aiNatural')!=='0';
function renderNatural(){
  var b=document.getElementById('naturalBtn');
  b.textContent=naturalOn?'الصوت الناعم شغال':'الصوت الناعم مقفول';
  b.style.background=naturalOn?'#059669':'#334155';
}
function toggleNatural(){
  naturalOn=!naturalOn;localStorage.setItem('aiNatural',naturalOn?'1':'0');renderNatural();
  if(!naturalOn&&window.Android&&Android.stopSpeaking){stopSpeech();}
}
var speakWatch=null,nbSkip=false;
window.stopSpeech=function(){sqReset();if(window.Android&&Android.stopSpeaking){Android.stopSpeaking();}};
function speakReply(text){
  ttsOn=true;clearTimeout(ttsT);ttsT=setTimeout(function(){ttsOn=false;},90000);
  if(!window.Android){return;}
  clearTimeout(speakWatch);
  if(liveOn){setLiveState('speaking');}
  speakWatch=setTimeout(function(){if(liveOn&&liveState==='speaking'){liveListen();return;}addStep('⚠️ الصوت ما اشتغلش. جرب زرار "اختبار الصوت" في ⚙️، وتأكد إن صوت الميديا مش مكتوم، أو اقفل الصوت الناعم من ⚙️ عشان يتكلم بصوت الموبايل.');},15000+String(text||'').length*90);
  if(!nbSkip&&window.nbEnabled&&nbEnabled()){nbSpeak(text).catch(function(e){addStep('الصوت الأوفلاين وقف ('+(e&&e.message||e)+')، بحوّل لصوت Gemini');nbSkip=true;try{speakReply(text);}finally{nbSkip=false;}});return;}
  var gk=localStorage.getItem('geminiKey')||'';
  if(naturalOn&&gk&&Android.speakGemini){Android.speakGemini(text,gk,localStorage.getItem('aiGeminiVoice')||'Achernar');return;}
  if(naturalOn&&Android.speakNatural){Android.speakNatural(text);return;}
  if(Android.speak){Android.speak(text);}
}
renderNatural();
var GVOICES=[['Achernar','ناعمة - بنت'],['Sulafat','دافية - بنت'],['Vindemiatrix','لطيفة - بنت'],['Aoede','منعشة - بنت'],['Leda','شابة - بنت'],['Despina','سلسة - بنت'],['Kore','ثابتة - بنت'],['Puck','مرحة - ولد'],['Charon','هادي ومعلوماتي - ولد'],['Achird','ودود - ولد'],['Orus','حازم - ولد'],['Iapetus','واضح - ولد'],['Algieba','ناعم - ولد']];
(function(){
  var gv=document.getElementById('geminiVoice');
  GVOICES.forEach(function(v){var o=document.createElement('option');o.value=v[0];o.textContent=v[0]+' ('+v[1]+')';gv.appendChild(o);});
  gv.value=localStorage.getItem('aiGeminiVoice')||'Achernar';
  gv.onchange=function(){localStorage.setItem('aiGeminiVoice',gv.value);if(window.Android){speakReply('أهلا يا فتحي، دي نبرة صوتي الجديدة. عاجباك؟');}};
  document.getElementById('deviceVoice').onchange=function(){
    var v=this.value;localStorage.setItem('aiDeviceVoice',v);
    if(window.Android&&Android.setTtsVoice){Android.setTtsVoice(v);}
  };
})();
function loadDeviceVoices(){
  var dv=document.getElementById('deviceVoice');
  if(dv.options.length>1){return;}
  if(!window.Android||!Android.listArabicVoices){var o=document.createElement('option');o.textContent='(متاح بعد تحديث التطبيق وفتح الإعدادات تاني)';o.disabled=true;dv.appendChild(o);return;}
  try{
    var names=JSON.parse(Android.listArabicVoices()||'[]');
    names.forEach(function(n){var o=document.createElement('option');o.value=n;o.textContent=n;dv.appendChild(o);});
    dv.value=localStorage.getItem('aiDeviceVoice')||'';
  }catch(e){}
}
localStorage.setItem('aiWake','0');var wakeOn=false;
var wakeFallback=null;
function renderWake(){
  return;
  var wt=document.getElementById('wakeTop');if(wt){wt.classList.toggle('on',wakeOn);}
  var b=document.getElementById('wakeBtn');
  b.textContent=wakeOn?'إيقاف نداء Nova':'تشغيل نداء Nova';
  b.style.background=wakeOn?'#dc2626':'#334155';
}
var ttsOn=false,ttsT=null;
function startListening(){if(window.Android&&Android.startVoiceInput&&!listening){Android.startVoiceInput();if(wakeOn){listening=true;var b=document.getElementById('micBtn');if(b&&!b.classList.contains('on')){setMic(true);}}else{setMic(true);}}}
function toggleWake(){
  wakeOn=false;return;
  if(liveOn){addStep('اقفل المحادثة الصوتية الأول عشان تشغل وضع النداء.');return;}
  wakeOn=!wakeOn;localStorage.setItem('aiWake',wakeOn?'1':'0');renderWake();
  if(wakeOn){
    if(!voiceOn){voiceOn=true;localStorage.setItem('aiVoice','1');setVoiceIcon();}
    addMsg('bot','وضع نداء Nova شغال. قول "نوفا" وبعدين طلبك، وهرد بصوت. الوضع ده بيشتغل والتطبيق مفتوح بس.');
    startListening();
  }else{
    if(listening&&window.Android&&Android.stopVoiceInput){Android.stopVoiceInput();setMic(false);}
    if(wakeFallback){clearTimeout(wakeFallback);wakeFallback=null;}
  }
}
function wakeResume(ms){
  if(wakeFallback){clearTimeout(wakeFallback);}
  wakeFallback=setTimeout(function wk(){wakeFallback=null;if(!wakeOn){return;}
    if(busy||ttsOn||liveOn){wakeFallback=setTimeout(wk,800);dbg();return;}
    startListening();dbg();},ms||800);
}
window.__onRms=function(v){if(liveOn&&liveState==='listening'){var t=Math.max(0,Math.min(1,(v+1)/9));if(t>orbLvl){orbLvl=t;}}};
var livePT=null,dbgOn=localStorage.getItem('aiDebug')==='1',dbgErr='-',dbgRs=0;
function dbg(){var d=document.getElementById('dbg');if(!d){return;}d.style.display=(dbgOn&&(liveOn||wakeOn||GLS.st==='f'))?'block':'none';d.textContent='state='+(liveOn?liveState:(wakeOn?(ttsOn?'wake-speaking':busy?'wake-thinking':listening?'wake-listening':'wake-gap'):'idle'))+' err='+dbgErr+' restarts='+dbgRs+' model='+(GMODELS[gmIdx]||'-')+(tmSend?(' | chunk='+(tmChunk?(tmChunk-tmSend)+'ms':'-')+' say='+(tmDisp?(tmDisp-tmSend)+'ms':'-')+' audio='+(tmAudio?(tmAudio-tmSend)+'ms':'-')):'');}
function toggleDbg(){dbgOn=!dbgOn;localStorage.setItem('aiDebug',dbgOn?'1':'0');var b=document.getElementById('dbgBtn');if(b){b.textContent=dbgOn?'إخفاء سطر التشخيص':'إظهار سطر التشخيص';}dbg();}
window.__onPartial=function(t){
  if(liveOn&&liveState==='listening'){
    liveErr=0;setCaption(t);
    clearTimeout(livePT);
    livePT=setTimeout(function(){
      if(liveOn&&liveState==='listening'&&t&&t.trim()){
        if(window.Android&&Android.stopVoiceInput){Android.stopVoiceInput();}
        liveSend(t.trim());
      }
    },2000);
  }
};
window.__onVoice=function(text){
  if(liveOn){
    if(liveState!=='listening'){return;}
    clearTimeout(livePT);liveErr=0;
    if(text&&text.trim()){liveSend(text.trim());}else{setTimeout(liveListen,300);}
    return;
  }
  if(wakeOn){listening=false;}else{setMic(false);}
  if(wakeOn){
    var t=(text||'').trim();
    var m=t.match(/^(نوفا|نوفه|nova)(?:[\s،,.\-:]+|$)(.*)$/i);
    if(m&&m[2]){
      document.getElementById('input').value=m[2];send();
      wakeResume(25000);
    }else{
      wakeResume(900);
    }
    return;
  }
  if(text){document.getElementById('input').value=text;send();}
};
window.__onVoiceError=function(code){
  if(liveOn){
    if(liveState!=='listening'){return;}
    dbgErr=code;dbgRs++;dbg();
    liveErr++;
    if(code===9||code===12||liveErr>15){endLive();addMsg('bot','المحادثة الصوتية وقفت ('+code+'). تأكد إن صلاحية الميكروفون مسموحة وجرب تاني.');}
    else{setTimeout(liveListen,code===7||code===6?250:(code===11||code===8?1800:800));}
    return;
  }
  if(wakeOn){
    listening=false;dbgErr=code;dbgRs++;dbg();
    if(code===9){wakeOn=false;localStorage.setItem('aiWake','0');renderWake();setMic(false);addMsg('bot','وضع النداء وقف: الميكروفون مش مسموح. فعّل الصلاحية وجرب تاني.');return;}
    wakeResume(code===7||code===6?700:1500);
  }
  else{setMic(false);addMsg('bot','مسمعتش كويس، حاول تاني.');}
};
window.__onSpeakDone=function(){ttsOn=false;clearTimeout(speakWatch);if(sqActive){sqSpeaking=false;if(sq.length){sqPump();return;}if(!sqDone){return;}sqActive=false;}if(liveOn){if(liveState==='speaking'){setTimeout(function(){if(liveOn&&liveState==='speaking'){liveListen();}},500);}return;}if(wakeOn){wakeResume(400);}};
renderWake();
if(wakeOn){setTimeout(function(){if(wakeOn)startListening();},1000);}

/* ===== adhkar ===== */
var adhkarOn=localStorage.getItem('aiAdhkar')==='1';
document.getElementById('adhkarM').value=localStorage.getItem('aiAdhkarM')||'06:00';
document.getElementById('adhkarE').value=localStorage.getItem('aiAdhkarE')||'17:00';
function renderAdhkar(){
  var b=document.getElementById('adhkarBtn');
  b.textContent=adhkarOn?'إيقاف الأذكار (شغالة)':'تشغيل الأذكار';
  b.style.background=adhkarOn?'#dc2626':'#334155';
}
function mins(id){var v=document.getElementById(id).value.split(':');return (parseInt(v[0]||'0',10)*60)+(parseInt(v[1]||'0',10));}
function toggleAdhkar(){
  adhkarOn=!adhkarOn;
  localStorage.setItem('aiAdhkar',adhkarOn?'1':'0');
  localStorage.setItem('aiAdhkarM',document.getElementById('adhkarM').value);
  localStorage.setItem('aiAdhkarE',document.getElementById('adhkarE').value);
  renderAdhkar();
  if(!window.Android||!Android.scheduleAdhkar){addMsg('bot','الأذكار محتاجة تحديث التطبيق.');adhkarOn=false;localStorage.setItem('aiAdhkar','0');renderAdhkar();return;}
  if(adhkarOn){Android.scheduleAdhkar(mins('adhkarM'),mins('adhkarE'));addMsg('bot','الأذكار اتفعلت. هتوصلك بالصوت كل يوم في المواعيد اللي اخترتها، حتى لو التطبيق مقفول.');}
  else{Android.cancelAdhkar();addMsg('bot','الأذكار اتقفلت.');}
}
renderAdhkar();


/* ===== attach file/image + morning summary ===== */
var pendingAttach=null;
function clearAttach(){pendingAttach=null;var c=document.getElementById('attachChip');c.style.display='none';c.textContent='';document.getElementById('attachFile').value='';}
document.getElementById('attachFile').addEventListener('change',function(ev){
  var f=ev.target.files&&ev.target.files[0];if(!f){return;}
  var c=document.getElementById('attachChip');
  if(f.type&&f.type.indexOf('image/')===0){
    var img=new Image();var url=URL.createObjectURL(f);
    img.onload=function(){
      var mx=1280,sc=Math.min(1,mx/Math.max(img.width,img.height));
      var cv=document.createElement('canvas');cv.width=Math.round(img.width*sc);cv.height=Math.round(img.height*sc);
      cv.getContext('2d').drawImage(img,0,0,cv.width,cv.height);
      var data=cv.toDataURL('image/jpeg',0.85).split(',')[1];
      URL.revokeObjectURL(url);
      pendingAttach={name:f.name||'image',image:data};
      c.textContent='📎 صورة: '+pendingAttach.name+' (اكتب سؤالك أو دوس إرسال للتلخيص)';c.style.display='block';
    };
    img.onerror=function(){addMsg('bot','معرفتش أفتح الصورة دي.');clearAttach();};
    img.src=url;
  }else if((f.type==='application/pdf')||/\.pdf$/i.test(f.name||'')){
    c.textContent='📎 بقرا الـ PDF...';c.style.display='block';
    pdfText(f).then(function(t){
      if(!t.trim()){addMsg('bot','الـ PDF ده مفيهوش نص قابل للقراءة (ممكن يكون صور ممسوحة).');clearAttach();return;}
      if(studyMode){saveStudyDoc(f.name||'file.pdf',t);addMsg('bot','اتحفظ كمرجع مذاكرة: '+(f.name||'file.pdf')+'. اسألني عنه.');clearAttach();return;}
      pendingAttach={name:f.name||'file.pdf',text:t.slice(0,30000),cut:t.length>30000};
      c.textContent='📎 PDF: '+pendingAttach.name+' (اكتب سؤالك أو دوس إرسال للتلخيص)';
    }).catch(function(e){addMsg('bot','معرفتش أقرا الـ PDF: محتاج نت عشان أحمل القارئ. ('+(e&&e.message||e)+')');clearAttach();});
  }else{
    var rd=new FileReader();
    rd.onload=function(){
      var t=String(rd.result||'');
      if(t.indexOf('\u0000')>=0){addMsg('bot','الملف ده مش نصي (مثلا PDF أو Word). أنا بقرا النصوص والصور بس دلوقتي.');clearAttach();return;}
      var cut=t.length>30000;
      if(studyMode){saveStudyDoc(f.name||'file',t);addMsg('bot','اتحفظ كمرجع مذاكرة: '+(f.name||'file')+'. اسألني عنه.');clearAttach();return;}
      pendingAttach={name:f.name||'file',text:t.slice(0,30000),cut:cut};
      c.textContent='📎 ملف: '+pendingAttach.name+(cut?' (اتقص لأول 30 ألف حرف)':'')+' (اكتب سؤالك أو دوس إرسال للتلخيص)';c.style.display='block';
    };
    rd.onerror=function(){addMsg('bot','معرفتش أقرا الملف ده.');clearAttach();};
    rd.readAsText(f);
  }
});
async function describeImage(b64,q){
  /* Privacy: an image is raw personal data. It goes to Gemini only when Gemini is the provider
     Fathy picked himself. On a local model nothing leaves the PC, and we never reroute it. */
  var sel=localStorage.getItem('aiProvider')||'gemini';
  if(sel==='ollama'||sel==='custom'){
    return {ok:false,err:'وضع الموديل المحلي شغال، والصورة مش بتتبعت لأي مكان. لو عايزني أقرا الصورة حوّل المزود لـ Gemini من الإعدادات، أو قولي إيه اللي محتاجه منها.'};
  }
  if(sel!=='gemini'){
    return {ok:false,err:'قراءة الصور شغالة على Gemini بس، والمزود اللي مختاره دلوقتي هو '+((typeof provCfg==='function'&&provCfg(sel)&&provCfg(sel).name)||sel)+'. مش هبعت صورتك لمزود تاني من غير ما تختاره.'};
  }
  var key=localStorage.getItem('geminiKey')||'';
  if(!key){return {ok:false,err:'الصور محتاجة مفتاح Gemini في الإعدادات'};}
  try{
    var r=await fetch('https://generativelanguage.googleapis.com/v1beta/models/'+GMODELS[gmIdx]+':generateContent?key='+encodeURIComponent(key),{
      method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify({contents:[{role:'user',parts:[{inline_data:{mime_type:'image/jpeg',data:b64}},{text:(q||'لخص الصورة دي واوصف أهم حاجة فيها واكتب أي نص ظاهر فيها')+' (رد بالعربي)'}]}],generationConfig:{maxOutputTokens:1200}})
    });
    if(!r.ok){var tx=await r.text();return {ok:false,err:'Gemini '+r.status+': '+tx.slice(0,100)};}
    var j=await r.json();
    var parts=(j.candidates&&j.candidates[0]&&j.candidates[0].content&&j.candidates[0].content.parts)||[];
    var out=parts.filter(function(p){return p.text;}).map(function(p){return p.text;}).join('\n');
    return out?{ok:true,text:out}:{ok:false,err:'مفيش رد من Gemini على الصورة'};
  }catch(e){return {ok:false,err:''+(e&&e.message||e)};}
}
function getPos(){
  return new Promise(function(res){
    var done=false;function fin(v){if(!done){done=true;res(v);}}
    setTimeout(function(){fin(null);},8000);
    try{navigator.geolocation.getCurrentPosition(function(p){fin({lat:p.coords.latitude,lon:p.coords.longitude,gps:true});},function(){fin(null);},{timeout:7000,maximumAge:600000});}catch(e){fin(null);}
  });
}
var WCODE={0:'صافي',1:'صافي غالبا',2:'غيم متفرق',3:'غيم كتير',45:'ضباب',48:'ضباب',51:'رذاذ خفيف',53:'رذاذ',55:'رذاذ كتير',61:'مطر خفيف',63:'مطر',65:'مطر غزير',80:'زخات مطر',81:'زخات مطر',82:'زخات غزيرة',95:'عواصف رعدية',96:'عواصف رعدية',99:'عواصف رعدية'};
async function morningInfo(){
  var d=new Date();
  var out='التاريخ: '+d.toLocaleDateString('ar-EG',{weekday:'long',day:'numeric',month:'long',year:'numeric'})+'.';
  var pos=await getPos();var where=pos?'مكانك':'طنطا (مفيش GPS)';
  if(!pos){pos={lat:30.79,lon:31.0};}
  try{
    var r=await nativeFetch('https://api.open-meteo.com/v1/forecast?latitude='+pos.lat.toFixed(3)+'&longitude='+pos.lon.toFixed(3)+'&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&timezone=auto&forecast_days=1');
    if(r.ok){
      var w=JSON.parse(r.body);
      out+=' الطقس في '+where+': دلوقتي '+Math.round(w.current.temperature_2m)+' درجة، النهاردة من '+Math.round(w.daily.temperature_2m_min[0])+' لـ '+Math.round(w.daily.temperature_2m_max[0])+' ('+(WCODE[w.daily.weather_code[0]]||'متغير')+')، احتمال مطر '+(w.daily.precipitation_probability_max[0]||0)+'%.';
    }else{out+=' الطقس مش متاح دلوقتي (مفيش نت).';}
  }catch(e){out+=' الطقس مش متاح دلوقتي.';}
  var notes=[];try{notes=JSON.parse(localStorage.getItem('aiNotes')||'[]');}catch(e){}
  var otl=openTasks();if(otl.length){out+=' مهامك المفتوحة بالأولوية: '+otl.slice(0,6).map(function(t,i){return (i+1)+') '+t.title;}).join(' | ')+'.';}
  out+=notes.length?(' ملاحظاتك المحفوظة (آخر '+Math.min(5,notes.length)+'): '+notes.slice(-5).map(function(n,i){return (i+1)+') '+n.text;}).join(' | ')):' مفيش ملاحظات محفوظة.';
  out+=' (مفيش وصول لتقويمك أو مهامك الخارجية، قول ده لفتحي لو سأل.)';
  return out;
}
var morningOn=localStorage.getItem('aiMorning')==='1';
(function(){var t=localStorage.getItem('aiMorningT');if(t){document.getElementById('morningT').value=t;}})();
function renderMorning(){var b=document.getElementById('morningBtn');b.textContent=morningOn?'إيقاف ملخص الصبح (شغال)':'تشغيل ملخص الصبح';b.style.background=morningOn?'#dc2626':'#334155';}
function toggleMorning(){
  if(!window.Android||!Android.scheduleMorning){addMsg('bot','ملخص الصبح محتاج تحديث التطبيق.');return;}
  morningOn=!morningOn;
  localStorage.setItem('aiMorning',morningOn?'1':'0');
  localStorage.setItem('aiMorningT',document.getElementById('morningT').value);
  renderMorning();
  if(morningOn){Android.scheduleMorning(mins('morningT'));addMsg('bot','ملخص الصبح اتفعل. هيجيلك إشعار كل يوم في الميعاد، ولما تفتح التطبيق بعده هقولك الملخص بصوت.');}
  else{Android.cancelMorning();addMsg('bot','ملخص الصبح اتقفل.');}
}
renderMorning();
async function autoMorning(){
  if(!morningOn||busy||!ready){return;}
  var d=new Date();var key=d.getFullYear()+'-'+(d.getMonth()+1)+'-'+d.getDate();
  if(localStorage.getItem('aiMorningDone')===key){return;}
  if(d.getHours()*60+d.getMinutes()<mins('morningT')){return;}
  localStorage.setItem('aiMorningDone',key);
  var inp=document.getElementById('input');inp.value='اديني ملخص الصبح بتاعي: التاريخ والطقس وملاحظاتي، باختصار وبصوت.';
  send();
}
setInterval(function(){if(!document.hidden){autoMorning();}},60000);
setTimeout(autoMorning,4000);


/* ===== quick talk, prayer alerts, pdf ===== */
var qtOn=localStorage.getItem('aiQT')==='1';
function renderQT(){var b=document.getElementById('qtBtn');b.textContent=qtOn?'إيقاف زرار التكلم السريع (شغال)':'تشغيل زرار التكلم السريع';b.style.background=qtOn?'#dc2626':'#334155';}
function toggleQT(){
  if(!window.Android||!Android.quickTalk){addMsg('bot','محتاج تحديث التطبيق.');return;}
  qtOn=!qtOn;localStorage.setItem('aiQT',qtOn?'1':'0');Android.quickTalk(qtOn);renderQT();
  addMsg('bot',qtOn?'اتفعل. هتلاقي إشعار ثابت اسمه Nova، دوس عليه وتكلم.':'زرار التكلم السريع اتقفل.');
}
renderQT();
window.__quickTalk=function(){if(!listening){try{toggleMic();}catch(e){}}};
setTimeout(function(){try{if(window.Android&&Android.consumeQuickTalk&&Android.consumeQuickTalk()){window.__quickTalk();}}catch(e){}},2500);
var prayOn=localStorage.getItem('aiPray')==='1';
var PNAMES=[['Fajr','الفجر'],['Dhuhr','الظهر'],['Asr','العصر'],['Maghrib','المغرب'],['Isha','العشاء']];
function renderPray(){var b=document.getElementById('prayBtn');b.textContent=prayOn?'إيقاف تنبيه الصلاة (شغال)':'تشغيل تنبيه الصلاة';b.style.background=prayOn?'#dc2626':'#334155';}
async function schedulePrayer(){
  if(!prayOn||!window.Android||!Android.scheduleReminder){return 'no';}
  var pos=await getPos();if(!pos){pos={lat:30.79,lon:31.0};}
  var count=0;
  for(var d=0;d<3;d++){
    var dt=new Date(Date.now()+d*86400000);
    var ds=('0'+dt.getDate()).slice(-2)+'-'+('0'+(dt.getMonth()+1)).slice(-2)+'-'+dt.getFullYear();
    try{
      var r=await nativeFetch('https://api.aladhan.com/v1/timings/'+ds+'?latitude='+pos.lat.toFixed(3)+'&longitude='+pos.lon.toFixed(3)+'&method=5');
      if(!r.ok){continue;}
      var t=JSON.parse(r.body).data.timings;
      for(var i=0;i<PNAMES.length;i++){
        var hm=(t[PNAMES[i][0]]||'').split(' ')[0].split(':');
        var when=new Date(dt.getFullYear(),dt.getMonth(),dt.getDate(),parseInt(hm[0],10),parseInt(hm[1],10)-10,0).getTime();
        var delay=when-Date.now();
        if(delay>5000){Android.scheduleReminder(8000+d*10+i,'باقي 10 دقايق على أذان '+PNAMES[i][1],'باقي عشر دقايق على أذان '+PNAMES[i][1],delay,true);count++;}
      }
    }catch(e){}
  }
  return count;
}
async function togglePray(){
  if(!window.Android||!Android.scheduleReminder){addMsg('bot','محتاج تحديث التطبيق.');return;}
  prayOn=!prayOn;localStorage.setItem('aiPray',prayOn?'1':'0');renderPray();
  if(prayOn){var n=await schedulePrayer();addMsg('bot',(n&&n!=='no')?('اتجدولت '+n+' تنبيه صلاة (3 أيام قدام) بالصوت، مواقيت الهيئة المصرية حسب موقعك أو طنطا. افتح التطبيق كل يومين تلات عشان تتجدد.'):'معرفتش أجيب المواقيت (محتاج نت). جرب تاني.');}
  else{addMsg('bot','تنبيه الصلاة اتقفل. التنبيهات المجدولة قبل كده ممكن تيجي لحد ما تخلص (3 أيام بالكتير).');}
}
renderPray();
setTimeout(function(){if(prayOn){schedulePrayer();}},6000);
function loadScript(u){return new Promise(function(res,rej){var s=document.createElement('script');s.src=u;s.onload=res;s.onerror=function(){rej(new Error('offline'));};document.head.appendChild(s);});}
async function pdfText(file){
  if(!window.pdfjsLib){await loadScript('https://cdn.jsdelivr.net/npm/pdfjs-dist@3.11.174/build/pdf.min.js');}
  pdfjsLib.GlobalWorkerOptions.workerSrc='https://cdn.jsdelivr.net/npm/pdfjs-dist@3.11.174/build/pdf.worker.min.js';
  var buf=await file.arrayBuffer();
  var pdf=await pdfjsLib.getDocument({data:buf,disableWorker:true}).promise;
  var out='';
  for(var p=1;p<=Math.min(pdf.numPages,40)&&out.length<30000;p++){
    var pg=await pdf.getPage(p);var tc=await pg.getTextContent();
    out+=tc.items.map(function(i){return i.str;}).join(' ')+'\n';
  }
  return out;
}

