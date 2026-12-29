(()=>{
if(window.__pad)return;window.__pad=1;
// id, nhãn Xbox, nhãn PS, phím, bit/trigger, vị trí, kiểu
const C=[
['A','A','✕','Space',4096,'right:72px;bottom:22px;border-color:#5fd38a'],
['B','B','○','KeyQ',8192,'right:18px;bottom:74px;border-color:#ff6b6b'],
['X','X','□','KeyE',16384,'right:126px;bottom:74px;border-color:#5aa9ff'],
['Y','Y','△','KeyR',32768,'right:72px;bottom:126px;border-color:#ffd04d'],
['LT','LT','L2','ControlLeft','lt','left:14px;top:44px','vw'],
['LB','LB','L1','ShiftLeft',256,'left:84px;top:44px','vw'],
['RT','RT','R2','KeyG','rt','right:14px;top:44px','vw'],
['RB','RB','R1','KeyF',512,'right:84px;top:44px','vw'],
['BK','⧉','Share','Tab',32,'left:calc(50% - 68px);bottom:12px','vw'],
['ST','☰','Opt','Escape',16,'left:calc(50% + 6px);bottom:12px','vw'],
['U','▲','▲','Digit1',1,'left:208px;bottom:94px','vd'],
['D','▼','▼','Digit2',2,'left:208px;bottom:14px','vd'],
['L','◀','◀','Digit3',4,'left:168px;bottom:54px','vd'],
['R','▶','▶','Digit4',8,'left:248px;bottom:54px','vd'],
['L3','L3','L3','KeyC',64,'left:140px;bottom:150px','vd'],
['R3','R3','R3','KeyV',128,'right:312px;bottom:130px','vd']];
const MODES=['off','keys','x','p'];
let mode='off';try{mode=localStorage.padMode||'off'}catch{}
const st={b:0,lx:0,ly:0,rx:0,ry:0,lt:0,rt:0},held=new Set();
function key(code,down){
  if(down===held.has(code))return;
  down?held.add(code):held.delete(code);
  const k=code.startsWith('Key')?code[3].toLowerCase():code.startsWith('Digit')?code[5]:code==='Space'?' ':code.replace(/^(Shift|Control)Left$/,'$1');
  document.getElementById('stage')?.dispatchEvent(new KeyboardEvent(down?'keydown':'keyup',
    {code,key:k,cancelable:true,shiftKey:held.has('ShiftLeft'),ctrlKey:held.has('ControlLeft')}));
}
const tx=()=>{if(mode==='x'||mode==='p')window.TailPad?.send([mode,st.b,st.lx,st.ly,st.rx,st.ry,st.lt,st.rt].join())};
function press(c,down){
  if(mode==='keys')return key(c[3],down);
  const v=c[4];
  if(typeof v==='string')st[v]=down?1:0;else st.b=down?st.b|v:st.b&~v;
  tx();
}
function releaseAll(){[...held].forEach(c=>key(c,false));for(const k in st)st[k]=0;tx()}
function el(cls,style,parent){const e=document.createElement('div');e.className=cls;e.style.cssText=style;parent.append(e);return e}
const css=document.head.appendChild(document.createElement('style'));
css.textContent=`
#vp{position:fixed;inset:0;pointer-events:none;z-index:2147483000;font:700 13px system-ui;user-select:none}
.vb,.vs{position:absolute;box-sizing:border-box;pointer-events:auto;touch-action:none;border:2px solid #ffffff55;border-radius:50%;background:#0f1a2e80;color:#fff}
.vb{width:54px;height:54px;display:flex;align-items:center;justify-content:center}
.vw{width:62px;height:38px;border-radius:14px}.vd{width:40px;height:40px;border-radius:12px}
.vb.on,.vs.on{background:#ffb020aa}
.vk{position:absolute;left:calc(50% - 25px);top:calc(50% - 25px);width:50px;height:50px;border-radius:50%;background:#ffffffaa;pointer-events:none}`;
const root=el('','',document.body);root.id='vp';
const pad=el('','',root);
function hold(e,move,end){
  e.onpointerdown=v=>{v.preventDefault();v.stopPropagation();e.setPointerCapture(v.pointerId);e.classList.add('on');move(v)};
  e.onpointermove=v=>{if(e.hasPointerCapture(v.pointerId))move(v)};
  e.onpointerup=e.onpointercancel=e.onlostpointercapture=()=>{e.classList.remove('on');end()};
}
function stick(style,side,codes){
  const base=el('vs',style,pad),knob=el('vk','',base);
  const set=(x,y)=>{
    knob.style.transform=`translate(${x*36}px,${y*36}px)`;
    if(mode==='keys')[y<-.35,y>.35,x<-.35,x>.35].forEach((d,i)=>key(codes[i],d));
    else{st[side+'x']=+x.toFixed(2);st[side+'y']=+(-y).toFixed(2);tx()}
  };
  hold(base,v=>{const r=base.getBoundingClientRect(),h=r.width/2;let x=(v.clientX-r.left-h)/h,y=(v.clientY-r.top-h)/h;
    const m=Math.hypot(x,y);if(m>1){x/=m;y/=m}set(x,y)},()=>set(0,0));
}
stick('left:24px;bottom:24px;width:136px;height:136px','l',['KeyW','KeyS','KeyA','KeyD']);
stick('right:200px;bottom:18px;width:112px;height:112px','r',['ArrowUp','ArrowDown','ArrowLeft','ArrowRight']);
const btns=C.map(c=>{const e=el('vb '+(c[6]||''),c[5],pad);hold(e,()=>press(c,true),()=>press(c,false));return e});
const tog=el('vb','right:6px;top:36%;width:46px;height:46px;opacity:.8',root);
function render(){
  pad.hidden=mode==='off';
  btns.forEach((e,i)=>e.textContent=C[i][mode==='p'?2:1]);
  tog.textContent={off:'🎮',keys:'⌨',x:'XB',p:'PS'}[mode];
}
tog.onpointerdown=v=>{v.preventDefault();v.stopPropagation();releaseAll();
  mode=MODES[(MODES.indexOf(mode)+1)%4];try{localStorage.padMode=mode}catch{}render();tx()};
setInterval(()=>{if(!document.hidden)tx()},100);
document.addEventListener('visibilitychange',()=>{if(document.hidden)releaseAll()});
render();
})();
