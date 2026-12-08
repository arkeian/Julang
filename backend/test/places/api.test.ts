import assert from "node:assert/strict";
import { test } from "node:test";
import { randomBytes } from "node:crypto";
import { Duplex } from "node:stream";
import { IncomingMessage, ServerResponse } from "node:http";
import type { Socket } from "node:net";
import type { Express } from "express";
import { createApp } from "../../src/app";
import { InMemoryAuthStore } from "../../src/auth/store";
import { loadConfig } from "../../src/config/env";
import { createStructuredLogger } from "../../src/core/logger";
import { loadLegacyCatalog, PlacesService } from "../../src/places/service";
import { placesRegistrar } from "../../src/places/routes";
import { encodePng } from "../../src/places/png";
import { signAccessToken } from "../../src/auth/jwt";
import { readFileSync } from "node:fs";

// Runs real Express/auth/body parsers through Node HTTP objects without opening a network port.
async function request(app:Express,method:string,path:string,body?:unknown,token?:string,extra:Record<string,string>={}) {
  const bytes=Buffer.isBuffer(body)?body:body===undefined?Buffer.alloc(0):Buffer.from(JSON.stringify(body));
  const chunks:Buffer[]=[];
  const socket=new Duplex({read(){},write(chunk,_encoding,done){chunks.push(Buffer.from(chunk));done();}}) as Socket;
  Object.defineProperty(socket,"remoteAddress",{value:"127.0.0.1"});
  const req=new IncomingMessage(socket);req.method=method;req.url=path;
  req.headers={host:"localhost",connection:"close","content-type":Buffer.isBuffer(body)?"image/png":"application/json","content-length":String(bytes.length),...(token?{authorization:"Bearer "+token}:{}),...extra};
  req.httpVersion="1.1";req.httpVersionMajor=1;req.httpVersionMinor=1;req.complete=true;
  const res=new ServerResponse(req);res.assignSocket(socket);
  const done=new Promise<void>((resolve,reject)=>{
    const timer=setTimeout(()=>reject(new Error("HTTP dispatch timed out: "+method+" "+path)),2000);
    res.on("finish",()=>{clearTimeout(timer);resolve();});res.on("error",err=>{clearTimeout(timer);reject(err);});
  });
  req.push(bytes);req.push(null);app(req,res);await done;
  const raw=Buffer.concat(chunks),at=raw.indexOf("\r\n\r\n"),data=raw.subarray(at+4);
  socket.destroy();
  return {status:res.statusCode,headers:res.getHeaders(),bytes:data,json:res.getHeader("content-type")?.toString().includes("json")?JSON.parse(data.toString()):null};
}
function fixture() {
  const ephemeralSecret=randomBytes(48).toString("base64");
  const config=loadConfig({
    NODE_ENV:"test",
    PORT:"0",
    JWT_SECRET:ephemeralSecret,
    JWT_ISSUER:"https://julang.test",
    JWT_AUDIENCE:"w05-test",
    CORS_ALLOWED_ORIGINS:"https://julang.test",
    RATE_LIMIT_MAX_IP:"1000",
    RATE_LIMIT_MAX_ACCOUNT:"1000",
  });
  const authStore=new InMemoryAuthStore(),service=new PlacesService(loadLegacyCatalog("../app/src/main/assets/culture_places.json"));
  const {app}=createApp({config,authStore,registrars:[placesRegistrar({config,authStore,service})],logger:createStructuredLogger(()=>{})});
  return {app,service,authStore,config};
}
async function register(app:Express,name:string) {
  const password="Aa9!"+randomBytes(16).toString("hex");
  const r=await request(app,"POST","/api/v1/auth/register",{username:name,email:name+"@example.test",password,displayName:name,acceptedTerms:true,remoteAiConsent:false});
  assert.equal(r.status,201);return r.json.data.tokens.accessToken as string;
}
test("W03 auth to reviews/photos: guest denied, ownership, duplicate writes, pagination, moderation, deletion",async()=>{
  const {app,service,authStore,config}=fixture(),base="/api/v1/places",place=base+"/borobudur";
  assert.equal((await request(app,"PUT",place+"/reviews/mine",{rating:5})).status,401);
  assert.equal((await request(app,"POST",place+"/photos",Buffer.from("bad"))).status,401);
  const a=await register(app,"fixture_a"),b=await register(app,"fixture_b");
  const write=()=>request(app,"PUT",place+"/reviews/mine",{rating:5,comment:"Ulasan uji"},a,{"idempotency-key":"review-a"});
  const first=await write();assert.equal(first.status,200);assert.deepEqual((await write()).json.data,first.json.data);
  const id=first.json.data.review.reviewId;
  const reviewSchema=JSON.parse(readFileSync("../contracts/runtime/v1/review-ref.schema.json","utf8"));
  assert.ok(reviewSchema.properties.moderationState.enum.includes(first.json.data.review.moderationState));
  for(const key of reviewSchema.required)assert.ok(Object.hasOwn(first.json.data.review,key));
  assert.equal((await request(app,"DELETE",place+"/reviews/"+id,undefined,b,{"idempotency-key":"wrong-owner"})).status,403);
  assert.equal((await request(app,"PUT",place+"/reviews/mine",{rating:1,comment:"Ubah"},a,{"idempotency-key":"review-a"})).status,409);
  assert.equal((await request(app,"PUT",place+"/reviews/mine",{rating:0},a,{"idempotency-key":"invalid"})).status,400);
  assert.equal((await request(app,"PUT",base+"/missing_place/reviews/mine",{rating:5},a,{"idempotency-key":"missing"})).status,404);
  const list=await request(app,"GET",base+"?limit=2");assert.equal(list.json.data.places.length,2);
  const second=await request(app,"GET",base+"?limit=2&cursor="+list.json.meta.nextCursor);assert.equal(second.json.data.places.length,2);
  assert.equal((await request(app,"GET",place+"/reviews?cursor="+list.json.meta.nextCursor)).status,400);
  assert.equal((await request(app,"GET",place+"/reviews?limit=51")).status,400);
  assert.equal((await request(app,"GET",base+"/moderation",undefined,a)).status,403);
  assert.equal((await request(app,"POST",base+"/reports/review/"+id,{reason:"spam"},b,{"idempotency-key":"report"})).status,202);
  const png=encodePng(4,4,Buffer.alloc(64,200));
  const photo=await request(app,"POST",place+"/photos",png,a,{"idempotency-key":"upload","x-photo-description":encodeURIComponent("Foto uji café"),"x-photo-license":"CC0-1.0"});
  assert.equal(photo.status,201);const mediaId=photo.json.data.photo.mediaId;
  assert.equal(photo.json.data.photo.altDescription,"Foto uji café");
  assert.equal(photo.json.data.photo.attributionName,"fixture_a");
  const mediaSchema=JSON.parse(readFileSync("../contracts/runtime/v1/media-ref.schema.json","utf8"));
  for(const key of mediaSchema.required)assert.ok(Object.hasOwn(photo.json.data.photo,key));
  assert.ok(mediaSchema.properties.moderationState.enum.includes(photo.json.data.photo.moderationState));
  assert.equal((await request(app,"GET",base+"/media/"+mediaId+"/thumbnail",undefined,b)).status,404);
  assert.equal((await request(app,"GET",base+"/media/"+mediaId+"/thumbnail",undefined,a)).status,200);
  assert.equal((await request(app,"POST",place+"/photos",Buffer.from("corrupt"),a,{"idempotency-key":"corrupt","x-photo-description":"Uji","x-photo-license":"CC0-1.0"})).status,400);
  await register(app,"fixture_mod");
  const moderator=(await authStore.findActiveUserByEmail("fixture_mod@example.test"))!;
  moderator.role="MODERATOR";
  const modToken=signAccessToken(config,{userId:moderator.userId,role:"MODERATOR",sessionId:"sess_fixture_mod"}).token;
  const queue=await request(app,"GET",base+"/moderation",undefined,modToken);
  assert.equal(queue.status,200);assert.ok(queue.json.data.items.some((x:any)=>x.mediaId===mediaId));
  assert.equal((await request(app,"GET",base+"/media/"+mediaId+"/image",undefined,modToken)).status,200);
  assert.equal((await request(app,"PATCH",base+"/moderation/photo/"+mediaId,{status:"ACTIVE"},modToken,{"idempotency-key":"approve"})).status,200);
  assert.equal((await request(app,"GET",place+"/photos")).json.data.photos.length,1);
  assert.equal((await request(app,"DELETE",base+"/media/"+mediaId,undefined,b,{"idempotency-key":"delete-wrong"})).status,403);
  assert.equal((await request(app,"DELETE",base+"/media/"+mediaId,undefined,a,{"idempotency-key":"delete"})).status,200);
  assert.equal((await request(app,"DELETE",place+"/reviews/"+id,undefined,a,{"idempotency-key":"delete-review"})).status,200);
  assert.deepEqual((await request(app,"GET",place+"/reviews")).json.data.aggregate,{reviewCount:0,averageRating:null});
});

