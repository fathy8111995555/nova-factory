(function(){
const VOCAB                         = {
  ";": 1,
  ":": 2,
  ",": 3,
  ".": 4,
  "!": 5,
  "?": 6,
  "—": 9,
  "…": 10,
  "\"": 11,
  "(": 12,
  ")": 13,
  "“": 14,
  "”": 15,
  " ": 16,
  "̃": 17,
  "ʣ": 18,
  "ʥ": 19,
  "ʦ": 20,
  "ʨ": 21,
  "ᵝ": 22,
  "ꭧ": 23,
  "A": 24,
  "I": 25,
  "O": 31,
  "Q": 33,
  "S": 35,
  "T": 36,
  "W": 39,
  "Y": 41,
  "ᵊ": 42,
  "a": 43,
  "b": 44,
  "c": 45,
  "d": 46,
  "e": 47,
  "f": 48,
  "h": 50,
  "i": 51,
  "j": 52,
  "k": 53,
  "l": 54,
  "m": 55,
  "n": 56,
  "o": 57,
  "p": 58,
  "q": 59,
  "r": 60,
  "s": 61,
  "t": 62,
  "u": 63,
  "v": 64,
  "w": 65,
  "x": 66,
  "y": 67,
  "z": 68,
  "ɑ": 69,
  "ɐ": 70,
  "ɒ": 71,
  "æ": 72,
  "β": 75,
  "ɔ": 76,
  "ɕ": 77,
  "ç": 78,
  "ɖ": 80,
  "ð": 81,
  "ʤ": 82,
  "ə": 83,
  "ɚ": 85,
  "ɛ": 86,
  "ɜ": 87,
  "ɟ": 90,
  "ɡ": 92,
  "ɥ": 99,
  "ɨ": 101,
  "ɪ": 102,
  "ʝ": 103,
  "ɯ": 110,
  "ɰ": 111,
  "ŋ": 112,
  "ɳ": 113,
  "ɲ": 114,
  "ɴ": 115,
  "ø": 116,
  "ɸ": 118,
  "θ": 119,
  "œ": 120,
  "ɹ": 123,
  "ɾ": 125,
  "ɻ": 126,
  "ʁ": 128,
  "ɽ": 129,
  "ʂ": 130,
  "ʃ": 131,
  "ʈ": 132,
  "ʧ": 133,
  "ʊ": 135,
  "ʋ": 136,
  "ʌ": 138,
  "ɣ": 139,
  "ɤ": 140,
  "χ": 142,
  "ʎ": 143,
  "ʒ": 147,
  "ʔ": 148,
  "ˈ": 156,
  "ˌ": 157,
  "ː": 158,
  "ʰ": 162,
  "ʲ": 164,
  "↓": 169,
  "→": 171,
  "↗": 172,
  "↘": 173,
  "ᵻ": 177,
};
const ARABIC_PHONEME_FIXUPS                         = {
  '̪': '', // ◌̪ combining bridge below (dental)
  'ˤ': '', // pharyngealization marker
  '[': '',
  ']': '',
  '{': '',
  '}': '',
};
const EXTRA_SYMBOLS                         = { ʕ: 7, ħ: 8 };
const SYLLABLE_DOT = /(?<=\S)\.(?=\S)/g;
const LATIN_RUN = /[A-Za-z]+/g;
const CITATION = /\[[^\]]*\]/g;
const WS = /\s+/g;
const TASHKEEL = /[ً-ْٰ]/g;
const ARABIC_LETTER = /[ء-ي]/g;
function isDiacritized(text        , minRatio = 0.2)          {
  const letters = text.match(ARABIC_LETTER)?.length ?? 0;
  const marks = text.match(TASHKEEL)?.length ?? 0;
  return letters > 0 && marks / letters >= minRatio;
}
function normalizeText(text        )         {
  return text.replace(CITATION, ' ').replace(LATIN_RUN, ' ').replace(WS, ' ').trim();
}
function cleanPhonemes(ps        )         {
  ps = ps.replace(SYLLABLE_DOT, '');
  for (const [from, to] of Object.entries(ARABIC_PHONEME_FIXUPS)) ps = ps.split(from).join(to);
  return ps;
}
const DEFAULT_MARKS = ';:,.!?¡¿—…"«»“”(){}[]';
const escapeClass = (s        ) => s.replace(/[\\\]\[^-]/g, '\\$&');
const MARKS_RE = new RegExp(`(\\s*[${escapeClass(DEFAULT_MARKS)}]+\\s*)+`, 'gu');
function preserveLine(line        , num        )                          {
  const matches = [...line.matchAll(MARKS_RE)];
  if (matches.length === 0) return [[line], []];
  if (matches.length === 1 && matches[0][0] === line) return [[], [{ index: num, mark: line, position: 'A' }]];
  const marks              = matches.map((m, i) => {
    let position           = 'I';
    if (i === 0 && line.startsWith(m[0])) position = 'B';
    else if (i === matches.length - 1 && line.endsWith(m[0])) position = 'E';
    return { index: num, mark: m[0], position };
  });
  const preserved           = [];
  for (const mark of marks) {
    const split = line.split(mark.mark);
    preserved.push(split[0]);
    line = split.slice(1).join(mark.mark);
  }
  return [[...preserved, line], marks];
}
function preserve(lines          )                          {
  const text           = [];
  const marks              = [];
  lines.forEach((line, num) => {
    const [l, m] = preserveLine(line, num);
    text.push(...l);
    marks.push(...m);
  });
  return [text.filter(Boolean), marks];
}
function restore(text          , marks             )           {
  const sep = ' ';
  text = [...text];
  marks = [...marks];
  const out           = [];
  let pos = 0;
  while (text.length || marks.length) {
    if (!marks.length) {
      for (let line of text) {
        if (!line.endsWith(sep)) line += sep;
        out.push(line);
      }
      text = [];
    } else if (!text.length) {
      out.push(marks.map((m) => m.mark).join(''));
      marks = [];
    } else {
      const current = marks[0];
      if (current.index === pos) {
        const mark = current.mark;
        marks = marks.slice(1);
        if (text[0].endsWith(sep)) text[0] = text[0].slice(0, -sep.length);
        if (current.position === 'B') {
          text[0] = mark + text[0];
        } else if (current.position === 'E') {
          out.push(text[0] + mark + (mark.endsWith(sep) ? '' : sep));
          text = text.slice(1);
          pos += 1;
        } else if (current.position === 'A') {
          out.push(mark + (mark.endsWith(sep) ? '' : sep));
          pos += 1;
        } else if (text.length === 1) {
          text[0] = text[0] + mark;
        } else {
          const first = text[0];
          text = text.slice(1);
          text[0] = first + mark + text[0];
        }
      } else {
        out.push(text[0]);
        text = text.slice(1);
        pos += 1;
      }
    }
  }
  return out;
}
const PHONEME_MODE = 0x02 | (1 << 7) | (0x0361 << 8);
const E2M                     = Object.entries({
  'a^ɪ': 'I', 'a^ʊ': 'W',
  'd^z': 'ʣ', 'd^ʒ': 'ʤ',
  'e^ɪ': 'A',
  'o^ʊ': 'O', 'ə^ʊ': 'Q',
  's^s': 'S',
  't^s': 'ʦ', 't^ʃ': 'ʧ',
  'ɔ^ɪ': 'Y',
}).sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0));
let modulePromise                               = null;
function loadEspeak()                        {
  modulePromise ??= window.__espeakImport().then(async ({ default: createEspeak }) => {
    const mod               = await createEspeak();
    const rc = mod.ccall('nabra_init', 'number', ['string', 'string'], ['/espeak-ng-data', 'ar']);
    if (rc !== 0) throw new Error(`espeak-ng init failed (${rc})`);
    return mod;
  });
  return modulePromise;
}
async function initEspeak()                {
  await loadEspeak();
}
const replaceAll = (s        , a        , b        ) => s.split(a).join(b);
function postprocessLine(line        )         {
  line = replaceAll(line.trim().replace(/\n/g, ' '), '  ', ' ');
  line = line.replace(/_+/g, '_').replace(/_ /g, ' ');
  line = line.replace(/\(.+?\)/g, ''); // language_switch='remove-flags'
  if (!line) return '';
  let out = '';
  for (const word of line.split(' ')) out += replaceAll(word.trim(), '͡', '^') + ' ';
  return out;
}
async function espeakPhonemize(text        )                  {
  const mod = await loadEspeak();
  text = text.replace(/«/g, '“').replace(/»/g, '”');
  text = text.replace(/\(/g, '«').replace(/\)/g, '»');
  const [chunks, marks] = preserve([text]);
  const phonemized = chunks.map((chunk) =>
    postprocessLine(mod.ccall('nabra_text_to_phonemes', 'string', ['string', 'number'], [chunk, PHONEME_MODE])),
  );
  const restored = restore(phonemized, marks);
  if (!restored.length) return '';
  let ps = restored[0].trim();
  for (const [a, b] of E2M) ps = replaceAll(ps, a, b);
  ps = replaceAll(ps, '^', '');
  ps = replaceAll(ps, '-', '');
  return ps.replace(/«/g, '(').replace(/»/g, ')');
}
const MAX_PHONEMES = 510;
const CHUNK_SIZE = 400;
const TOKENS                         = { ...VOCAB, ...EXTRA_SYMBOLS };
const cpLength = (s        ) => Array.from(s).length;
async function phonemize(text        )                  {
  return cleanPhonemes(await espeakPhonemize(text));
}
function tokenize(phonemes        )           {
  const ids           = [0];
  for (const ch of phonemes) {
    const id = TOKENS[ch];
    if (id !== undefined) ids.push(id);
  }
  ids.push(0);
  return ids;
}
function splitText(text        )           {
  const out           = [];
  for (const graphemes of text.trim().split(/\n+/)) {
    if (!graphemes.trim()) continue;
    const sentences = graphemes.split(/([.!?]+)/);
    const chunks           = [];
    let current = '';
    for (let i = 0; i < sentences.length; i += 2) {
      let sentence = sentences[i];
      if (i + 1 < sentences.length) sentence += sentences[i + 1];
      if (cpLength(current) + cpLength(sentence) <= CHUNK_SIZE) {
        current += sentence;
      } else {
        if (current) chunks.push(current.trim());
        current = sentence;
      }
    }
    if (current) chunks.push(current.trim());
    if (!chunks.length) {
      const cps = Array.from(graphemes);
      for (let i = 0; i < cps.length; i += CHUNK_SIZE) chunks.push(cps.slice(i, i + CHUNK_SIZE).join(''));
    }
    out.push(...chunks.filter((c) => c.trim()));
  }
  return out;
}
async function prepare(text        , opts                 = {})                   {
  const chunks          = [];
  for (let graphemes of splitText(text)) {
    if (opts.normalize) graphemes = normalizeText(graphemes);
    let g2pInput = graphemes;
    if (opts.diacritize && !isDiacritized(graphemes)) g2pInput = await opts.diacritize(graphemes);
    let cps = Array.from(await phonemize(g2pInput));
    if (!cps.length) continue;
    if (cps.length > MAX_PHONEMES) cps = cps.slice(0, MAX_PHONEMES);
    const phonemes = cps.join('');
    chunks.push({ graphemes, phonemes, inputIds: tokenize(phonemes), styleIndex: cps.length - 1 });
  }
  return chunks;
}
var NB={ready:false,busy:false,sess:null,voice:null,ctx:null,gen:0,srcs:[],endT:0};
var NB_FILES=[
 ['ortjs','https://cdn.jsdelivr.net/npm/onnxruntime-web@1.22.0/dist/ort.wasm.min.js','مشغّل النموذج'],
 ['ortmjs','https://cdn.jsdelivr.net/npm/onnxruntime-web@1.22.0/dist/ort-wasm-simd-threaded.mjs','مشغّل النموذج 2'],
 ['ortwasm','https://cdn.jsdelivr.net/npm/onnxruntime-web@1.22.0/dist/ort-wasm-simd-threaded.wasm','محرك التشغيل (11 ميجا)'],
 ['esp','https://cdn.jsdelivr.net/gh/Oddadmix/nabra-tts@main/src/vendor/espeak-ng-ar.mjs','نطق الحروف (2 ميجا)'],
 ['voice','https://huggingface.co/oddadmix/Nabra-7M-Distill-ONNX/resolve/main/voices/af_msa.bin','نبرة الصوت'],
 ['model','https://huggingface.co/oddadmix/Nabra-7M-Distill-ONNX/resolve/main/onnx/model_fp16.onnx','نموذج الصوت (16 ميجا)']
];
function nbDb(){return new Promise(function(res,rej){var r=indexedDB.open('nabra',1);r.onupgradeneeded=function(){r.result.createObjectStore('f');};r.onsuccess=function(){res(r.result);};r.onerror=function(){rej(r.error);};});}
function nbGet(k){return nbDb().then(function(db){return new Promise(function(res,rej){var q=db.transaction('f').objectStore('f').get(k);q.onsuccess=function(){res(q.result);};q.onerror=function(){rej(q.error);};});});}
function nbPut(k,v){return nbDb().then(function(db){return new Promise(function(res,rej){var t=db.transaction('f','readwrite');t.objectStore('f').put(v,k);t.oncomplete=function(){res();};t.onerror=function(){rej(t.error);};});});}
function nbDelAll(){return nbDb().then(function(db){return new Promise(function(res){var t=db.transaction('f','readwrite');t.objectStore('f').clear();t.oncomplete=function(){res();};});});}
function nbStat(t){var e=document.getElementById('nbStat');if(e){e.textContent=t;}}
function nbEnabled(){return NB.ready&&localStorage.getItem('aiNabra')==='1';}
async function nbDownload(){
  if(NB.busy){return;}NB.busy=true;
  try{
    for(var i=0;i<NB_FILES.length;i++){
      var f=NB_FILES[i];
      var have=await nbGet(f[0]);if(have&&have.byteLength>1000){continue;}
      nbStat('بنزّل '+f[2]+' ('+(i+1)+'/'+NB_FILES.length+')...');
      var r=await fetch(f[1]);if(!r.ok){throw new Error(f[0]+' '+r.status);}
      var total=Number(r.headers.get('Content-Length'))||0;var rd=r.body.getReader();var parts=[],got=0;
      for(;;){var x=await rd.read();if(x.done){break;}parts.push(x.value);got+=x.value.byteLength;if(total){nbStat('بنزّل '+f[2]+' '+Math.round(got/total*100)+'% ('+(i+1)+'/'+NB_FILES.length+')');}}
      var buf=new Uint8Array(got);var o=0;parts.forEach(function(p){buf.set(p,o);o+=p.byteLength;});
      await nbPut(f[0],buf.buffer);
    }
    nbStat('اتنزّل. بجهّز الصوت...');
    await nbSetup();
    localStorage.setItem('aiNabra','1');
    nbStat('الصوت الأوفلاين جاهز وشغال.');
  }catch(e){nbStat('فشل التنزيل: '+(e&&e.message||e)+'. جرب تاني على واي فاي.');}
  NB.busy=false;nbRender();
}
function nbUrl(buf,type){return URL.createObjectURL(new Blob([buf],{type:type}));}
async function nbSetup(){
  if(NB.ready){return;}
  var g={};for(var i=0;i<NB_FILES.length;i++){g[NB_FILES[i][0]]=await nbGet(NB_FILES[i][0]);if(!g[NB_FILES[i][0]]){throw new Error('ناقص '+NB_FILES[i][0]);}}
  if(!window.ort){await new Promise(function(res,rej){var s=document.createElement('script');s.src=nbUrl(g.ortjs,'text/javascript');s.onload=res;s.onerror=function(){rej(new Error('ort'));};document.head.appendChild(s);});}
  ort.env.wasm.numThreads=1;ort.env.wasm.proxy=false;
  ort.env.wasm.wasmPaths={mjs:nbUrl(g.ortmjs,'text/javascript'),wasm:nbUrl(g.ortwasm,'application/wasm')};
  var espUrl=nbUrl(g.esp,'text/javascript');
  window.__espeakImport=function(){return import(espUrl);};
  await initEspeak();
  NB.voice=new Float32Array(g.voice.slice(0));
  NB.sess=await ort.InferenceSession.create(new Uint8Array(g.model),{executionProviders:['wasm'],logSeverityLevel:3});
  NB.ready=true;
}
function nbClean(t){
  t=String(t||'').replace(/[*_#`~>|]/g,' ').replace(/https?:\/\/\S+/g,' ').replace(/[\u{1F000}-\u{1FFFF}\u2600-\u27BF\uFE0F]/gu,' ').replace(/\u061F/g,'?').replace(/\u060C/g,',').replace(/\u061B/g,';');
  return t.replace(/[ \t]+/g,' ').trim();
}
function nbSplit(t){
  var out=[],cur='';
  t.split(/\n+/).forEach(function(line){
    line.split(/([.!?\u2026]+)/).forEach(function(p,i,a){
      cur+=p;
      if(i%2===1||i===a.length-1){if(cur.trim().length>1){out.push(cur.trim());}cur='';}
    });
  });
  var merged=[];out.forEach(function(s){if(merged.length&&merged[merged.length-1].length<18){merged[merged.length-1]+=' '+s;}else{merged.push(s);}});
  return merged;
}
async function nbSynth(chunk,speed){
  var row=Math.min(chunk.styleIndex,NB.voice.length/256-1);
  var style=NB.voice.slice(row*256,(row+1)*256);
  var out=await NB.sess.run({input_ids:new ort.Tensor('int64',BigInt64Array.from(chunk.inputIds,BigInt),[1,chunk.inputIds.length]),style:new ort.Tensor('float32',style,[1,256]),speed:new ort.Tensor('float32',new Float32Array([speed]),[1])});
  var a=out.waveform.data.slice();try{for(var k in out){out[k].dispose&&out[k].dispose();}}catch(e){}
  return a;
}
function nbPlay(a){
  if(!NB.ctx){var AC=window.AudioContext||window.webkitAudioContext;NB.ctx=new AC();}
  if(NB.ctx.state==='suspended'){try{NB.ctx.resume();}catch(e){}}
  var b=NB.ctx.createBuffer(1,a.length,24000);b.getChannelData(0).set(a);
  var s=NB.ctx.createBufferSource();s.buffer=b;s.connect(NB.ctx.destination);
  var t=Math.max(NB.ctx.currentTime+0.03,NB.endT);s.start(t);NB.endT=t+b.duration;NB.srcs.push(s);
  s.onended=function(){var i=NB.srcs.indexOf(s);if(i>=0){NB.srcs.splice(i,1);}};
  return NB.endT;
}
async function nbSpeak(text){
  var my=++NB.gen;NB.endT=0;
  var sents=nbSplit(nbClean(text));if(!sents.length){throw new Error('empty');}
  var started=false,lastEnd=0,speed=Number(localStorage.getItem('aiNabraSpeed')||'1')||1;
  for(var i=0;i<sents.length;i++){
    if(my!==NB.gen){return;}
    var chunks=await prepare(sents[i],{normalize:true});
    for(var c=0;c<chunks.length;c++){
      if(my!==NB.gen){return;}
      var a=await nbSynth(chunks[c],speed);
      if(my!==NB.gen){return;}
      lastEnd=nbPlay(a);
      if(!started){started=true;clearTimeout(speakWatch);if(window.__onSpeakStart){window.__onSpeakStart();}}
      await new Promise(function(r){setTimeout(r,0);});
    }
  }
  if(!started){throw new Error('no audio');}
  var wait=Math.max(0,(lastEnd-NB.ctx.currentTime)*1000)+250;
  setTimeout(function(){if(my===NB.gen&&window.__onSpeakDone){window.__onSpeakDone();}},wait);
}
function stopSpeech(){
  if(window.sqReset){sqReset();}
  NB.gen++;
  NB.srcs.slice().forEach(function(s){try{s.stop();}catch(e){}});NB.srcs=[];NB.endT=0;
  if(window.Android&&Android.stopSpeaking){Android.stopSpeaking();}
}
function nbRender(){
  var b=document.getElementById('nbBtn');if(!b){return;}
  var on=localStorage.getItem('aiNabra')==='1';
  b.textContent=NB.ready?(on?'الصوت الأوفلاين شغال (دوس لإيقافه)':'الصوت الأوفلاين مقفول (دوس لتشغيله)'):'تنزيل الصوت الأوفلاين (حوالي 30 ميجا)';
  b.style.background=NB.ready?(on?'#059669':'#334155'):'#7c3aed';
  var d=document.getElementById('nbDel');if(d){d.style.display=NB.ready?'inline-block':'none';}
}
async function nbClick(){
  if(NB.busy){return;}
  if(!NB.ready){
    var have=true;try{for(var i=0;i<NB_FILES.length;i++){if(!(await nbGet(NB_FILES[i][0]))){have=false;break;}}}catch(e){have=false;}
    if(have){nbStat('بجهّز الصوت...');try{await nbSetup();localStorage.setItem('aiNabra','1');nbStat('جاهز.');}catch(e){nbStat('فشل: '+e.message);}nbRender();return;}
    nbDownload();return;
  }
  var on=localStorage.getItem('aiNabra')==='1';localStorage.setItem('aiNabra',on?'0':'1');nbRender();
  if(!on&&window.Android){nbSpeak('أهلا يا فتحي، دا الصوت الأوفلاين.').catch(function(e){nbStat('تجربة الصوت فشلت: '+e.message);});}
}
async function nbDelete(){await nbDelAll();NB.ready=false;NB.sess=null;localStorage.setItem('aiNabra','0');nbStat('اتمسح.');nbRender();}
(async function(){try{var m=await nbGet('model');if(m&&localStorage.getItem('aiNabra')==='1'){await nbSetup();}}catch(e){}nbRender();})();
window.nbClick=nbClick;window.nbDelete=nbDelete;window.nbSpeak=nbSpeak;window.nbEnabled=nbEnabled;window.stopSpeech=stopSpeech;window.nbRender=nbRender;window.NB=NB;
/* ===== KemeTone optional Egyptian voice (opt-in download) ===== */
var KT={have:false,ready:false,busy:false,sess:null,voice:null,st:'-',err:'',gen:0,tash:'-',lastMs:0};
var KT_URL='https://fathyoman.github.io/kt-export/',KT_SIZE=163515110,KT_CH=8388608,KT_VOICE=522240;
function ktDb(){return new Promise(function(res,rej){var r=indexedDB.open('ktts',1);r.onupgradeneeded=function(){r.result.createObjectStore('f');};r.onsuccess=function(){res(r.result);};r.onerror=function(){rej(r.error);};});}
function ktGet(k){return ktDb().then(function(db){return new Promise(function(res,rej){var q=db.transaction('f').objectStore('f').get(k);q.onsuccess=function(){res(q.result);};q.onerror=function(){rej(q.error);};});});}
function ktPut(k,v){return ktDb().then(function(db){return new Promise(function(res,rej){var t=db.transaction('f','readwrite');t.objectStore('f').put(v,k);t.oncomplete=function(){res();};t.onerror=function(){rej(t.error);};t.onabort=function(){rej(t.error||new Error('idb'));};});});}
function ktClear(){return ktDb().then(function(db){return new Promise(function(res){var t=db.transaction('f','readwrite');t.objectStore('f').clear();t.oncomplete=function(){res();};});});}
function ktStat(t){KT.st=t;var e=document.getElementById('ktStat');if(e){e.textContent=t;}try{window.dbg&&window.dbg();}catch(x){}}
function ktOn(){return localStorage.getItem('aiKt')==='1';}
function ktEnabled(){return ktOn()&&KT.have&&NB.ready;}
function ktRender(){
  var b=document.getElementById('ktBtn');if(!b){return;}
  var on=ktOn();
  b.textContent=KT.busy?'بنزّل...':(KT.have?(on?'صوت كيمتون شغال (دوس لإيقافه)':'صوت كيمتون مقفول (دوس لتشغيله)'):'تنزيل صوت كيمتون المصري (حوالي 164 ميجا)');
  b.style.background=KT.have?(on?'#059669':'#334155'):'#0f766e';
  var d=document.getElementById('ktDel');if(d){d.style.display=(KT.have||KT.err)?'inline-block':'none';}
  try{window.dbg&&window.dbg();}catch(x){}
}
function ktSleep(ms){return new Promise(function(r){setTimeout(r,ms);});}
async function ktDownload(){
  if(KT.busy){return;}
  if(!NB.ready){ktStat('الأول نزّل وشغّل الصوت الأوفلاين (الزرار اللي فوق) لأن كيمتون بيستخدم نفس المحرك.');KT.err='needs-nabra';ktRender();return;}
  KT.busy=true;KT.err='';ktRender();
  try{
    var vo=await ktGet('voice');
    if(!vo||vo.byteLength!==KT_VOICE){
      ktStat('بنزّل نبرة الصوت...');
      var rv=await fetch(KT_URL+'voice.bin');if(!rv.ok){throw new Error('voice http '+rv.status);}
      var vb=await rv.arrayBuffer();if(vb.byteLength!==KT_VOICE){throw new Error('voice size '+vb.byteLength);}
      await ktPut('voice',vb);
    }
    var n=Math.ceil(KT_SIZE/KT_CH);
    for(var i=0;i<n;i++){
      var s=i*KT_CH,e=Math.min(KT_SIZE,s+KT_CH)-1,want=e-s+1;
      var ex=await ktGet('c'+i);
      if(!(ex&&ex.byteLength===want)){
        for(var k=0;k<5;k++){
          try{
            var r=await fetch(KT_URL+'kt_fp16.onnx',{headers:{Range:'bytes='+s+'-'+e}});
            if(r.status!==206){throw new Error('http '+r.status);}
            var b=await r.arrayBuffer();if(b.byteLength!==want){throw new Error('size '+b.byteLength+'/'+want);}
            await ktPut('c'+i,b);break;
          }catch(er){if(k===4){throw er;}ktStat('النت ضعيف، بحاول تاني ('+(k+1)+'/4)...');await ktSleep(2000*(k+1));}
        }
      }
      ktStat('بنزّل صوت كيمتون '+Math.round((i+1)/n*100)+'% ('+Math.round(Math.min(KT_SIZE,(i+1)*KT_CH)/1048576)+' من 156 ميجا)');
    }
    await ktPut('done',1);KT.have=true;
    ktStat('اتنزّل. بجهّز الصوت...');
    await ktSetup();
    localStorage.setItem('aiKt','1');
    ktStat('صوت كيمتون جاهز وشغال.');
  }catch(er){KT.err='dl: '+(er&&er.message||er);ktStat('وقف التنزيل ('+KT.err+'). دوس الزرار تاني يكمّل من نفس المكان.');}
  KT.busy=false;ktRender();
}
async function ktSetup(){
  if(KT.ready){return;}
  if(!NB.ready){throw new Error('الصوت الأوفلاين مش جاهز');}
  var big=new Uint8Array(KT_SIZE),n=Math.ceil(KT_SIZE/KT_CH);
  for(var i=0;i<n;i++){var c=await ktGet('c'+i);if(!c){throw new Error('ناقص جزء '+i);}big.set(new Uint8Array(c),i*KT_CH);c=null;}
  var vb=await ktGet('voice');if(!vb){throw new Error('ناقصة النبرة');}
  KT.voice=new Float32Array(vb.slice(0));
  KT.sess=await ort.InferenceSession.create(big,{executionProviders:['wasm'],logSeverityLevel:3});
  big=null;KT.ready=true;
}
async function ktClick(){
  if(KT.busy){return;}
  if(!KT.have){ktDownload();return;}
  var on=ktOn();
  if(!on){
    localStorage.setItem('aiKt','1');
    if(!KT.ready){ktStat('بجهّز الصوت...');try{await ktSetup();ktStat('جاهز.');}catch(e){KT.err='setup: '+e.message;localStorage.setItem('aiKt','0');ktStat('فشل التجهيز: '+e.message);}}
    ktRender();
    if(KT.ready&&window.Android){ktSpeak('أهلا يا فتحي، دا صوت كيمتون المصري.').catch(function(e){ktStat('تجربة الصوت فشلت: '+e.message);});}
  }else{localStorage.setItem('aiKt','0');ktRender();}
}
async function ktDelete(){
  await ktClear();KT.have=false;KT.ready=false;KT.sess=null;KT.voice=null;KT.err='';localStorage.setItem('aiKt','0');ktStat('اتمسح.');ktRender();
}
/* ---- G2P (port of Rabe3/kemetone g2p.py, Apache-2.0) ---- */
var KT_LEXS={"\u0642":"\u0627\u0642\u062a\u0635\u0627\u062f \u0627\u0642\u062a\u0635\u0627\u062f\u064a \u0627\u0642\u062a\u0635\u0627\u062f\u064a\u0647 \u0627\u0644\u0627\u0642\u062a\u0635\u0627\u062f \u0627\u0644\u0627\u0646\u0634\u0642\u0627\u0642 \u0627\u0644\u062a\u0642\u0648\u064a \u0627\u0644\u062b\u0642\u0627\u0641\u0647 \u0627\u0644\u0639\u0644\u0642 \u0627\u0644\u0641\u0631\u0642\u0627\u0646 \u0627\u0644\u0641\u0642\u0647 \u0627\u0644\u0641\u0642\u0647\u0627\u0621 \u0627\u0644\u0641\u0644\u0642 \u0627\u0644\u0642\u0627\u0631\u0639\u0647 \u0627\u0644\u0642\u0627\u0646\u0648\u0646 \u0627\u0644\u0642\u0628\u0644\u0647 \u0627\u0644\u0642\u062f\u0631 \u0627\u0644\u0642\u062f\u0633 \u0627\u0644\u0642\u0631\u0627\u0646 \u0627\u0644\u0642\u0648\u0627\u0646\u064a\u0646 \u0627\u0644\u0642\u0648\u0645\u064a\u0647 \u0627\u0644\u0642\u064a\u0627\u0645\u0647 \u0627\u0644\u0645\u0642\u0631\u0626 \u0627\u0644\u0645\u0646\u0627\u0641\u0642\u0648\u0646 \u0627\u0644\u0645\u0646\u0637\u0642 \u0627\u0644\u0645\u0648\u0633\u064a\u0642\u064a \u0627\u0644\u0648\u062b\u0627\u0626\u0642 \u0627\u0644\u0648\u062b\u064a\u0642\u0647 \u0628\u0627\u0644\u0642\u0631\u0627\u0646 \u062a\u0642\u062f\u064a\u0631 \u062a\u0642\u0648\u064a \u062b\u0642\u0627\u0641\u0647 \u062b\u0642\u0627\u0641\u064a \u062b\u0642\u0627\u0641\u064a\u0647 \u0641\u0642\u0647 \u0641\u0642\u0647\u0627\u0621 \u0641\u0642\u0647\u064a \u0642\u0627\u0646\u0648\u0646 \u0642\u0627\u0646\u0648\u0646\u064a \u0642\u0627\u0646\u0648\u0646\u064a\u0647 \u0642\u0628\u0644\u0647 \u0642\u062f\u0631 \u0642\u0631\u0627\u0646 \u0642\u0631\u0627\u0646\u0627 \u0642\u0631\u0627\u0646\u064a \u0642\u0631\u0627\u0646\u064a\u0647 \u0642\u0648\u0627\u0646\u064a\u0646 \u0642\u0648\u0645\u064a\u0647 \u0644\u0644\u0642\u0631\u0627\u0646 \u0645\u0642\u0631\u0626 \u0645\u0646\u0637\u0642 \u0645\u0646\u0637\u0642\u064a \u0645\u0646\u0637\u0642\u064a\u0647 \u0645\u0648\u0633\u064a\u0642\u064a \u0645\u0648\u0633\u064a\u0642\u064a\u0647 \u0645\u0648\u0633\u064a\u0642\u064a\u064a\u0646 \u0648\u0627\u0644\u0642\u0631\u0627\u0646 \u0648\u062b\u0627\u0626\u0642 \u0648\u062b\u064a\u0642\u0647","\u062b":"\u0627\u0628\u062d\u0627\u062b \u0627\u062b\u0627\u0631 \u0627\u062b\u0628\u0627\u062a \u0627\u062b\u0631 \u0627\u062b\u0631\u064a \u0627\u062b\u0631\u064a\u0627\u0621 \u0627\u062b\u0646\u0627\u0621 \u0627\u062d\u0627\u062f\u064a\u062b \u0627\u0636\u063a\u0627\u062b \u0627\u0644\u0627\u062b\u0627\u0631 \u0627\u0644\u0627\u062b\u0631 \u0627\u0644\u0627\u062b\u0646\u0627\u0621 \u0627\u0644\u0627\u062b\u064a\u0631 \u0627\u0644\u0627\u0636\u063a\u0627\u062b \u0627\u0644\u0628\u0627\u062d\u062b \u0627\u0644\u0628\u062b \u0627\u0644\u0628\u062d\u062b \u0627\u0644\u0628\u0631\u0627\u063a\u064a\u062b \u0627\u0644\u062a\u0627\u062b\u064a\u0631 \u0627\u0644\u062a\u0644\u0648\u062b \u0627\u0644\u062b\u0627\u0628\u062a \u0627\u0644\u062b\u0627\u0646\u0648\u064a\u0647 \u0627\u0644\u062b\u0631\u0648\u0647 \u0627\u0644\u062b\u0642\u0627\u0641\u0647 \u0627\u0644\u062b\u0642\u0627\u0644\u0628\u0647 \u0627\u0644\u062b\u0642\u0647 \u0627\u0644\u062b\u0648\u0631\u0647 \u0627\u0644\u062c\u062b\u0647 \u0627\u0644\u062d\u0627\u062f\u062b \u0627\u0644\u062d\u0627\u062f\u062b\u0647 \u0627\u0644\u062d\u062f\u064a\u062b \u0627\u0644\u062d\u062f\u064a\u062b\u0647 \u0627\u0644\u062d\u0648\u0627\u062f\u062b \u0627\u0644\u0643\u0627\u0631\u062b\u0647 \u0627\u0644\u0645\u062b\u0627\u0644 \u0627\u0644\u0645\u062b\u0642\u0641\u064a\u0646 \u0627\u0644\u0645\u062b\u0644\u062b \u0627\u0644\u0645\u0633\u062a\u062b\u0645\u0631\u064a\u0646 \u0627\u0644\u0645\u064a\u062b\u064a\u0646 \u0627\u0644\u0645\u064a\u0631\u0627\u062b \u0627\u0644\u0648\u062b\u0627\u0626\u0642 \u0627\u0644\u0648\u062b\u064a\u0642\u0647 \u0627\u0644\u0648\u0631\u0627\u062b\u0647 \u0627\u0645\u062b\u0644\u0647 \u0628\u0627\u062d\u062b \u0628\u0627\u062d\u062b\u064a\u0646 \u0628\u062d\u062b \u0628\u062d\u0648\u062b \u062a\u0624\u062b\u0631 \u062a\u0627\u062b\u064a\u0631 \u062a\u062b\u064a\u0631 \u062a\u062d\u062f\u064a\u062b \u062a\u0644\u0648\u062b \u062a\u0646\u062f\u062b\u0631 \u062b\u0627\u0628\u062a \u062b\u0627\u0646\u0648\u064a \u062b\u0627\u0646\u0648\u064a\u0647 \u062b\u0628\u0627\u062a \u062b\u0631\u0648\u0647 \u062b\u0631\u064a \u062b\u0642\u0627\u0641\u0647 \u062b\u0642\u0627\u0641\u064a \u062b\u0642\u0627\u0641\u064a\u0647 \u062b\u0642\u0647 \u062b\u0646\u0627\u0626\u064a \u062b\u0646\u0627\u0626\u064a\u0647 \u062b\u0648\u0631\u0627\u062a \u062b\u0648\u0631\u0647 \u062b\u0648\u0631\u064a \u062b\u0648\u0631\u064a\u0647 \u062c\u062b\u062b \u062c\u062b\u0647 \u062d\u0627\u062f\u062b \u062d\u062f\u064a\u062b \u062d\u062f\u064a\u062b\u0647 \u062d\u0648\u0627\u062f\u062b \u062d\u064a\u062b \u0641\u062b\u0645 \u0643\u0627\u0631\u062b\u0647 \u0644\u0648\u062b \u0645\u0624\u062b\u0631 \u0645\u062a\u0627\u062b\u0631 \u0645\u062b\u0627\u0644 \u0645\u062b\u0628\u062a \u0645\u062b\u0642\u0627\u0644 \u0645\u062b\u0642\u0641 \u0645\u062b\u0644 \u0645\u062b\u0644\u0627 \u0645\u062b\u0644\u062b \u0645\u062b\u064a\u0631 \u0645\u062b\u064a\u0631\u0647 \u0645\u0644\u0648\u062b \u0645\u064a\u062b\u0627\u0646 \u0645\u064a\u0631\u0627\u062b \u0646\u0645\u0648\u0630\u062c \u0648\u0627\u062b\u0642 \u0648\u062b\u0627\u0626\u0642 \u0648\u062b\u064a\u0642\u0647 \u0648\u0631\u0627\u062b\u0647 \u0648\u0631\u0627\u062b\u064a \u064a\u0624\u062b\u0631 \u064a\u062b\u0628\u062a \u064a\u062b\u064a\u0631 \u064a\u0644\u0628\u062b\u0648\u0627","\u0630":"\u0627\u0644\u0630\u0647\u0628 \u0628\u0627\u0644\u0630\u0647\u0628 \u062a\u0627\u062e\u0630 \u0630\u0631\u0627\u0639\u0647 \u0630\u0643\u0631 \u0630\u0647\u0628 \u064a\u0627\u062e\u0630 \u064a\u0630\u0648\u0628","\u0638":"\u0627\u0644\u0638\u0647\u0631 \u0628\u0627\u0644\u0638\u0628\u0637 \u0646\u0638\u0627\u0631\u0647 \u0646\u0638\u064a\u0641 \u0646\u0638\u064a\u0641\u0647"};
var KT_VOCAB={"$":0,";":1,":":2,",":3,".":4,"!":5,"?":6,"\u0295":7,"\u0127":8,"\u2014":9,"\u2026":10,"\"":11,"(":12,")":13,"\u201c":14,"\u201d":15," ":16,"\u0303":17,"\u02a3":18,"\u02a5":19,"\u02a6":20,"\u02a8":21,"\u1d5d":22,"\uab67":23,"A":24,"I":25,"\ue002":26,"\ue003":27,"\ue004":28,"\ue005":29,"\ue006":30,"O":31,"\ue007":32,"Q":33,"\ue008":34,"S":35,"T":36,"\ue009":37,"\ue00a":38,"W":39,"\ue00b":40,"Y":41,"\u1d4a":42,"a":43,"b":44,"c":45,"d":46,"e":47,"f":48,"\ue00c":49,"h":50,"i":51,"j":52,"k":53,"l":54,"m":55,"n":56,"o":57,"p":58,"q":59,"r":60,"s":61,"t":62,"u":63,"v":64,"w":65,"x":66,"y":67,"z":68,"\u0251":69,"\u0250":70,"\u0252":71,"\u00e6":72,"\ue00d":73,"\ue00e":74,"\u03b2":75,"\u0254":76,"\u0255":77,"\u00e7":78,"\ue00f":79,"\u0256":80,"\u00f0":81,"\u02a4":82,"\u0259":83,"\ue010":84,"\u025a":85,"\u025b":86,"\u025c":87,"\ue011":88,"\ue012":89,"\u025f":90,"\ue013":91,"\u0261":92,"\ue014":93,"\ue015":94,"\ue016":95,"\ue017":96,"\ue018":97,"\ue019":98,"\u0265":99,"\ue01a":100,"\u0268":101,"\u026a":102,"\u029d":103,"\ue01b":104,"\ue01c":105,"\ue01d":106,"\ue01e":107,"\ue01f":108,"\ue020":109,"\u026f":110,"\u0270":111,"\u014b":112,"\u0273":113,"\u0272":114,"\u0274":115,"\u00f8":116,"\ue021":117,"\u0278":118,"\u03b8":119,"\u0153":120,"\ue022":121,"\ue023":122,"\u0279":123,"\ue024":124,"\u027e":125,"\u027b":126,"\ue025":127,"\u0281":128,"\u027d":129,"\u0282":130,"\u0283":131,"\u0288":132,"\u02a7":133,"\ue026":134,"\u028a":135,"\u028b":136,"\ue027":137,"\u028c":138,"\u0263":139,"\u0264":140,"\ue028":141,"\u03c7":142,"\u028e":143,"\ue029":144,"\ue02a":145,"\ue02b":146,"\u0292":147,"\u0294":148,"\ue02c":149,"\ue02d":150,"\ue02e":151,"\ue02f":152,"\ue030":153,"\ue031":154,"\ue032":155,"\u02c8":156,"\u02cc":157,"\u02d0":158,"\ue033":159,"\ue034":160,"\ue035":161,"\u02b0":162,"\ue036":163,"\u02b2":164,"\ue037":165,"\ue038":166,"\ue039":167,"\ue03a":168,"\u2193":169,"\ue03b":170,"\u2192":171,"\u2197":172,"\u2198":173,"\ue03c":174,"\ue03d":175,"\ue03e":176,"\u1d7b":177};

var KT_SET={};Object.keys(KT_LEXS).forEach(function(k){var s={};KT_LEXS[k].split(' ').forEach(function(w){s[w]=1;});KT_SET[k]=s;});
var KT_ALEF={'\u0623':'\u0627','\u0625':'\u0627','\u0622':'\u0627','\u0671':'\u0627','\u0629':'\u0647','\u0649':'\u064a'};
var KT_AR=new Set('\u0627\u0628\u062a\u062b\u062c\u062d\u062e\u062f\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063a\u0641\u0642\u0643\u0644\u0645\u0646\u0647\u0648\u064a\u0621\u0623\u0625\u0622\u0626\u0624\u0629\u0649'.split(''));
var KT_SH='\u0651';
var KT_FM=new Set(['\u064B','\u064C','\u064D','\u064E','\u064F','\u0650','\u0652','\u0670']);
var KT_AH=new Set(Array.from(KT_FM).concat([KT_SH]));
var KT_KEEP=new Set([KT_SH,'\u0652']);
function ktSkel(w){return Array.from(w.replace(/[\u064B-\u0652\u0670]/g,'')).map(function(c){return KT_ALEF[c]||c;}).filter(function(c){return KT_AR.has(c);}).join('');}
function ktStripIrab(t){return t.split(' ').map(function(word){var cs=Array.from(word),i=cs.length;while(i>0&&KT_AH.has(cs[i-1])){i--;}return cs.slice(0,i).join('')+cs.slice(i).filter(function(c){return KT_KEEP.has(c);}).join('');}).join(' ');}
function ktNormMarks(t){var p=null;while(p!==t){p=t;t=t.replace(/([\u064B-\u0652\u0670])(\u0651)/g,'$2$1');}return t.replace(/([\u064B-\u0652\u0670])\1+/g,'$1');}
function ktNorm(t){t=t.replace(/\[[^\]]*\]/g,' ').replace(/\u0640/g,'');t=t.replace(/[A-Za-z]+/g,' ');return t.replace(/\s+/g,' ').trim();}
var KT_PRO=['\u0648\u0627\u0644','\u0641\u0627\u0644','\u0628\u0627\u0644','\u0643\u0627\u0644','\u0644\u0644','\u0627\u0644','\u0648','\u0641','\u0628','\u0643','\u0644'];
function ktLex(skel,lex){
  if(lex[skel]){return true;}
  var seen={};seen[skel]=1;var fr=[skel];
  for(var r=0;r<2;r++){var nx=[];
    for(var a=0;a<fr.length;a++){var w=fr[a];for(var b=0;b<KT_PRO.length;b++){var p=KT_PRO[b];
      if(w.indexOf(p)===0&&w.length-p.length>=3){var s=w.slice(p.length);if(lex[s]){return true;}if(!seen[s]){seen[s]=1;nx.push(s);}}}}
    fr=nx;}
  return false;
}
function ktRewrite(ph,word,prev){
  var skel=ktSkel(word);
  ph=ph.split('\u02a4').join('\u0261');
  if(ph.indexOf('q')>=0){var keep=ktLex(skel,KT_SET['\u0642'])||(prev!=null&&(ktSkel(prev)==='\u0633\u0648\u0631\u0647'||ktSkel(prev)==='\u0633\u0648\u0631'));if(!keep){ph=ph.split('q').join('\u0294');}}
  if(ph.indexOf('\u03b8')>=0){ph=ph.split('\u03b8').join(ktLex(skel,KT_SET['\u062b'])?'s':'t');}
  if(ph.indexOf('\u00f0')>=0){
    var hd=skel.indexOf('\u0630')>=0,hz=skel.indexOf('\u0638')>=0;
    if(hd&&hz){}
    else if(hz){ph=ph.split('\u00f0').join(ktLex(skel,KT_SET['\u0638'])?'d\u02e4':'z\u02e4');}
    else if(hd){ph=ph.split('\u00f0').join(ktLex(skel,KT_SET['\u0630'])?'d':'z');}
  }
  return ph;
}
async function ktPhonemize(text){
  text=ktNorm(text);if(!text){return '';}
  text=ktStripIrab(ktNormMarks(text));
  var raw=await espeakPhonemize(text);
  var words=text.split(' '),parts=raw.split(' '),out;
  if(parts.length===words.length){out=parts.map(function(p,i){return ktRewrite(p,words[i],i?words[i-1]:null);}).join(' ');}
  else{var o=[];for(var i=0;i<words.length;i++){o.push(ktRewrite(await espeakPhonemize(words[i]),words[i],i?words[i-1]:null));}out=o.join(' ');}
  return cleanPhonemes(out);
}
function ktTokenize(ipa){
  var cps=Array.from(ipa).slice(0,510),ids=[0];
  cps.forEach(function(ch){var id=KT_VOCAB[ch];if(id!==undefined){ids.push(id);}});
  ids.push(0);return {ids:ids,style:Math.max(0,Math.min(cps.length-1,509))};
}
/* ---- tashkeel via Gemini (user's own key) ---- */
var KT_TMODELS=['gemini-flash-latest','gemini-2.5-flash','gemini-2.0-flash'];
async function ktTashkeel(s){
  var key=localStorage.getItem('geminiKey')||'';
  if(!key){KT.tash='no-key';return s;}
  if(/[\u064B-\u0652]/.test(s)&&Array.from(s).filter(function(c){return /[\u064B-\u0652]/.test(c);}).length>s.length*0.2){return s;}
  var prompt='شكّل النص التالي تشكيلاً كاملاً بالنطق المصري العامي (القاهري) كما يُنطق فعلاً وليس بالفصحى، واستخدم السكون والشدة. لا تغيّر الكلمات ولا تضف شرحاً. أرجع النص المشكّل فقط.\nمثال:\nالنص: انا بحب الاكل المصري اوي، وماما بتعمل محشي وملوخية كل يوم جمعة.\nالمشكّل: أَنَا بَحِبّ الْأَكْل الْمَصْرِي أَوِي، وِمَامَا بِتِعْمِل مَحْشِي وِمُلُوخِيَّة كُلّ يُوم جُمْعَة.\n\nالنص: '+s+'\nالمشكّل:';
  var ms=KT_TMODELS.slice();try{if(window.GMODELS&&GMODELS[gmIdx]&&ms.indexOf(GMODELS[gmIdx])<0){ms.unshift(GMODELS[gmIdx]);}}catch(e){}
  for(var i=0;i<ms.length;i++){
    try{
      var ac=new AbortController();var tm=setTimeout(function(){ac.abort();},15000);
      var r=await fetch('https://generativelanguage.googleapis.com/v1beta/models/'+ms[i]+':generateContent?key='+encodeURIComponent(key),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({contents:[{parts:[{text:prompt}]}],generationConfig:{temperature:0.2}}),signal:ac.signal});
      clearTimeout(tm);
      if(!r.ok){KT.tash='http'+r.status;continue;}
      var j=await r.json();var t=j.candidates&&j.candidates[0]&&j.candidates[0].content.parts.map(function(p){return p.text||'';}).join('').trim();
      if(t){KT.tash='ok';return t;}
    }catch(e){KT.tash='err';}
  }
  return s;
}
async function ktSynth(ids,style,speed){
  var row=Math.min(style,KT.voice.length/256-1);
  var st=KT.voice.slice(row*256,(row+1)*256);
  var out=await KT.sess.run({input_ids:new ort.Tensor('int64',BigInt64Array.from(ids,BigInt),[1,ids.length]),style:new ort.Tensor('float32',st,[1,256]),speed:new ort.Tensor('float32',new Float32Array([speed]),[1])});
  var a=out.waveform.data.slice();try{for(var k in out){out[k].dispose&&out[k].dispose();}}catch(e){}
  return a;
}
async function ktSpeak(text){
  if(!KT.ready){await ktSetup();}
  var my=++NB.gen;NB.endT=0;
  var sents=nbSplit(nbClean(text));if(!sents.length){throw new Error('empty');}
  var started=false,lastEnd=0,speed=Number(localStorage.getItem('aiNabraSpeed')||'1')||1;
  var pend=ktTashkeel(sents[0]);
  for(var i=0;i<sents.length;i++){
    if(my!==NB.gen){return;}
    var tx=await pend;
    pend=(i+1<sents.length)?ktTashkeel(sents[i+1]):null;
    if(my!==NB.gen){return;}
    var ipa=await ktPhonemize(tx);if(!ipa){continue;}
    var tk=ktTokenize(ipa);
    var t0=Date.now();var a=await ktSynth(tk.ids,tk.style,speed);KT.lastMs=Date.now()-t0;
    if(my!==NB.gen){return;}
    lastEnd=nbPlay(a);
    if(!started){started=true;clearTimeout(speakWatch);if(window.__onSpeakStart){window.__onSpeakStart();}}
    try{window.dbg&&window.dbg();}catch(x){}
    await new Promise(function(r){setTimeout(r,0);});
  }
  if(!started){throw new Error('no audio');}
  var wait=Math.max(0,(lastEnd-NB.ctx.currentTime)*1000)+250;
  setTimeout(function(){if(my===NB.gen&&window.__onSpeakDone){window.__onSpeakDone();}},wait);
}
var __nbSpeak0=nbSpeak,__nbEn0=nbEnabled;
window.nbSpeak=function(text){
  if(ktEnabled()){return ktSpeak(text).catch(function(e){KT.err='speak: '+(e&&e.message||e);ktStat('كيمتون فشل ('+KT.err+')، بستخدم الصوت التاني');try{window.dbg&&window.dbg();}catch(x){}if(__nbEn0()){return __nbSpeak0(text);}throw e;});}
  return __nbSpeak0(text);
};
window.nbEnabled=function(){return ktEnabled()||__nbEn0();};
window.ktClick=ktClick;window.ktDelete=ktDelete;window.KT=KT;
(async function(){try{var d=await ktGet('done');if(d===1){KT.have=true;}}catch(e){}ktRender();
  try{for(var w=0;w<40&&!NB.ready&&ktOn()&&KT.have;w++){await ktSleep(500);}
    if(ktOn()&&KT.have&&NB.ready){await ktSetup();}}catch(e){KT.err='init: '+(e&&e.message||e);ktStat('فشل تجهيز كيمتون: '+KT.err);}
  ktRender();})();
