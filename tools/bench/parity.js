// compares every value of two engines on the same recordings: real ones (WAV=folder), otherwise made-up ones (N=120)
const L=require('./lib'),{isMainThread,parentPort}=require('worker_threads'),engs=process.env.ENG.split(',');
if(!isMainThread){const TG=engs.map(L.load);parentPort.on('message',async([i,j])=>{let x,sr;
 if(j.p){const w=L.wav(j.p);sr=w.sr;x=w.x.slice(Math.round(j.a*sr),j.b?Math.min(w.x.length,Math.round(j.b*sr)):w.x.length)}else({x,sr}=L.sim(j.o));
 const[a,b]=await Promise.all(TG.slice(0,2).map(T=>T.measure(x,sr,j).catch(e=>({err:e.message}))));
 const bad=a.err||b.err?(a.err===b.err?[]:[(a.err||'ok')+'/'+(b.err||'ok')]):L.NAMES.filter(n=>typeof a[n]==='number'&&typeof b[n]==='number'?!(Math.abs(a[n]-b[n])<=1e-6*Math.max(1,Math.abs(a[n]))):(a[n]==null?null:a[n])!==(b[n]==null?null:b[n])).map(n=>n+' '+a[n]+'/'+b[n]);
 parentPort.postMessage([i,bad])})}
else{const jobs=[];
 if(process.env.WAV)for(const f of L.files())for(const[a,b,bph,clear]of[[0,0,f.bph],[0,20,f.bph],[20,40,f.bph],[0,0,'auto',1],[3,14,f.bph],[5,22.3,'auto']])jobs.push({n:f.id+' '+a+'-'+b,p:f.p,a,b,bph,la:f.la,clear});
 else for(let i=0;i<(+process.env.N||120);i++){const r=L.R(7000+i),la=[36,38,44,49,50,52][Math.floor(r.u()*6)],bph=la<40?[21600,25200,28800][i%3]:[14400,18000,19800,21600,25200,28800,36000][Math.floor(r.u()*7)];
  jobs.push({n:'made-up '+i,bph:i%3?bph:'auto',la,clear:i%5===0,o:{seed:100+i,bph,la,rate:r.r(-60,60),amp:r.r(190,330),be:r.r(-3,3),dur:[17,20,40,60][i%4],noise:[.01,.05,.12,.3,.6,1.2][Math.floor(r.u()*6)],wander:i%4===1?2:0,knocks:i%6===2?10:0,bumps:i%7===3?50:0,loud:i%5===1}})}
 L.pool(__filename,jobs).then(o=>{o.forEach((b,i)=>b.length&&console.log(jobs[i].n,b.join(' | ')));const k=o.filter(b=>b.length).length;console.log(jobs.length,'recordings,',k,'different');process.exit(k?1:0)})}
