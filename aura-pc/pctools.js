/* PC implementations for basic tools, no native bridge. */
(function(){
function arithmetic(input){
 var s=String(input||'').replace(/[٠-٩]/g,function(c){return c.charCodeAt(0)-1632;}).replace(/[×]/g,'*').replace(/[÷]/g,'/');
 if(s.length>500||/[^\d\s.+*/%()^\-]/.test(s)){throw Error('expression');}
 var tokens=s.match(/(?:\d+(?:\.\d*)?|\.\d+)|[+*/%()^\-]/g)||[],i=0,depth=0;
 function atom(){if(++depth>50){throw Error('depth');}var t=tokens[i++],v;
  if(t==='('){v=expr();if(tokens[i++]!==')'){throw Error('parenthesis');}}
  else if(t&&/^(\d|\.)/.test(t)){v=Number(t);}else{throw Error('number');}depth--;return v;}
 function power(){var a=atom();if(tokens[i]==='^'){i++;a=Math.pow(a,unary());}return a;}
 function unary(){if(tokens[i]==='+'){i++;return unary();}if(tokens[i]==='-'){i++;return -unary();}return power();}
 function term(){var a=unary();while(['*','/','%'].indexOf(tokens[i])>=0){var op=tokens[i++],b=unary();a=op==='*'?a*b:op==='/'?a/b:a%b;}return a;}
 function expr(){var a=term();while(tokens[i]==='+'||tokens[i]==='-'){var op=tokens[i++],b=term();a=op==='+'?a+b:a-b;}return a;}
 var result=expr();if(i!==tokens.length||!Number.isFinite(result)){throw Error('result');}return result;
}
window.pcArithmetic=arithmetic;
var calcDecl=TOOLS[0].function_declarations.find(function(d){return d.name==='calc';});if(calcDecl){calcDecl.description='Calculate an arithmetic expression with + - * / % ^ and parentheses. Uses JavaScript numeric precision, not arbitrary precision.';}
var orig=window.runTool;
window.runTool=async function(name,a){a=a||{};
 if(name==='create_file'){return pcTool('pc_file_write',a);}
 if(name==='calc'){try{return String(arithmetic(a.expression));}catch(e){return 'التعبير الحسابي مش صالح أو النتيجة مش رقم محدود.';}}
 if(name==='now'){return new Date().toLocaleString('ar-EG',{timeZone:'Africa/Cairo',weekday:'long',year:'numeric',month:'long',day:'numeric',hour:'2-digit',minute:'2-digit',second:'2-digit'})+' (Africa/Cairo)';}
 if(name==='save_note'){try{var raw=localStorage.getItem('aiNotes');var notes=raw===null?[]:JSON.parse(raw);if(!Array.isArray(notes)){throw Error('notes');}notes.push({text:String(a.text||''),ts:Date.now()});lsSet('aiNotes',notes.slice(-200));return 'اتحفظت الملاحظة.';}catch(e){return 'الملاحظة متحفظتش. في مشكلة في تخزين المتصفح.';}}
 if(name==='list_notes'){try{var raw=localStorage.getItem('aiNotes'),n=raw===null?[]:JSON.parse(raw);if(!Array.isArray(n)||!n.every(function(x){return x&&typeof x.text==='string';})){throw Error('notes');}return n.length?n.slice(-20).map(function(x,i){return (i+1)+'. '+x.text;}).join('\n'):'مفيش ملاحظات محفوظة.';}catch(e){return 'الملاحظات المحفوظة مش بصيغة سليمة. البيانات زي ما هي ومتمسحتش.';}}
 if(name==='toast'){pcToast(a.text||'');return 'ظهر التنبيه.';}
 if(name==='copy_text'){try{await navigator.clipboard.writeText(String(a.text||''));return 'اتنسخ النص.';}catch(e){return 'المتصفح مسمحش بالنسخ. انسخ النص بنفسك.';}}
 if(name==='open_link'){
  var u;try{u=new URL(String(a.url||''));if(!/^https?:$/.test(u.protocol)){throw Error('scheme');}}catch(e){return 'الرابط لازم يكون http أو https صالح.';}
  var yes=await confirmCard('فتح رابط في المتصفح',u.href,'افتح');if(!yes){return 'اتلغى فتح الرابط.';}
  window.open(u.href,'_blank','noopener,noreferrer');return 'طلبت فتح الرابط. لو المتصفح منع النافذة، افتحه بنفسك.';
 }
 return orig(name,a);
};
window.runTool.__pcFiles=orig.__pcFiles;
// Speech still requires a native bridge, so do not advertise it as a PC tool.
TOOLS[0].function_declarations=TOOLS[0].function_declarations.filter(function(d){return d.name!=='speak';});
})();