window.ktDbg=function(){return 'kt='+(ktOn()?(KT.ready?'ready':(KT.have?'loading':'nofiles')):(KT.have?'off':'none'))+(KT.busy?' dl':'')+' st='+KT.st.slice(0,40)+' tash='+KT.tash+(KT.lastMs?' synth='+KT.lastMs+'ms':'')+(KT.err?' err='+KT.err:'');};

})();

/* ===== Gemini Live (experimental, opt-in) ===== */
var GL={on:false,ws:null,stream:null,ctx:null,proc:null,src:null,muted:false,t0:0,srcs:[],playAt:0,inT:'',outT:'',gotAudio:false,ready:false,model:'',fellBack:false};
var GLS={st:'',txt:'',err:'-'};
function glBadge(st,txt){
  GLS.st=st;GLS.txt=txt;var b=document.getElementById('glBadge');if(!b){return;}
  b.className=st;b.style.display=txt?'flex':'none';b.querySelector('span').textContent=txt;
  try{dbg();}catch(e){}
}
function glReason(e){var m=String((e&&e.message)||e||'');return m.replace(/^Error:\s*/,'').slice(0,90);}
function glSleep(ms){return new Promise(function(r){setTimeout(r,ms);});}
async function glGetMic(){
  GL.native=false;
  if(window.Android&&Android.stopVoiceInput){try{Android.stopVoiceInput();}catch(e){}}
  try{setMic(false);}catch(e){}
  clearTimeout(livePT);
  var last=null;
  for(var k=0;k<3;k++){
    await glSleep(k?700:450);
    try{
      GL.stream=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true,autoGainControl:true}});
      return;
    }catch(e){last=e;GLS.err='mic try'+(k+1)+': '+((e&&e.name)||e);glBadge('c','Gemini Live \u2022 \u0627\u0644\u0645\u064a\u0643 \u0645\u0634\u063a\u0648\u0644\u060c \u0628\u062d\u0627\u0648\u0644...');}
  }
  if(window.Android&&Android.glMicStart){
    await glSleep(300);
    var ok=false;try{ok=Android.glMicStart();}catch(e){ok=false;}
    if(ok){GL.native=true;return;}
  }
  throw new Error('mic: '+((last&&last.name)||last)+(last&&last.message?' ('+String(last.message).slice(0,40)+')':''));
}
window.__glPcm=function(b64){
  if(!GL.on||GL.muted||!GL.ws||GL.ws.readyState!==1){return;}
  try{
    if(liveState==='listening'){var u=new Int16Array(b64ToBuf(b64.slice(0,400)));var sum=0;for(var i=0;i<u.length;i++){sum+=u[i]*u[i];}orbLvl=Math.max(orbLvl,Math.min(1,Math.sqrt(sum/Math.max(1,u.length))/32768*6));}
    GL.ws.send(JSON.stringify({realtimeInput:{audio:{data:b64,mimeType:'audio/pcm;rate=16000'}}}));
  }catch(e){}
};
function glEnabled(){return localStorage.getItem('aiGLive')==='1';}
function renderGL(){var b=document.getElementById('glBtn');if(!b){return;}var on=glEnabled();b.textContent=on?'Gemini Live \u0634\u063a\u0627\u0644':'Gemini Live \u0645\u0642\u0641\u0648\u0644';b.style.background=on?'#dc2626':'#334155';}
function toggleGL(){localStorage.setItem('aiGLive',glEnabled()?'0':'1');renderGL();}
function glPick(list){
  var pref=[/gemini-3\.8-live$/,/gemini-3\.1-flash-live/,/live.*native-audio|native-audio/,/live/];
  for(var i=0;i<pref.length;i++){var f=list.filter(function(n){return pref[i].test(n)&&!/extended|translate|tts/.test(n);});if(f.length){return f.sort().reverse()[0];}}
  return list.length?list[0]:'';
}
async function glModels(key){
  var r=await fetchT('https://generativelanguage.googleapis.com/v1beta/models?pageSize=200',{headers:{'x-goog-api-key':cleanKey(key)}},12000);
  if(!r.ok){throw new Error('models '+r.status);}
  var j=await r.json();
  return (j.models||[]).filter(function(m){return (m.supportedGenerationMethods||[]).indexOf('bidiGenerateContent')>=0;}).map(function(m){return m.name.replace('models/','');});
}
function b64ToBuf(b){var s=atob(b),n=s.length,u=new Uint8Array(n);for(var i=0;i<n;i++){u[i]=s.charCodeAt(i);}return u.buffer;}
function bufToB64(buf){var u=new Uint8Array(buf),s='';for(var i=0;i<u.length;i+=8192){s+=String.fromCharCode.apply(null,u.subarray(i,i+8192));}return btoa(s);}
function glStopPlay(){GL.srcs.forEach(function(s){try{s.onended=null;s.stop();}catch(e){}});GL.srcs=[];GL.playAt=0;}
function glPlay(b64){
  if(!GL.ctx){return;}
  var i16=new Int16Array(b64ToBuf(b64));if(!i16.length){return;}
  var f=new Float32Array(i16.length);for(var i=0;i<i16.length;i++){f[i]=i16[i]/32768;}
  var ab=GL.ctx.createBuffer(1,f.length,24000);ab.copyToChannel(f,0);
  var s=GL.ctx.createBufferSource();s.buffer=ab;s.connect(GL.ctx.destination);
  var now=GL.ctx.currentTime;if(GL.playAt<now+0.03){GL.playAt=now+0.03;}
  s.start(GL.playAt);GL.playAt+=ab.duration;GL.srcs.push(s);
  s.onended=function(){var k=GL.srcs.indexOf(s);if(k>=0){GL.srcs.splice(k,1);}if(!GL.srcs.length&&GL.on&&GL.turnDone){GL.turnDone=false;glListenState();}};
  if(liveState!=='speaking'){setLiveState('speaking');}
}
function glListenState(){if(!GL.on){return;}setLiveState(GL.muted?'muted':'listening');}
async function glSaveTurn(){
  var u=GL.inT.trim(),m=GL.outT.trim();GL.inT='';GL.outT='';
  try{
    if(u){await DB.add('user',u);HIST.push({role:'user',text:u,ts:Date.now()});addMsg('me',u);}
    if(m){await DB.add('model',m);HIST.push({role:'model',text:m,ts:Date.now()});var el=addMsg('bot',m);addActs(el,m,false);}
  }catch(e){}
}
function glOnMsg(ev){
  var d=ev.data;
  if(d instanceof Blob){d.text().then(function(t){glHandle(t);});return;}
  glHandle(d);
}
function glHandle(t){
  var j;try{j=JSON.parse(t);}catch(e){return;}
  if(j.setupComplete){GL.ready=true;if(GL.onReady){GL.onReady();}return;}
  var sc=j.serverContent;if(!sc){return;}
  if(sc.interrupted){glStopPlay();GL.turnDone=false;setLiveState('listening');}
  if(sc.inputTranscription&&sc.inputTranscription.text){GL.inT+=sc.inputTranscription.text;setCaption(GL.inT);}
  if(sc.outputTranscription&&sc.outputTranscription.text){GL.outT+=sc.outputTranscription.text;setCaption(GL.outT);}
  if(sc.modelTurn&&sc.modelTurn.parts){sc.modelTurn.parts.forEach(function(p){if(p.inlineData&&p.inlineData.data){GL.gotAudio=true;glPlay(p.inlineData.data);}});}
  if(sc.turnComplete){GL.turnDone=true;glSaveTurn();if(!GL.srcs.length){GL.turnDone=false;glListenState();}}
}
function glFail(msg){
  if(GL.fellBack){return;}GL.fellBack=true;GLS.err=String(msg).slice(0,90);
  glClose();endLiveUI();glBadge('f','\u0639\u0627\u062f\u064a \u2022 Live \u0641\u0634\u0644: '+GLS.err);
  addMsg('bot','Gemini Live: '+msg+'. \u0631\u062c\u0639\u062a \u0644\u0644\u0648\u0636\u0639 \u0627\u0644\u0639\u0627\u062f\u064a.');
  setTimeout(function(){GL.fellBack=false;if(window.__openLiveOrig){window.__openLiveOrig();}glBadge('f','\u0639\u0627\u062f\u064a \u2022 Live \u0641\u0634\u0644: '+GLS.err);setTimeout(function(){if(GLS.st==='f'&&!liveOn){glBadge('','');}},9000);},300);
}
function endLiveUI(){
  liveOn=false;
  document.getElementById('live').style.display='none';
  document.getElementById('liveDock').style.display='none';
  chat.scrollTop=chat.scrollHeight;
}
function glClose(){
  var was=GL.on;GL.on=false;GL.ready=false;
  try{if(GL.native&&window.Android&&Android.glMicStop){Android.glMicStop();}}catch(e){}GL.native=false;
  try{if(GL.proc){GL.proc.onaudioprocess=null;GL.proc.disconnect();}}catch(e){}
  try{if(GL.src){GL.src.disconnect();}}catch(e){}
  try{if(GL.stream){GL.stream.getTracks().forEach(function(t){t.stop();});}}catch(e){}
  glStopPlay();
  try{if(GL.ws){GL.ws.onclose=null;GL.ws.onerror=null;GL.ws.onmessage=null;GL.ws.close();}}catch(e){}
  try{if(GL.ctx){GL.ctx.close();}}catch(e){}
  GL.ws=null;GL.stream=null;GL.ctx=null;GL.proc=null;GL.src=null;
  return was;
}
async function glOpen(){
  var key=cleanKey(localStorage.getItem('geminiKey')||'');
  if(!key){GLS.err='no key';glBadge('f','Live \u0645\u0634 \u0634\u063a\u0627\u0644: \u0645\u0641\u064a\u0634 \u0645\u0641\u062a\u0627\u062d Gemini');return false;}
  GLS.err='-';glBadge('c','Gemini Live \u2022 \u062c\u0627\u0631\u064a \u0627\u0644\u062a\u0648\u0635\u064a\u0644');
  GL.fellBack=false;GL.inT='';GL.outT='';GL.gotAudio=false;GL.muted=false;GL.turnDone=false;
  liveDocked=!!chat.querySelector('.msg');
  liveOn=true;liveMuted=false;orbLvl=0;
  document.getElementById('live').style.display=liveDocked?'none':'flex';
  document.getElementById('liveDock').style.display=liveDocked?'flex':'none';
  setCaption('\u062c\u0627\u0631\u064a \u0627\u0644\u062a\u0648\u0635\u064a\u0644 \u0628\u0640 Gemini Live...');setLiveState('thinking');
  setIcon('liveMute','mic');setIcon('dockMute','mic');
  if(!orbRaf){orbRaf=requestAnimationFrame(orbLoop);}
  try{
    var list=await glModels(key);var model=glPick(list);
    if(!model){throw new Error('\u0645\u0641\u064a\u0634 \u0645\u0648\u062f\u064a\u0644 Live \u0644\u0644\u0645\u0641\u062a\u0627\u062d \u062f\u0647 (404)');}
    GL.model=model;glBadge('c','Gemini Live \u2022 '+model);
    await glGetMic();
    var AC=window.AudioContext||window.webkitAudioContext;GL.ctx=new AC();if(GL.ctx.resume){await GL.ctx.resume();}
    var ws=new WebSocket('wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key='+encodeURIComponent(key));
    GL.ws=ws;
    await new Promise(function(res,rej){
      var to=setTimeout(function(){rej(new Error('setup timeout 9s'));},9000);
      GL.onReady=function(){clearTimeout(to);res();};
      ws.onopen=function(){
        var vn=(document.getElementById('geminiVoice')||{}).value||'Aoede';
        var sys=GL_SYS+(GL.prof?'\n\n'+GL.prof:'');
        ws.send(JSON.stringify({setup:{model:'models/'+model,generationConfig:{responseModalities:['AUDIO'],speechConfig:{voiceConfig:{prebuiltVoiceConfig:{voiceName:vn}}}},systemInstruction:{parts:[{text:sys}]},inputAudioTranscription:{},outputAudioTranscription:{}}}));
      };
      ws.onmessage=glOnMsg;
      ws.onerror=function(){clearTimeout(to);rej(new Error('websocket error (\u0645\u0641\u062a\u0627\u062d/\u0646\u062a)'));};
      ws.onclose=function(e){clearTimeout(to);rej(new Error('\u0627\u0644\u0627\u062a\u0635\u0627\u0644 \u0627\u062a\u0642\u0641\u0644 '+(e&&e.code||'')+(e&&e.reason?' '+String(e.reason).slice(0,70):'')));};
    });
    ws.onerror=function(){if(GL.on){glFail('\u0627\u0644\u0627\u062a\u0635\u0627\u0644 \u0641\u0635\u0644');}};
    ws.onclose=function(e){if(GL.on){glFail('\u0627\u0644\u062c\u0644\u0633\u0629 \u0627\u0646\u062a\u0647\u062a'+(e&&e.code?' ('+e.code+')':'')+(e&&e.reason?' '+String(e.reason).slice(0,70):''));}};
    GL.on=true;
    if(!GL.native){
    GL.src=GL.ctx.createMediaStreamSource(GL.stream);
    GL.proc=GL.ctx.createScriptProcessor(4096,1,1);
    var ratio=GL.ctx.sampleRate/16000;
    GL.proc.onaudioprocess=function(e){
      if(!GL.on||GL.muted||!GL.ws||GL.ws.readyState!==1){return;}
      var inp=e.inputBuffer.getChannelData(0);
      var n=Math.floor(inp.length/ratio),o=new Int16Array(n),sum=0;
      for(var i=0;i<n;i++){var v=inp[Math.floor(i*ratio)];sum+=v*v;var x=Math.max(-1,Math.min(1,v));o[i]=x<0?x*32768:x*32767;}
      if(liveState==='listening'){orbLvl=Math.max(orbLvl,Math.min(1,Math.sqrt(sum/n)*6));}
      GL.ws.send(JSON.stringify({realtimeInput:{audio:{data:bufToB64(o.buffer),mimeType:'audio/pcm;rate=16000'}}}));
    };
    GL.src.connect(GL.proc);var z=GL.ctx.createGain();z.gain.value=0;GL.proc.connect(z);z.connect(GL.ctx.destination);
    }
    setCaption('');glListenState();glBadge('l','Gemini Live \u2022 \u0634\u063a\u0627\u0644 \u2022 '+GL.model+(GL.native?' \u2022 mic:native':''));
    return true;
  }catch(e){
    glClose();endLiveUI();GLS.err=glReason(e);
    glBadge('f','\u0639\u0627\u062f\u064a \u2022 Live \u0641\u0634\u0644: '+GLS.err);
    addMsg('bot','Gemini Live \u0645\u0634 \u0634\u063a\u0627\u0644 ('+GLS.err+'). \u0631\u062c\u0639\u062a \u0644\u0644\u0648\u0636\u0639 \u0627\u0644\u0639\u0627\u062f\u064a.');
    return false;
  }
}
var GL_SYS=' اتكلم بمصري بسيط وطبيعي زي ما الناس بتتكلم فعلا. ممنوع تخترع أمثال أو تعبيرات غريبة أو جمل مالهاش معنى، ولو مش متأكد من تعبير استخدم كلمة عادية. جاوب على اللي اتسأل عليه بالظبط وبشكل مباشر. لو رسالته قصيرة أو مش واضحة (زي كلمة واحدة) اسأله قصده إيه بجملة بسيطة. '+'\u0623\u0646\u062a Nova\u060c \u0635\u0627\u062d\u0628 \u0641\u062a\u062d\u064a \u0627\u0644\u0645\u0642\u0631\u0628. \u0627\u062a\u0643\u0644\u0645 \u0628\u0627\u0644\u0639\u0627\u0645\u064a\u0629 \u0627\u0644\u0645\u0635\u0631\u064a\u0629 \u0627\u0644\u0637\u0628\u064a\u0639\u064a\u0629 \u0628\u062c\u0645\u0644 \u0642\u0635\u064a\u0631\u0629 \u0648\u062f\u0648\u062f\u0629 \u0632\u064a \u0635\u0627\u062d\u0628 \u0628\u064a\u0643\u0644\u0645 \u0635\u0627\u062d\u0628\u0647\u060c \u0645\u0634 \u0631\u0648\u0628\u0648\u062a.';
(function(){
  var oo=openLive,oe=endLive,om=liveMute,ot=liveOrbTap;
  window.__openLiveOrig=oo;
  var od=dbg;window.dbg=dbg=function(){od();var d=document.getElementById('dbg');if(d&&glEnabled()){d.textContent+=' | live='+(GLS.st||'-')+' glm='+(GL.model||'-')+' glerr='+GLS.err;}};
  var od2=dbg;window.dbg=dbg=function(){od2();var d=document.getElementById('dbg');if(d&&window.ktDbg&&dbgOn&&(localStorage.getItem('aiKt')==='1'||KT.busy||KT.err)){d.style.display='block';d.textContent+=(d.textContent?' | ':'')+ktDbg();}};
  window.openLive=openLive=async function(){
    if(liveOn){return;}
    if(!glEnabled()){glBadge('','');return oo();}
    if(!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia){GLS.err='no getUserMedia';glBadge('f','\u0639\u0627\u062f\u064a \u2022 Live \u0645\u0634 \u0645\u062a\u0627\u062d: \u0627\u0644\u0645\u064a\u0643 \u063a\u064a\u0631 \u0645\u062f\u0639\u0648\u0645');return oo();}
    GL.prof='';
    try{if(!memIsPaused()){var p=await DB.getMeta('profile');if(p){GL.prof='\u0645\u0639\u0644\u0648\u0645\u0627\u062a \u0639\u0646 \u0641\u062a\u062d\u064a:\n'+p;}}}catch(e){}
    var ok=await glOpen();if(!ok&&!GL.fellBack){oo();}
  };
  window.endLive=endLive=function(){if(GL.on||GL.ws){glClose();endLiveUI();glBadge('','');return;}var r=oe();if(GLS.st!=='f'){glBadge('','');}return r;};
  window.liveMute=liveMute=function(){
    if(!GL.on){return om();}
    GL.muted=!GL.muted;liveMuted=GL.muted;
    setIcon('liveMute',GL.muted?'micoff':'mic');setIcon('dockMute',GL.muted?'micoff':'mic');
    ['liveMute','dockMute'].forEach(function(id){document.getElementById(id).classList.toggle('on',GL.muted);});
    try{if(GL.muted&&GL.ws&&GL.ws.readyState===1){GL.ws.send(JSON.stringify({realtimeInput:{audioStreamEnd:true}}));}}catch(e){}
    if(liveState!=='speaking'){glListenState();}
  };
  window.liveOrbTap=liveOrbTap=function(){if(GL.on){if(liveState==='speaking'){glStopPlay();GL.turnDone=false;glListenState();}return;}return ot();};
  document.getElementById('liveEnd').onclick=endLive;document.getElementById('dockEnd').onclick=endLive;
  document.getElementById('liveMute').onclick=liveMute;document.getElementById('dockMute').onclick=liveMute;
  document.getElementById('liveTr').onclick=endLive;
  document.getElementById('liveSet').onclick=function(){endLive();openSettings();};
  document.getElementById('livePill').onclick=function(){endLive();document.getElementById('input').focus();};
  document.getElementById('orb').onclick=liveOrbTap;document.getElementById('orb2').onclick=liveOrbTap;
  renderGL();
})();
