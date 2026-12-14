/* Aura - small, safe markdown renderer for answers.
   No dependencies. Everything is escaped first, so model output can never inject HTML.
   Supported: fenced code blocks, inline code, bold, italic, headings, bullet and numbered
   lists, blockquotes, horizontal rules, [text](http...) links and bare http(s) links. */
(function(){
  'use strict';
  var ESC={'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'};
  function esc(s){return String(s).replace(/[&<>"']/g,function(c){return ESC[c];});}
  function safeUrl(u){return /^https?:\/\//i.test(String(u||''));}
  function link(u,label){
    return '<a href="'+u+'" target="_blank" rel="noopener noreferrer">'+label+'</a>';
  }

  function inline(src){
    var store=[];
    function keep(html){store.push(html);return '\u0000'+(store.length-1)+'\u0000';}
    var s=esc(src);
    /* inline code first so nothing inside it is touched */
    s=s.replace(/`([^`\n]+)`/g,function(m,c){return keep('<code>'+c+'</code>');});
    /* markdown links, only http(s) */
    s=s.replace(/\[([^\]\n]{1,200})\]\((https?:\/\/[^\s)]+)\)/g,function(m,t,u){
      return keep(link(u,t));
    });
    /* bare urls */
    s=s.replace(/(^|[\s(])(https?:\/\/[^\s<)\u0000]+)/g,function(m,p,u){return p+keep(link(u,u));});
    /* bold then italic */
    s=s.replace(/\*\*([^*\n]+)\*\*/g,'<strong>$1</strong>');
    s=s.replace(/(^|[\s(\u0000])\*([^*\n]+)\*(?=[\s).,!?:;\u0000]|$)/g,'$1<em>$2</em>');
    s=s.replace(/(^|[\s(\u0000])_([^_\n]+)_(?=[\s).,!?:;\u0000]|$)/g,'$1<em>$2</em>');
    s=s.replace(/\u0000(\d+)\u0000/g,function(m,i){return store[+i];});
    return s;
  }

  function html(text){
    var src=String(text==null?'':text).replace(/\r\n?/g,'\n');
    var lines=src.split('\n');
    var out=[],i=0,listType='',listBuf=[],quoteBuf=[],para=[];

    function flushPara(){ if(para.length){ out.push('<p>'+para.join('<br>')+'</p>'); para=[]; } }
    function flushList(){ if(listType){ out.push('<'+listType+'>'+listBuf.join('')+'</'+listType+'>'); listBuf=[]; listType=''; } }
    function flushQuote(){ if(quoteBuf.length){ out.push('<blockquote>'+quoteBuf.join('<br>')+'</blockquote>'); quoteBuf=[]; } }
    function flushAll(){ flushPara(); flushList(); flushQuote(); }

    while(i<lines.length){
      var line=lines[i];
      var fence=line.match(/^\s*```([A-Za-z0-9+#._-]*)\s*$/);
      if(fence){
        flushAll();
        var lang=fence[1]||'';
        var code=[];
        i++;
        while(i<lines.length&&!/^\s*```\s*$/.test(lines[i])){code.push(lines[i]);i++;}
        i++; /* skip closing fence */
        out.push('<pre><code'+(lang?' class="lang-'+esc(lang)+'"':'')+'>'+esc(code.join('\n'))+'</code></pre>');
        continue;
      }
      if(!line.trim()){ flushAll(); i++; continue; }
      var h=line.match(/^\s*(#{1,6})\s+(.*)$/);
      if(h){
        flushAll();
        var lvl=Math.min(h[1].length+1,5);
        out.push('<h'+lvl+'>'+inline(h[2])+'</h'+lvl+'>');
        i++; continue;
      }
      if(/^\s*([-*_])\1{2,}\s*$/.test(line)){ flushAll(); out.push('<hr>'); i++; continue; }
      var q=line.match(/^\s*>\s?(.*)$/);
      if(q){ flushPara(); flushList(); quoteBuf.push(inline(q[1])); i++; continue; }
      flushQuote();
      var ul=line.match(/^\s*[-*+]\s+(.*)$/);
      if(ul){
        flushPara();
        if(listType&&listType!=='ul'){flushList();}
        listType='ul'; listBuf.push('<li>'+inline(ul[1])+'</li>');
        i++; continue;
      }
      var ol=line.match(/^\s*\d{1,3}[.)]\s+(.*)$/);
      if(ol){
        flushPara();
        if(listType&&listType!=='ol'){flushList();}
        listType='ol'; listBuf.push('<li>'+inline(ol[1])+'</li>');
        i++; continue;
      }
      flushList();
      para.push(inline(line));
      i++;
    }
    flushAll();
    return out.join('');
  }

  function looksMd(t){
    t=String(t||'');
    return /```|\*\*|`[^`\n]+`|^\s*[-*+]\s|^\s*\d{1,3}[.)]\s|^\s*#{1,6}\s|^\s*>\s|^\s*([-*_])\1{2,}\s*$|\[[^\]]+\]\(https?:|https?:\/\//m.test(t);
  }

  /* Render into an element. Plain text stays plain text; markdown becomes safe HTML. */
  function mdInto(el,text){
    if(!el){return el;}
    var t=String(text==null?'':text);
    if(!looksMd(t)){ el.textContent=t; return el; }
    try{ el.innerHTML=html(t); }catch(e){ el.textContent=t; }
    return el;
  }


  /* ---- hooks: render bot bubbles and finished answers without touching script1.js ---- */
  var lastBot=null, installed=false;
  function mark(el){ try{ if(el&&el.setAttribute){el.setAttribute('data-md','1');} }catch(e){} }
  function renderEl(el){
    if(!el||!el.isConnected){return;}
    var t=el.textContent||'';
    if(el.getAttribute('data-md')==='1'){return;}
    if(!looksMd(t)){return;}
    mdInto(el,t); mark(el);
  }
  function install(){
    if(installed){return;}
    installed=true;
    if(typeof window.addMsg==='function'&&!window.addMsg.__md){
      var orig=window.addMsg;
      var wrapped=function(cls,text){
        var el=orig.apply(this,arguments);
        if(cls==='bot'){lastBot=el;try{renderEl(el);}catch(e){}}
        return el;
      };
      wrapped.__md=1;
      window.addMsg=wrapped;
    }
    /* history and welcome bubbles that were drawn before this ran */
    try{
      var all=document.querySelectorAll('#chat .msg.bot');
      for(var i=0;i<all.length;i++){renderEl(all[i]);}
    }catch(e){}
    setInterval(function(){
      var b=false;
      try{b=!!window.busy;}catch(e){}
      /* an answer is written into a bubble that already existed; render it once the turn ends */
      if(!b&&lastBot){try{renderEl(lastBot);}catch(e){}}
    },350);
  }
  if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',install);}else{install();}
  window.mdInstall=install;

  window.mdHTML=html;
  window.mdInto=mdInto;
  window.mdLooks=looksMd;
})();