test("keyset pages retain all hyphen/underscore IDs",async()=>{
  const f=fixture(),ids=["a_foo","a_z","a-z","a0","aa"];
  const example=f.service.place("borobudur"),service=new PlacesService(ids.map(id=>({...example,placeId:id,sourceProviderId:id})));
  const {app}=createApp({config:f.config,authStore:f.authStore,registrars:[placesRegistrar({config:f.config,authStore:f.authStore,service})],logger:createStructuredLogger(()=>{})});
  const seen:string[]=[];let cursor="";
  do{const response=await request(app,"GET","/api/v1/places?limit=1"+(cursor?"&cursor="+cursor:""));assert.equal(response.status,200);seen.push(...response.json.data.places.map((p:any)=>p.placeId));cursor=response.json.meta.nextCursor;}while(cursor);
  assert.deepEqual([...seen].sort(),[...ids].sort());
});

test("review keyset cursor continues after deleting the preceding row",async()=>{
  const {app,service}=fixture(),path="/api/v1/places/borobudur/reviews";
  for(let i=0;i<3;i++){const token=await register(app,"cursor_user_"+i);assert.equal((await request(app,"PUT",path+"/mine",{rating:i+1},token,{"idempotency-key":"write"})).status,200);}
  const first=await request(app,"GET",path+"?limit=1"),r=first.json.data.reviews[0];
  service.deleteReview("borobudur",r.authorUserId,r.reviewId,"delete-first");
  let cursor=first.json.meta.nextCursor;const rest:string[]=[];
  while(cursor){const page=await request(app,"GET",path+"?limit=1&cursor="+cursor);rest.push(...page.json.data.reviews.map((x:any)=>x.reviewId));cursor=page.json.meta.nextCursor;}
  assert.equal(rest.length,2);assert.equal(new Set(rest).size,2);assert.ok(!rest.includes(r.reviewId));
});
