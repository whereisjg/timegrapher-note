const fs=require('fs');
// engine benchmark: ENG=old.html,new.html node synth.js  (made-up watches with a known answer; SET=clean20,noisy N=20 SEED=1)
//                   WAV=folder ENG=old.html,new.html node speed.js  (real recordings played a known amount faster)
const U=(process.env.WAV||'.')+'/';
exports.load=p=>{const h=fs.readFileSync(p,'utf8');const a=h.indexOf('const TG = (() => {'),b=h.indexOf('})();',a)+5;
 return new Function('TX',h.slice(a,b)+';return TG;')((s,...v)=>s.raw.join('#'))};
exports.wav=p=>{const b=fs.readFileSync(p);let o=12,sr,ch,d;while(o<b.length){const id=b.toString('ascii',o,o+4),n=b.readUInt32LE(o+4);if(id=='fmt '){ch=b.readUInt16LE(o+10);sr=b.readUInt32LE(o+12)}if(id=='data'){d=b.subarray(o+8,o+8+n);break}o+=8+n+(n&1)}
 const N=Math.floor(d.length/2/ch),x=new Float32Array(N);for(let i=0;i<N;i++)x[i]=d.readInt16LE(i*2*ch)/32768;return{x,sr}};
exports.files=()=>fs.readdirSync(U).filter(f=>/\.wav$/i.test(f)).sort((a,b)=>a.slice(9)<b.slice(9)?-1:1).map(f=>{const n=f.replace(/^.*?watchnote_/,'');
 const m=/Panerai/.test(n)?['PAM914',21600,52]:/Seamaster/.test(n)?['Seamaster',25200,38]:/Citizen/.test(n)?['Citizen',21600,52]:/Speedmaster/.test(n)?['Speedmaster',21600,38]:/-40\.wav/.test(n)?['Stowa',28800,50]:['Tudor',28800,52];
 return{p:U+f,id:m[0]+' '+n.slice(4,13),bph:m[1],la:m[2]}});
