export function attachDock(dock,initial,onSelect){
 const source=dock.parentElement.querySelector(':scope > .workspace');
 const tabsEl=dock.querySelector('.tabs'),tabs=[...tabsEl.querySelectorAll('.tab')],lens=dock.querySelector('.lens'),lensClone=dock.querySelector('.lens-clone');
 const clamp=(v,min,max)=>Math.min(max,Math.max(min,v));
 const reduceMotion=matchMedia('(prefers-reduced-motion:reduce)').matches;
 const html=dock,$=selector=>dock.querySelector(selector);
 const abort=new AbortController(), listen=(target,event,fn,options={})=>target.addEventListener(event,fn,{...options,signal:abort.signal});
 const opt={mag:1.18,stretch:true,press:true};
 let G={},cur=initial,dragging=false,down=null,dragOff=0,raf=0,lastT=0;
 const S={x:0,vx:0,p:0,vp:0,tx:0,tp:0};
 function measure(){
  const area=tabsEl.getBoundingClientRect(),content=source.getBoundingClientRect();
  G.tabW=area.width/tabs.length;G.innerH=area.height;G.first=G.tabW/2;G.last=G.tabW*(tabs.length-.5);G.scale=1;
  G.offX=area.left-content.left;G.offY=area.top-content.top;lensClone.style.width=content.width+'px';
 }
const INACTIVE=[190,190,202], ACTIVE=[184,158,255];
const mix = a => INACTIVE.map((v,i)=>Math.round(v+(ACTIVE[i]-v)*a)).join(',');

function render(){
  const sp = (opt.stretch && !reduceMotion) ? Math.min(Math.abs(S.vx)/3000, .17) : 0;
  const k = opt.press ? S.p : S.p*.25;
  const w = G.tabW*(1+.14*k)*(1+sp)-2, h = G.innerH*(1+.18*k)*(1-sp*.5);
  const cx = S.x, cy = G.innerH/2;
  lens.style.width = w+'px'; lens.style.height = h+'px';
  lens.style.transform = `translate3d(${cx-w/2}px,${cy-h/2}px,0)`;
  const mag = opt.mag + (opt.mag>1 ? .16*S.p : 0);
  lensClone.style.transform = `translate(${w/2}px,${h/2}px) scale(${mag}) translate(${-(G.offX+cx)}px,${-(G.offY+cy)}px)`;
  tabs.forEach((t,i)=>{
    const a = clamp(1 - Math.abs(S.x-(G.first+i*G.tabW))/G.tabW, 0, 1);
    t.style.setProperty('--a', a.toFixed(3));
    t.style.color = `rgb(${mix(a)})`;
  });
}
function step(now){
  const dt = Math.min((now-lastT)/1000, 1/30); lastT = now;
  // 스프링 (underdamped → 살짝 출렁이는 iOS 느낌)
  const kx = dragging ? 900 : 460, cx = reduceMotion ? 2*Math.sqrt(kx) : (dragging ? 52 : 28);
  const kp = 720,                  cp = reduceMotion ? 2*Math.sqrt(kp) : 32;
  const sub = Math.max(1, Math.ceil(dt/(1/240))), h = dt/sub;
  for(let i=0;i<sub;i++){
    S.vx += (-kx*(S.x-S.tx) - cx*S.vx)*h;  S.x += S.vx*h;
    S.vp += (-kp*(S.p-S.tp) - cp*S.vp)*h;  S.p += S.vp*h;
  }
  render();
  const rest = Math.abs(S.x-S.tx)<.04 && Math.abs(S.vx)<.4 && Math.abs(S.p-S.tp)<.002 && Math.abs(S.vp)<.02;
  if(rest){ S.x=S.tx; S.vx=0; S.p=S.tp; S.vp=0; render(); raf=0; return; }
  raf = requestAnimationFrame(step);
}
function kick(){ if(!raf){ lastT = performance.now(); raf = requestAnimationFrame(step); } }


 // Mirror nodes without mounting a second React tree. Only changed subtrees are copied.
 const mirrors=new WeakMap();
 function copyField(src,copy){
  if(src instanceof HTMLInputElement){copy.value=['password','file'].includes(src.type)?'':src.value;copy.checked=src.checked}
  if(src instanceof HTMLSelectElement||src instanceof HTMLTextAreaElement)copy.value=src.value;
 }
 function copyTree(src){
  // The lens is visual only. Copying a GIS iframe starts a second SDK
  // instance with the same iframe identifier and steals its messages.
  if(src.nodeType===1 && (src.hasAttribute('data-no-lens') || ['IFRAME','SCRIPT','OBJECT','EMBED'].includes(src.tagName))){
   const placeholder=document.createComment('embedded content excluded from lens');
   mirrors.set(src,placeholder);
   return placeholder;
  }
  const copy=src.cloneNode(false);mirrors.set(src,copy);
  if(copy.nodeType===1){for(const attr of ['id','name','for','autofocus','form'])copy.removeAttribute(attr);if(copy.tagName==='DIALOG')copy.removeAttribute('open')}
  for(const child of src.childNodes)copy.append(copyTree(child));copyField(src,copy);return copy;
 }
 lensClone.replaceChildren(copyTree(source));
 const observer=new MutationObserver(records=>{
  for(const m of records){
   const node=mirrors.get(m.target);if(!node||node.nodeType===8)continue;
   if(m.type==='characterData'){node.data=m.target.data;continue}
   if(m.type==='attributes'){const key=m.attributeName;if(!['id','name','for','form','autofocus','open'].includes(key)){
    const value=m.target.getAttribute(key);if(value===null)node.removeAttribute(key);else node.setAttribute(key,value)
   }copyField(m.target,node);continue}
   for(const old of m.removedNodes)mirrors.get(old)?.remove();
   const after=mirrors.get(m.nextSibling);
   for(const child of m.addedNodes)node.insertBefore(copyTree(child),after?.parentNode===node?after:null);
  }
  measure();render();
 });observer.observe(source,{subtree:true,attributes:true,childList:true,characterData:true});
 listen(source,'input',e=>{const dup=mirrors.get(e.target);if(dup)copyField(e.target,dup)});
 listen(window,'scroll',e=>{const dup=mirrors.get(e.target);if(dup){dup.scrollTop=e.target.scrollTop;dup.scrollLeft=e.target.scrollLeft}measure();render()},{capture:true,passive:true});
 function select(i,{focus=false}={}){cur=i;S.tx=G.first+i*G.tabW;kick();onSelect(i);if(focus)tabs[i].focus({preventScroll:true})}
const localX = e => (e.clientX - tabsEl.getBoundingClientRect().left) / G.scale;
listen(tabsEl,'pointerdown', e => {
  if(e.button > 0) return;
  const lx = localX(e);
  down = {id:e.pointerId, sx:lx, moved:false};
  try{ tabsEl.setPointerCapture(e.pointerId); }catch(_){}
  if(Math.abs(lx - S.x) < G.tabW*.55){            // 렌즈를 눌렀다 → 드래그 모드
    dragging = true; dragOff = S.x - lx; S.tp = 1;
  }
  kick();
});
listen(tabsEl,'pointermove', e => {
  if(!down || e.pointerId !== down.id) return;
  const lx = localX(e);
  if(Math.abs(lx-down.sx) > 3) down.moved = true;
  if(dragging){ S.tx = clamp(lx + dragOff, G.first, G.last); kick(); }
});
function release(e, cancel){
  if(!down || e.pointerId !== down.id) return;
  const lx = localX(e);
  let idx;
  if(dragging && down.moved) idx = clamp(Math.round((S.tx-G.first)/G.tabW), 0, tabs.length-1);
  else idx = clamp(Math.floor(lx/G.tabW), 0, tabs.length-1);
  if(cancel) idx = cur;
  const wasDrag = dragging;
  down = null; dragging = false; S.tp = 0;
  try{ tabsEl.releasePointerCapture(e.pointerId); }catch(_){}
  if(wasDrag && idx===cur){ S.tx = G.first + cur*G.tabW; kick(); return; }   // 제자리로 스냅
  select(idx);
}
listen(tabsEl,'pointerup',     e => release(e,false));
listen(tabsEl,'pointercancel', e => release(e,true));
listen(tabsEl,'lostpointercapture', () => { if(down){ down=null; dragging=false; S.tp=0; S.tx=G.first+cur*G.tabW; kick(); } });
listen(tabsEl,'click', e => {        // 키보드(Enter/Space)·보조기기용
  if(e.detail !== 0) return;
  const b = e.target.closest('.tab'); if(b) select(+b.dataset.i);
});
listen(tabsEl,'keydown', e => {
  const k = {ArrowRight:1, ArrowLeft:-1}[e.key];
  if(k){ e.preventDefault(); select(clamp(cur+k,0,tabs.length-1), {focus:true}); }
  else if(e.key==='Home'){ e.preventDefault(); select(0,{focus:true}); }
  else if(e.key==='End'){ e.preventDefault(); select(4,{focus:true}); }
});
listen(tabsEl,'contextmenu', e => e.preventDefault());

const ua = navigator.userAgent;
const isChromium = /Chrome\/|Chromium\//.test(ua) && !/CriOS|FxiOS|EdgiOS/.test(ua);
function buildRefraction(){
  if(!isChromium) return;
  const w = dock.offsetWidth, h = dock.offsetHeight; if(!w || !h) return;
  const c = document.createElement('canvas'); c.width=w; c.height=h;
  const g = c.getContext('2d'), img = g.createImageData(w,h), d = img.data;
  const r = h/2, bezel = Math.min(24, r*.78);
  for(let y=0;y<h;y++) for(let x=0;x<w;x++){
    const px=x+.5, py=y+.5, nx=clamp(px,r,w-r), dx=px-nx, dy=py-r, dist=Math.hypot(dx,dy), inside=r-dist;
    let R=128, Gc=128;
    if(inside < bezel && dist > 0){
      const t = 1 - Math.max(inside,0)/bezel, m = 1 - Math.sqrt(1 - t*t);     // 볼록 렌즈 프로파일
      R  = 128 - (dx/dist)*m*127;  Gc = 128 - (dy/dist)*m*127;                 // 중심 방향으로 샘플링
    }
    const i=(y*w+x)*4; d[i]=R; d[i+1]=Gc; d[i+2]=128; d[i+3]=255;
  }
  g.putImageData(img,0,0);
  const scale = Math.round(opt.mag>1 ? (opt.mag-1)*240 : 0);
  $('#svgdefs').innerHTML = `<filter id="lg-refract" x="0" y="0" width="${w}" height="${h}" filterUnits="userSpaceOnUse" color-interpolation-filters="sRGB">
    <feImage href="${c.toDataURL()}" x="0" y="0" width="${w}" height="${h}" preserveAspectRatio="none" result="map"/>
    <feDisplacementMap in="SourceGraphic" in2="map" scale="${scale}" xChannelSelector="R" yChannelSelector="G"/></filter>`;
  html.classList.add('refract');
}
 measure();S.x=S.tx=G.first+cur*G.tabW;render();
 const resize=new ResizeObserver(()=>{measure();S.tx=G.first+cur*G.tabW;if(!raf)S.x=S.tx;render();if(dock.offsetWidth!==mapWidth){buildRefraction();mapWidth=dock.offsetWidth}});
 let mapWidth=0;resize.observe(dock);resize.observe(source);
 return {configure(prefs){dock.style.setProperty('--blur',prefs.blur+'px');dock.style.setProperty('--tint',String(prefs.tint/100));opt.stretch=prefs.stretch;opt.press=prefs.press;opt.mag=prefs.mag/100;buildRefraction();render()},setTab(i){cur=i;S.tx=G.first+i*G.tabW;kick()},destroy(){abort.abort();resize.disconnect();observer.disconnect();cancelAnimationFrame(raf);lensClone.replaceChildren()}};
}
