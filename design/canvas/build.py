#!/usr/bin/env python3
"""Génère index.html, une vue statique du canvas, à partir de canvas.json.

Usage : python3 design/canvas/build.py
La page s'ouvre directement dans un navigateur (pas de serveur nécessaire).
"""
import json
import pathlib

HERE = pathlib.Path(__file__).resolve().parent

TEMPLATE = r"""<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Canvas Ziko</title>
<style>
:root{--bg:#f4f1ea;--ink:#2a1f1a;--mid:#6e6259;--line:#d8d0c2;--accent:#c8381a}
*{box-sizing:border-box}
html,body{margin:0;height:100%;overflow:hidden;background:var(--bg);color:var(--ink);
  font:15px/1.4 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
header{position:fixed;inset:0 0 auto 0;z-index:10;display:flex;gap:6px;align-items:center;
  padding:10px 16px;background:rgba(255,255,255,.92);border-bottom:1px solid var(--line);flex-wrap:wrap}
header h1{font-size:16px;margin:0 12px 0 0}
header button{border:1px solid var(--line);background:#fff;border-radius:999px;padding:5px 12px;
  font:inherit;font-size:14px;cursor:pointer;color:var(--ink)}
header button[aria-pressed=true]{background:var(--ink);color:#fff;border-color:var(--ink)}
header .hint{margin-left:auto;color:var(--mid);font-size:13px}
#vp{position:absolute;inset:0;cursor:grab;touch-action:none}
#vp.drag{cursor:grabbing}
#world{position:absolute;left:0;top:0;transform-origin:0 0}
.el{position:absolute}
.container{border:1.5px solid var(--line);border-radius:14px;background:rgba(255,255,255,.55)}
.container>.ttl{position:absolute;top:-30px;left:4px;font-weight:700;font-size:18px;white-space:nowrap}
.shape{display:flex;align-items:center;padding:10px 14px;border:1.5px solid var(--line);overflow:hidden}
.shape .tx{width:100%}
.k-rounded{border-radius:12px}.k-pill{border-radius:999px}.k-ellipse{border-radius:50%}
.k-database{border-radius:50%/14px}
.text{white-space:normal}
.s-small{font-size:13px}.s-body{font-size:15px}.s-large{font-size:22px;font-weight:700}.s-title{font-size:34px;font-weight:800}
.text ul,.shape ul{margin:4px 0;padding-left:18px}
.img{object-fit:contain;border-radius:6px}
.link{display:flex;align-items:center;gap:8px;padding:8px 14px;border:1.5px solid var(--line);
  border-radius:12px;background:#fff;color:var(--accent);font-weight:600;text-decoration:none}
iframe.html{border:1px solid var(--line);border-radius:12px;background:#fff}
svg.lines{position:absolute;left:0;top:0;overflow:visible;pointer-events:none}
</style>
</head>
<body>
<header><h1>Canvas Ziko</h1><nav id="tabs"></nav><span class="hint">Glisser pour se déplacer · molette ou pincement pour zoomer</span></header>
<div id="vp"><div id="world"></div></div>
<script id="data" type="application/json">__DATA__</script>
<script>
const D = JSON.parse(document.getElementById('data').textContent);
const NAMED = {white:'#ffffff',peach:'#ffe4d6',green:'#dcefe3',yellow:'#fff1c2',blue:'#e3ecf8',
  purple:'#ece3f5',red:'#fbe1ea',gray:'#efece6',grey:'#efece6'};
const col = c => c == null ? null : (NAMED[c] || c);
function dark(hex){ if(!hex||hex[0]!=='#'||hex.length<7) return false;
  const [r,g,b]=[1,3,5].map(i=>parseInt(hex.substr(i,2),16)/255).map(v=>v<=.03928?v/12.92:((v+.055)/1.055)**2.4);
  return .2126*r+.7152*g+.0722*b < .25; }
// Le texte du canvas est rendu en nœuds DOM (jamais via innerHTML) :
// **gras**, `code`, listes « - » et retours à la ligne.
function inline(parent, s){
  const re=/\*\*(.+?)\*\*|`(.+?)`/g; let last=0, m;
  while((m=re.exec(s))){
    if(m.index>last) parent.append(s.slice(last,m.index));
    const el=document.createElement(m[1]!=null?'b':'code'); el.textContent=m[1]!=null?m[1]:m[2]; parent.append(el);
    last=re.lastIndex;
  }
  if(last<s.length) parent.append(s.slice(last));
}
function md(s){
  const frag=document.createDocumentFragment(); let ul=null, first=true;
  for(const l of String(s||'').split('\n')){
    const m=l.match(/^\s*[-•] (.*)/);
    if(m){ if(!ul){ul=document.createElement('ul');frag.append(ul)} const li=document.createElement('li'); inline(li,m[1]); ul.append(li); continue }
    if(ul){ul=null} else if(!first) frag.append(document.createElement('br'));
    inline(frag,l); first=false;
  }
  return frag;
}

// Les adresses viennent du JSON : on n'accepte que les images locales ou data:image,
// et les liens https.
function safeSrc(u){
  u=String(u||'');
  const m=u.match(/^images\/([\w.-]+)$/);
  if(m) return 'images/'+encodeURIComponent(m[1]);
  const d=u.match(/^data:(image\/[\w.+-]+)(;base64)?,(.*)$/s);
  if(!d) return '';
  const body=d[2]?Uint8Array.from(atob(d[3]),c=>c.charCodeAt(0)):decodeURIComponent(d[3]);
  return URL.createObjectURL(new Blob([body],{type:d[1]}));
}
function safeHref(u){ try{ const x=new URL(String(u)); return x.protocol==='https:' ? x.href : '#'; }catch{ return '#'; } }

const world = document.getElementById('world'), vp = document.getElementById('vp');
let view = {x:0,y:0,k:.4}, page = D.pages[0].id;
function apply(){ world.style.transform = `translate(${view.x}px,${view.y}px) scale(${view.k})`; }

function render(){
  world.innerHTML='';
  const els = D.order.map(id=>[id,D.elements[id]]).filter(([,e])=>e.page===page);
  const box = {};
  let minX=Infinity,minY=Infinity,maxX=-Infinity,maxY=-Infinity;
  const svg = document.createElementNS('http://www.w3.org/2000/svg','svg'); svg.classList.add('lines');
  svg.innerHTML = '<defs><marker id="ah" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0 0L10 5L0 10z" fill="#6e6259"/></marker></defs>';
  const sorted = els.slice().sort((a,b)=>(a[1].type==='container'?0:1)-(b[1].type==='container'?0:1));
  for(const [id,e] of sorted){
    if(e.type==='arrow') continue;
    let n;
    const x=e.x||0,y=e.y||0;
    if(e.type==='container'){ n=document.createElement('div'); n.className='el container';
      const t=document.createElement('div'); t.className='ttl'; t.textContent=e.text||''; n.append(t); if(e.color&&e.color!=='white') n.style.background=col(e.color); }
    else if(e.type==='shape'){ n=document.createElement('div'); n.className='el shape k-'+(e.kind||'rect')+' s-'+(e.size||'body');
      const bg=col(e.color)||'#fff'; n.style.background=bg; if(dark(bg)) n.style.color='#fff';
      if(e.stroke) n.style.borderColor=e.stroke;
      const tx=document.createElement('div'); tx.className='tx'; tx.style.textAlign=e.textAlign||'center'; tx.append(md(e.text)); n.append(tx); }
    else if(e.type==='text'){ n=document.createElement('div'); n.className='el text s-'+(e.size||'body');
      if(e.color) n.style.color=col(e.color); if(e.wrap) n.style.width=e.wrap+'px'; else n.style.whiteSpace='nowrap';
      n.append(md(e.text)); }
    else if(e.type==='image'){ n=document.createElement('img'); n.className='el img'; n.src=safeSrc(e.src); n.loading='lazy'; n.alt=''; }
    else if(e.type==='link'){ n=document.createElement('a'); n.className='el link'; n.href=safeHref(e.href); n.target='_blank'; n.rel='noopener';
      n.textContent='↗ '+(e.title||e.href); }
    else if(e.type==='html'){ n=document.createElement('iframe'); n.className='el html'; n.setAttribute('sandbox','allow-scripts'); n.srcdoc=e.html; }
    else if(e.type==='stroke'){
      const p=e.points||[]; const pts=[]; for(let i=0;i<p.length;i+=2) pts.push((x+p[i])+','+(y+p[i+1]));
      const pl=document.createElementNS('http://www.w3.org/2000/svg','polyline');
      pl.setAttribute('points',pts.join(' ')); pl.setAttribute('fill','none'); pl.setAttribute('stroke',col(e.color)||'#2a1f1a');
      pl.setAttribute('stroke-width',e.width||2); pl.setAttribute('stroke-linecap','round'); svg.appendChild(pl); continue; }
    else continue;
    n.style.left=x+'px'; n.style.top=y+'px';
    if(e.w) n.style.width=e.w+'px'; if(e.h) n.style.height=e.h+'px';
    world.appendChild(n);
    const w=e.w||n.offsetWidth||200, h=e.h||n.offsetHeight||40;
    box[id]={x,y,w,h};
    minX=Math.min(minX,x);minY=Math.min(minY,y-40);maxX=Math.max(maxX,x+w);maxY=Math.max(maxY,y+h);
  }
  const anchor=(b,side)=>({left:[b.x,b.y+b.h/2],right:[b.x+b.w,b.y+b.h/2],top:[b.x+b.w/2,b.y],bottom:[b.x+b.w/2,b.y+b.h]}[side]||[b.x+b.w/2,b.y+b.h/2]);
  for(const [,e] of els){
    if(e.type!=='arrow') continue;
    const a=box[e.from], b=box[e.to]; if(!a||!b) continue;
    const [x1,y1]=anchor(a,e.fromSide), [x2,y2]=anchor(b,e.toSide);
    const ln=document.createElementNS('http://www.w3.org/2000/svg','line');
    Object.entries({x1,y1,x2,y2,stroke:col(e.color)||'#6e6259','stroke-width':2}).forEach(([k,v])=>ln.setAttribute(k,v));
    if(e.dash) ln.setAttribute('stroke-dasharray','8 6');
    if(e.head!=='none') ln.setAttribute('marker-end','url(#ah)');
    svg.appendChild(ln);
    if(e.label){ const t=document.createElementNS('http://www.w3.org/2000/svg','text');
      t.setAttribute('x',(x1+x2)/2); t.setAttribute('y',(y1+y2)/2-6); t.setAttribute('text-anchor','middle');
      t.setAttribute('font-size','13'); t.setAttribute('fill','#6e6259'); t.textContent=e.label; svg.appendChild(t); }
  }
  world.appendChild(svg);
  if(minX<Infinity){
    const W=vp.clientWidth, H=vp.clientHeight-60;
    view.k=Math.min(W/(maxX-minX+80), H/(maxY-minY+80), 1);
    view.x=(W-(maxX-minX)*view.k)/2-minX*view.k; view.y=60+(H-(maxY-minY)*view.k)/2-minY*view.k;
  }
  apply();
}

const tabs=document.getElementById('tabs');
D.pages.forEach(p=>{ const b=document.createElement('button'); b.textContent=p.name; b.dataset.id=p.id;
  b.onclick=()=>{page=p.id; tabs.querySelectorAll('button').forEach(x=>x.setAttribute('aria-pressed',x.dataset.id===page)); render();};
  tabs.appendChild(b); });
tabs.querySelector('button').setAttribute('aria-pressed','true');

let drag=null; const pts=new Map();
vp.addEventListener('pointerdown',e=>{ if(e.target.closest('a,iframe')) return; vp.setPointerCapture(e.pointerId);
  pts.set(e.pointerId,[e.clientX,e.clientY]); drag={x:e.clientX,y:e.clientY}; vp.classList.add('drag'); });
vp.addEventListener('pointermove',e=>{ if(!pts.has(e.pointerId)) return;
  const prev=pts.get(e.pointerId); pts.set(e.pointerId,[e.clientX,e.clientY]);
  if(pts.size===2){ const [a,b]=[...pts.values()]; const other=[...pts.entries()].find(([k])=>k!==e.pointerId)[1];
    const d0=Math.hypot(prev[0]-other[0],prev[1]-other[1]), d1=Math.hypot(a[0]-b[0],a[1]-b[1]);
    zoom(d1/d0,(a[0]+b[0])/2,(a[1]+b[1])/2); return; }
  view.x+=e.clientX-prev[0]; view.y+=e.clientY-prev[1]; apply(); });
const up=e=>{ pts.delete(e.pointerId); if(!pts.size){drag=null; vp.classList.remove('drag');} };
vp.addEventListener('pointerup',up); vp.addEventListener('pointercancel',up);
function zoom(f,cx,cy){ const k=Math.max(.05,Math.min(4,view.k*f)); f=k/view.k;
  view.x=cx-(cx-view.x)*f; view.y=cy-(cy-view.y)*f; view.k=k; apply(); }
vp.addEventListener('wheel',e=>{ e.preventDefault(); zoom(Math.exp(-e.deltaY*.0015),e.clientX,e.clientY); },{passive:false});
render();
</script>
</body>
</html>
"""


def main() -> None:
    data = json.loads((HERE / "canvas.json").read_text(encoding="utf-8"))
    payload = json.dumps(data, ensure_ascii=False).replace("</", "<\\/")
    (HERE / "index.html").write_text(TEMPLATE.replace("__DATA__", payload), encoding="utf-8")
    print(f"index.html : {len(data['elements'])} éléments, {len(data['pages'])} pages")


if __name__ == "__main__":
    main()
