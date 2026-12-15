/* PC backups: local downloads, validated imports, atomic chat replacement. */
(function(){
if(!window.ISPC){return;}
var MAX=20*1024*1024;
var EXTRA=['aiIncome','aiBills','aiCards','aiProjects','aiTime','aiWird','aiHifz','aiMuh'];
var OBJECTS=['aiBudget','aiTasbeeh'];
function dataKeys(){return BKEYS.concat(EXTRA,OBJECTS);}
function readData(){var data={};dataKeys().forEach(function(k){var raw=localStorage.getItem(k);data[k]=raw===null?(OBJECTS.indexOf(k)>=0?{}:[]):JSON.parse(raw);});return data;}
function validateExtra(k,a){
 if(OBJECTS.indexOf(k)>=0){if(!a||typeof a!=='object'||Array.isArray(a)||Object.keys(a).length>10000){throw Error('bad object');}Object.keys(a).forEach(function(n){if(typeof a[n]!=='number'||!isFinite(a[n])){throw Error('bad amount');}});return;}
 if(!Array.isArray(a)||a.length>10000){throw Error('bad collection');}
 a.forEach(function(r){if(!r||typeof r!=='object'||Array.isArray(r)){throw Error('bad record');}
 function t(n){return typeof r[n]==='string';}function n(v){return typeof r[v]==='number'&&isFinite(r[v]);}
 var ok=k==='aiIncome'?n('amount')&&n('ts'):k==='aiBills'?t('name')&&t('due')&&/^\d{4}-\d{2}-\d{2}$/.test(r.due)&&n('amount')&&typeof r.paid==='boolean':
 k==='aiCards'?n('id')&&t('front')&&t('back')&&n('due')&&n('iv'):k==='aiTime'?t('act')&&n('min')&&n('ts'):
 k==='aiWird'?t('d')&&t('item')&&n('ts'):k==='aiHifz'?t('d')&&t('kind')&&t('e')&&n('ts'):k==='aiMuh'?t('d')&&n('s'):
 k==='aiProjects'?t('name')&&t('goal')&&Array.isArray(r.tasks)&&Array.isArray(r.log)&&r.tasks.every(function(x){return x&&typeof x.t==='string'&&typeof x.done==='boolean';})&&r.log.every(function(x){return x&&typeof x.d==='string'&&typeof x.e==='string';}):false;
 if(!ok){throw Error('bad record fields');}
 });
}
function download(obj,name){
  var blob=new Blob([JSON.stringify(obj,null,2)],{type:'application/json;charset=utf-8'});
  var a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download=name+'-'+new Date().toISOString().slice(0,10)+'.json';
  document.body.appendChild(a);a.click();a.remove();setTimeout(function(){URL.revokeObjectURL(a.href);},4000);
}
function validateChat(j){
  if(!j||!Array.isArray(j.messages)||j.messages.length>50000){throw Error('bad messages');}
  if(j.app!=='mosaadi'&&j.app!=='aura-chat'){throw Error('bad app');}
  var messages=j.messages.map(function(m){
    if(!m||['user','model','assistant','day'].indexOf(m.role)<0||typeof m.text!=='string'||m.text.length>2000000||typeof m.ts!=='number'||!isFinite(m.ts)||m.ts<0){throw Error('bad message');}
    return {role:m.role==='assistant'?'model':m.role,text:m.text,ts:m.ts};
  });
  var sum=j.summary===undefined?'':j.summary;
  if(typeof sum!=='string'||sum.length>2000000){throw Error('bad summary');}
  var count=j.sumCount===undefined?0:j.sumCount;
  if(!Number.isInteger(count)||count<0||count>messages.length){throw Error('bad count');}
  var fresh=j.freshAt===undefined?0:j.freshAt;
  if(typeof fresh!=='number'||!isFinite(fresh)||fresh<0){throw Error('bad marker');}
  return {messages:messages,summary:sum,sumCount:count,freshAt:fresh};
}
function replaceChat(data){return new Promise(function(resolve,reject){
  var tx=DB.db.transaction(['messages','meta'],'readwrite');
  tx.oncomplete=function(){resolve();};tx.onerror=tx.onabort=function(){reject(tx.error||Error('restore aborted'));};
  try{
    var ms=tx.objectStore('messages'),meta=tx.objectStore('meta');ms.clear();
    data.messages.forEach(function(m){ms.add(m);});
    meta.put({k:'summary',v:data.summary});meta.put({k:'sumCount',v:data.sumCount});meta.put({k:'freshAt',v:data.freshAt});
  }catch(e){try{tx.abort();}catch(x){}reject(e);}
});}
window.pcValidateChatBackup=validateChat;window.pcReplaceChat=replaceChat;
window.pcBackupChat=async function(){
  try{var all=await DB.all();var fresh=Number(await DB.getMeta('freshAt'))||0;
    download({app:'aura-chat',version:1,ts:Date.now(),summary:summary,sumCount:sumCount,freshAt:fresh,messages:all},'aura-memory');
    pcToast('اتحفظت نسخة JSON على جهازك. خليها في مكان آمن، فيها كلامك وذاكرتك.');
  }catch(e){pcToast('حفظ النسخة فشل. جرّب تاني.');}
};
window.pcBackupData=function(){
  try{var data=readData();validateData({app:'nova-data',version:2,data:data});
    download({app:'nova-data',version:2,ts:Date.now(),data:data},'aura-data');
    pcToast('اتحفظت بياناتك على جهازك. مفاتيح الإعدادات وتوكن تليجرام مش في النسخة.');
  }catch(e){pcToast('حفظ نسخة البيانات فشل.');}
};
var locked=false;
window.pcImportChat=async function(f){
  if(locked||window.busy){pcToast('استنى الطلب أو الاسترجاع يخلص الأول.');return false;}
  locked=true;
  try{
    if(!f||f.size>MAX){throw Error('size');}
    var data=validateChat(JSON.parse(await f.text()));
    var yes=await confirmCard('استرجاع نسخة المحادثة','ده هيستبدل كل الرسايل والملخص الحاليين بـ '+data.messages.length+' رسالة من الملف. احفظ نسخة من الحالي الأول لو محتاجها. مفيش إرسال لأي مزود.','استبدل المحادثة');
    if(!yes){pcToast('اتلغى. الرسايل زي ما هي.');return false;}
    if(window.busy){pcToast('في طلب بدأ. وقّفه وحاول تاني.');return false;}
    cancelSummary();await replaceChat(data);
    summary=data.summary;sumCount=data.sumCount;
    await loadRecent();pcToast('اترجعت '+data.messages.length+' رسالة.');return true;
  }catch(e){pcToast('الاسترجاع فشل أو الملف مش نسخة محادثة صالحة. لو الحفظ فشل، البيانات القديمة بتفضل زي ما هي.');return false;}
  finally{locked=false;}
};
function validateData(j){
  if(!j||j.app!=='nova-data'||!j.data||typeof j.data!=='object'||Array.isArray(j.data)){throw Error('bad data');}
  if(j.version!==undefined&&j.version!==1&&j.version!==2){throw Error('unsupported version');}
  var out={};BKEYS.forEach(function(k){
    var a=j.data[k];if(!Array.isArray(a)||a.length>10000){throw Error('bad collection');}
    a.forEach(function(r){
      if(!r||typeof r!=='object'||Array.isArray(r)){throw Error('bad record');}
      function text(n){return typeof r[n]==='string';}
      var valid=k==='aiNotes'?text('text'):k==='aiExpenses'?typeof r.amount==='number'&&isFinite(r.amount)&&text('cat'):
        k==='aiTasks'?text('title')&&typeof r.done==='boolean':k==='aiRoutines'?text('prompt')&&/^([01]?\d|2[0-3]):[0-5]\d$/.test(r.time):
        k==='aiPlaces'?text('name')&&text('msg')&&Number.isFinite(r.lat)&&Math.abs(r.lat)<=90&&Number.isFinite(r.lon)&&Math.abs(r.lon)<=180:
        k==='aiDocs'?text('name')&&text('text'):false;
      if(!valid){throw Error('bad record fields');}
    });out[k]=a;
  });
  if(j.version===2){EXTRA.concat(OBJECTS).forEach(function(k){validateExtra(k,j.data[k]);out[k]=j.data[k];});}
  return out;
}
window.pcValidateDataBackup=validateData;
window.pcImportData=async function(f){
  if(locked||window.busy){pcToast('استنى الطلب أو الاسترجاع يخلص الأول.');return false;}locked=true;
  try{
    if(!f||f.size>MAX){throw Error('size');}var data=validateData(JSON.parse(await f.text()));
    var keys=Object.keys(data),count=0;keys.forEach(function(k){count+=Array.isArray(data[k])?data[k].length:Object.keys(data[k]).length;});
    var yes=await confirmCard('استرجاع بيانات أورا','ده هيستبدل مجموعات البيانات الموجودة في النسخة ('+keys.length+' مجموعة) بـ '+count+' سجل. لو النسخة فيها روتين، هيرجع يشتغل والتاب مفتوح وقد يبعت لمزودك المختار. تنبيهات الأماكن مش هتتفعّل من الاسترجاع. احفظ نسخة من الحالي الأول.','استبدل البيانات');
    if(!yes){pcToast('اتلغى. بياناتك زي ما هي.');return false;}
    if(window.busy){pcToast('في طلب بدأ. وقّفه وحاول تاني.');return false;}
    // Replace only known keys. Roll back changed keys on quota/write failure.
    var before={},changed=[];
    keys.forEach(function(k){before[k]=localStorage.getItem(k);});
    data.aiPlaces=data.aiPlaces.map(function(p){return Object.assign({},p,{done:true});});
    try{keys.forEach(function(k){localStorage.setItem(k,JSON.stringify(data[k]));changed.push(k);});}
    catch(e){var rollback=true;changed.forEach(function(k){try{if(before[k]===null){localStorage.removeItem(k);}else{localStorage.setItem(k,before[k]);}}catch(x){rollback=false;}});
      pcToast(rollback?'الحفظ فشل. البيانات القديمة رجعت.':'الحفظ فشل، والاسترجاع للقديم مش كامل. افتح النسخة الاحتياطية وراجع البيانات.');return false;}
    try{scheduleRoutineAlarms();}catch(e){}pcToast('اترجعت البيانات. مفاتيحك وإعداداتك زي ما هي.');return true;
  }catch(e){pcToast('الملف مش نسخة بيانات صالحة أو أكبر من 20 ميجا. مفيش تغيير.');return false;}
  finally{locked=false;}
};
/* Capture the file event before the legacy importer can clear anything. */
document.addEventListener('change',function(e){
  if(!e.target||['importFile','restoreFile'].indexOf(e.target.id)<0){return;}
  e.stopImmediatePropagation();var f=e.target.files&&e.target.files[0],kind=e.target.id;e.target.value='';if(f){(kind==='importFile'?pcImportChat:pcImportData)(f);}
},true);
window.backupChat=window.pcBackupChat;window.backupData=window.pcBackupData;
})();