// rng
const R=exports.R=seed=>{let s=(seed*2654435761)>>>0||1;const u=()=>{s^=s<<13;s>>>=0;s^=s>>>17;s^=s<<5;s>>>=0;return s/4294967296};for(let i=0;i<10;i++)u();return{u,g:()=>Math.sqrt(-2*Math.log(u()+1e-300))*Math.cos(2*Math.PI*u()),r:(a,b)=>a+(b-a)*u()}};
// resample: y(t)=x(t*(1+d)) => the watch runs d*86400 s/d faster. windowed sinc 32 taps
const H=16,Q=2048,TB=(()=>{const a=[];for(let q=0;q<=Q;q++){const f=q/Q,w=new Float64Array(2*H);for(let j=-H+1;j<=H;j++){const z=f-j;w[j+H-1]=(Math.abs(z)<1e-9?1:Math.sin(Math.PI*z)/(Math.PI*z))*(0.5+0.5*Math.cos(Math.PI*z/(H+1)))}a.push(w)}return a})();
exports.speed=(x,d)=>{const N=Math.floor((x.length-40)/(1+d)),y=new Float32Array(N);for(let i=0;i<N;i++){const p=i*(1+d)+H,k=Math.floor(p),w=TB[Math.round((p-k)*Q)];let s=0;for(let j=0;j<2*H;j++)s+=(x[k+j-H+1]||0)*w[j];y[i]=s}return y};
// independent watch simulator. everything random but known
exports.sim=o=>{const r=R(o.seed),sr=48000,dur=o.dur||60,T=3600/o.bph,P=T/(1+o.rate/86400),x=new Float32Array(Math.round(dur*sr));
 const dt=2*T/Math.PI*Math.asin(o.la/(2*o.amp));
 const voice=(n,lo,hi,t0,t1)=>Array.from({length:n},()=>({f:r.r(lo,hi),a:r.r(.4,1),ph:r.r(0,6.28),d:r.r(t0,t1)}));
 const mk=()=>({u:voice(3,3500,11000,.0002,.0007),i:voice(3,3000,9000,.0002,.0008),d:voice(4,2500,10000,.0004,.0016)});
 const A=mk(),B=o.sameVoice?A:{u:A.u.map(v=>({...v,a:v.a*r.r(.6,1.4)})),i:A.i.map(v=>({...v,a:v.a*r.r(.6,1.4)})),d:A.d.map(v=>({...v,a:v.a*r.r(.6,1.4)}))};
 const gU=o.gU||.15,gI=o.gI||.35,iA=o.loud?r.r(.2,1.3):gI,iB=o.loud?r.r(.2,1.3):gI,skew=r.r(.7,1.3);
 // Co-Axial (lift angle 40 or less): unlock, loud impulse, loud lock; the direct and the lever beat differ in timing and loudness
 const cx=o.la<=40&&!o.lever,cs=cx&&(()=>{const e=r.r(0,.13),s=r.u()<.5?1:-1,k=(u,l)=>({u:r.r(.1,.35),i:r.r(1,1.5),d:r.r(.5,1),f:r.r(u,l)}),a=k(.61,.70),b=k(.47,.57);a.l=1-s*e/2;b.l=1+s*e/2;return r.u()<.5?[a,b]:[b,a]})();
 const put=(t,V,g)=>{const i0=Math.ceil(t*sr);for(const v of V){const n=Math.min(v.d*7*sr,x.length-i0);for(let k=0;k<n;k++){const i=i0+k;if(i<0)continue;const s=i/sr-t;x[i]+=g*v.a*Math.min(1,s/.00008)*Math.exp(-s/v.d)*Math.sin(2*Math.PI*v.f*s+v.ph)}}};
 let tb=r.r(.01,.2),w=0;const ts=[],ns=[];const teeth=o.teeth||20,ph=r.r(0,6.28);
 for(let n=0;;n++){if(n){if(o.wander)w+=-w*P/10+o.wander*Math.sqrt(2*P/10)*r.g();tb+=P*(1-w/86400)}
  const t=tb+(n&1?(o.be||0)/1000:0)+(o.jit||.00004)*r.g()+(o.ecc||0)*Math.sin(Math.PI*n/teeth+ph);if(t+.05>dur)break;
  ts.push(t-(n&1?(o.be||0)/1000:0));ns.push(n);
  if(o.drop&&r.u()<o.drop)continue;
  const g=(n&1?skew:1)*Math.exp((o.gj==null?.15:o.gj)*r.g()),V=n&1?B:A;
  if(cx){const c=cs[n&1],l=dt*c.l;put(t-dt,V.u,c.u*g*Math.exp(.2*r.g()));put(t-dt+c.f*l,V.i,c.i*1.3*g*Math.exp(.1*r.g()));put(t-dt+l,V.d,c.d*g*Math.exp(.1*r.g()));continue}
  put(t-dt,V.u,gU*g*Math.exp(.2*r.g()));put(t-dt*r.r(.52,.56),V.i,(n&1?iB:iA)*g*Math.exp(.2*r.g()));put(t,V.d,g)}
 // noise: level = rms in dB relative to the drop peak(~1..2): white + pink + hum
 const nl=o.noise==null?.01:o.noise;let b0=0,b1=0,b2=0;for(let i=0;i<x.length;i++){const q=r.g();b0=.99765*b0+q*.099046;b1=.963*b1+q*.2965164;b2=.57*b2+q*1.0526913;x[i]+=nl*(.6*r.g()+.5*(b0+b1+b2+q*.1848))+.05*Math.sin(2*Math.PI*60*i/sr)}
 for(let k=0;k<(o.knocks||0);k++){const i0=Math.floor(r.u()*x.length),a=r.r(2,12),d=r.r(.002,.03)*sr;for(let j=0;j<d*6&&i0+j<x.length;j++)x[i0+j]+=a*Math.exp(-j/d)*r.g()}
 // small bumps comparable to the tick itself: typing on a table, clothes
 for(let k=0;k<(o.bumps||0);k++){const i0=Math.floor(r.u()*x.length),a=r.r(.3,1.5),d=r.r(.001,.006)*sr;for(let j=0;j<d*6&&i0+j<x.length;j++)x[i0+j]+=a*Math.exp(-j/d)*r.g()}
 let m=0;for(const v of x)m=Math.max(m,Math.abs(v));const s=(o.gain||.3)/Math.min(m,6);for(let i=0;i<x.length;i++)x[i]=Math.max(-1,Math.min(1,x[i]*s));
 // what the watch really did over this recording (least squares through the true beat times)
 const N=ts.length,mt=ts.reduce((a,b)=>a+b)/N,mn=(N-1)/2;let sxy=0,sxx=0;for(let i=0;i<N;i++){sxy+=(ns[i]-mn)*(ts[i]-mt);sxx+=(ns[i]-mn)**2}
 return{x,sr,truth:(T/(sxy/sxx)-1)*86400}};
exports.stat=a=>{a=a.filter(Number.isFinite);const n=a.length,s=a.map(Math.abs).sort((x,y)=>x-y);return{n,bias:a.reduce((x,y)=>x+y,0)/n,rms:Math.sqrt(a.reduce((x,y)=>x+y*y,0)/n),med:s[n>>1],p90:s[Math.floor(.9*n)],max:s[n-1]}};
exports.pool=async(file,jobs)=>{const{Worker}=require('worker_threads');const out=[];let i=0;await Promise.all([0,1,2,3].map(()=>new Promise((ok,no)=>{const w=new Worker(file);const nx=()=>{if(i<jobs.length)w.postMessage([i,jobs[i++]]);else{w.terminate();ok()}};w.on('message',([k,v])=>{out[k]=v;nx()});w.on('error',no);nx()})));return out};
