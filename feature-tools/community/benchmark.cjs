// Synthetic single-process query bound probe. Not an HTTP/device benchmark.
const {performance}=require('node:perf_hooks');
const {CommunityStore}=require('../../backend/dist/src/community/store.js');
let now=Date.now();const s=new CommunityStore(':memory:',undefined,()=>now+=60001);
const body='Teks sintetik untuk uji batas pencarian. '.repeat(95);
try {
 const start=performance.now();for(let n=0;n<5000;n++){
  const a={userId:'u_fixture_'+Math.floor(n/500),role:'MEMBER'};if(n%500===0)s.acknowledge(a,'community-v1');
  s.create(a,'op_bench_'+n,{title:'Diskusi sintetik '+n,body,kind:'DISCUSSION',community:'topic_test',visibility:'PUBLIC',placeIds:[]});
 }
 const buildMs=performance.now()-start,a={userId:'u_fixture_0',role:'MEMBER'};let capacityRefused=false;
 try{s.create(a,'op_overflow',{title:'Lebih kapasitas',body:'Sintetis',kind:'QUESTION',community:'topic_test',visibility:'PUBLIC',placeIds:[]});}catch(e){capacityRefused=e.statusCode===503;}
 const times=[];for(let n=0;n<20;n++){const at=performance.now();s.list(a,{q:'zzzz_no_match'});times.push(performance.now()-at);}times.sort((a,b)=>a-b);
 console.log(JSON.stringify({node:process.version,records:s.counts().threads,bodyLength:body.length,buildMs,queryMedianMs:times[10],queryP95Ms:times[18],capacityRefused,scope:'in-memory synchronous domain only; 5000 record pilot cap; no HTTP, disk load or Android claims'},null,2));
 if(!capacityRefused)process.exitCode=1;
}finally{s.close();}
