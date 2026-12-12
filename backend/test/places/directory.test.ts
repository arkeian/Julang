import assert from "node:assert/strict";
import { test } from "node:test";
import { mkdtempSync, rmSync, mkdirSync, writeFileSync, renameSync, readFileSync } from "node:fs";
import { deflateSync } from "node:zlib";
import { randomBytes } from "node:crypto";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { loadLegacyCatalog, PlacesService } from "../../src/places/service";
import { encodePng, sanitizePng, crc32 } from "../../src/places/png";

const catalog = () => loadLegacyCatalog("../app/src/main/assets/culture_places.json");
test("canonical catalog has 32 unique IDs, preserves the original 16, and excludes unsupported facts", () => {
  const rows = catalog();
  assert.equal(rows.length, 32);
  assert.equal(new Set(rows.map(p => p.placeId)).size, 32);
  assert.deepEqual(rows.slice(0, 16).map(p => p.placeId), [
    "borobudur", "prambanan", "keraton_yogyakarta", "gunung_padang",
    "kampung_naga", "tana_toraja", "danau_toba", "rumah_gadang",
    "tirta_empul", "wae_rebo", "banda_neira", "muaro_jambi",
    "istiqlal", "kota_lama_surabaya", "ampel", "trowulan"
  ]);
  for (const row of rows) {
    assert.equal(row.sourceNamespace, "julang_catalog");
    assert.equal(row.sourceProviderId, row.placeId);
    assert.equal(row.provenance, "PROVIDER_CACHED");
    assert.equal(row.verifiedAtEpochMs, null);
    assert.equal(row.updatedAtEpochMs, null);
    assert.equal(row.license, null);
    assert.equal((row as any).rating, undefined);
  }
});

test("durable reviews: unique per account/place, edit/delete/report and atomic aggregate", () => {
  const dir = mkdtempSync(join(tmpdir(), "w05-store-"));
  try {
    let s = new PlacesService(catalog(), join(dir,"state.json"));
    const a = s.putReview("borobudur", "user_a", 5, "Bagus", "write-a");
    assert.deepEqual(s.putReview("borobudur", "user_a", 5, "Bagus", "write-a"), a);
    assert.throws(() => s.putReview("borobudur", "user_a", 1, "Lain", "write-a"), /berbeda/);
    s.putReview("borobudur", "user_b", 2, "", "write-b");
    assert.deepEqual(s.aggregate("borobudur"), {reviewCount:2, averageRating:3.5});
    assert.throws(() => s.deleteReview("borobudur", "user_b", a.reviewId, "del-b"), /izin/);
    s = new PlacesService(catalog(), join(dir,"state.json"));
    s.putReview("borobudur", "user_a", 4, "Diperbarui", "write-a2");
    assert.deepEqual(s.aggregate("borobudur"), {reviewCount:2, averageRating:3});
    s.report("user_b", "review", a.reviewId, "spam", "report-a");
    assert.equal(s.reports().length, 1);
    s.moderate("review", a.reviewId, "HIDDEN");
    assert.equal(s.aggregate("borobudur").reviewCount, 1);
    s.putReview("borobudur", "user_a", 5, "ubah", "write-a3");
    assert.equal(s.aggregate("borobudur").reviewCount, 1, "edit cannot bypass moderation");
    s.deleteReview("borobudur","user_a",a.reviewId,"delete-hidden");
    assert.throws(()=>s.putReview("borobudur","user_a",5,"Bagus","write-a"),/dihapus/);
    const recreated=s.putReview("borobudur","user_a",5,"Bagus","recreate");
    assert.equal(recreated.moderationState,"HIDDEN","delete/repost cannot bypass hold");
    s.deleteReview("borobudur", "user_b", s.reviews("borobudur")[0].reviewId, "del-good");
    assert.deepEqual(s.aggregate("borobudur"), {reviewCount:0, averageRating:null});
    assert.throws(() => s.putReview("../bad", "user_a", 5,"", "bad"));
    assert.throws(() => s.putReview("missing_place", "user_a",5,"", "missing"));
    assert.throws(() => s.putReview("borobudur", "user_a",0,"", "invalid"));
  } finally { rmSync(dir, {recursive:true, force:true}); }
});

test("failed persistence cannot mutate in-memory or acknowledged on-disk review state",()=>{
  const dir=mkdtempSync(join(tmpdir(),"w05-failure-")),folder=join(dir,"data");mkdirSync(folder);
  try{
    const s=new PlacesService(catalog(),join(folder,"state.json"));s.putReview("borobudur","user_a",5,"original","first");
    renameSync(folder,folder+".bak");writeFileSync(folder,"block directory");
    assert.throws(()=>s.putReview("borobudur","user_a",1,"unsaved","second"));
    assert.equal(s.aggregate("borobudur").averageRating,5);
    rmSync(folder);renameSync(folder+".bak",folder);
    assert.equal(new PlacesService(catalog(),join(folder,"state.json")).aggregate("borobudur").averageRating,5);
    s.purgeAccount("user_a");const disk=readFileSync(join(folder,"state.json"),"utf8");assert.ok(!disk.includes("original"));assert.ok(!disk.includes("review_"));
  }finally{rmSync(dir,{recursive:true,force:true});}
});

test("retry after a post-rename directory sync failure retries the durability barrier",()=>{
  const fs=require("node:fs") as typeof import("node:fs");
  const original=fs.fsyncSync,dir=mkdtempSync(join(tmpdir(),"w05-fsync-"));let calls=0;
  try{
    const s=new PlacesService(catalog(),join(dir,"state.json"));
    fs.fsyncSync=(fd:number)=>{calls++;if(calls===2)throw new Error("simulated directory fsync EIO");original(fd);};
    assert.throws(()=>s.putReview("borobudur","user_a",5,"Durable","first"),/EIO/);
    assert.equal(calls,2);
    const retry=s.putReview("borobudur","user_a",5,"Durable","first");
    assert.equal(retry.reviewId,s.mine("borobudur","user_a")!.reviewId);
    assert.ok(calls>2,"successful replay must retry directory fsync");
  }finally{fs.fsyncSync=original;rmSync(dir,{recursive:true,force:true});}
});

function pngChunk(type:string,data:Buffer):Buffer {
  const out=Buffer.alloc(data.length+12);out.writeUInt32BE(data.length);out.write(type,4,"ascii");data.copy(out,8);out.writeUInt32BE(crc32(out.subarray(4,8+data.length)),8+data.length);return out;
}
test("PNG strips EXIF/text and handles each RGB/RGBA filter; rejects interlace, APNG and bombs",()=>{
  const metadata=Buffer.concat([pngChunk("eXIf",Buffer.from("GPSLatitude private location")),pngChunk("tEXt",Buffer.from("private comment"))]);
  const original=encodePng(2,2,Buffer.alloc(16,100));const decorated=Buffer.concat([original.subarray(0,33),metadata,original.subarray(33)]);
  const result=sanitizePng(decorated,"image/png");assert.deepEqual(result.image,original);assert.ok(!result.image.includes(Buffer.from("GPSLatitude")));
  const animated=Buffer.concat([original.subarray(0,33),pngChunk("acTL",Buffer.alloc(8)),original.subarray(33)]);assert.throws(()=>sanitizePng(animated,"image/png"));
  assert.throws(()=>sanitizePng(Buffer.concat([original,Buffer.from("trailing")]),"image/png"));
  for(const channels of [3,4])for(let filter=0;filter<=4;filter++) {
    const width=2,height=2,stride=width*channels,raw=Buffer.alloc(height*(stride+1)),pixels=Buffer.from(Array.from({length:height*stride},(_,i)=>(i*37)%256));
    for(let y=0;y<height;y++) {raw[y*(stride+1)]=filter;for(let x=0;x<stride;x++) {
      const i=y*stride+x,a=x>=channels?pixels[i-channels]:0,b=y?pixels[i-stride]:0,c=y&&x>=channels?pixels[i-stride-channels]:0;
      const p=a+b-c,pa=Math.abs(p-a),pb=Math.abs(p-b),pc=Math.abs(p-c),predictor=filter===0?0:filter===1?a:filter===2?b:filter===3?Math.floor((a+b)/2):pa<=pb&&pa<=pc?a:pb<=pc?b:c;
      raw[y*(stride+1)+1+x]=(pixels[i]-predictor+256)%256;
    }}
    const header=Buffer.from(original.subarray(16,29));header[9]=channels===4?6:2;
    const png=Buffer.concat([original.subarray(0,8),pngChunk("IHDR",header),pngChunk("IDAT",deflateSync(raw)),pngChunk("IEND",Buffer.alloc(0))]);
    const rgba=Buffer.alloc(16);for(let i=0;i<4;i++){pixels.copy(rgba,i*4,i*channels,i*channels+3);rgba[i*4+3]=channels===4?pixels[i*4+3]:255;}
    assert.deepEqual(sanitizePng(png,"image/png").image,encodePng(2,2,rgba));
  }
  const header=Buffer.from(original.subarray(16,29));header[12]=1;
  assert.throws(()=>sanitizePng(Buffer.concat([original.subarray(0,8),pngChunk("IHDR",header),original.subarray(33)]),"image/png"));
  header[12]=0;
  const bomb=Buffer.concat([original.subarray(0,8),pngChunk("IHDR",header),pngChunk("IDAT",deflateSync(Buffer.alloc(1000000))),pngChunk("IEND",Buffer.alloc(0))]);assert.throws(()=>sanitizePng(bomb,"image/png"));
});

test("PNG safe decode, metadata removal, thumbnail, corrupt/oversize/type rejection", () => {
  const png = encodePng(320, 160, Buffer.alloc(320*160*4, 255));
  const safe = sanitizePng(png, "image/png");
  assert.equal(safe.width,320);
  assert.equal(sanitizePng(safe.thumbnail, "image/png").width,160);
  assert.throws(() => sanitizePng(Buffer.from("not a photo"), "image/png"));
  assert.throws(() => sanitizePng(png, "image/jpeg"));
  const corrupt = Buffer.from(png); corrupt[40] ^= 3;
  assert.throws(() => sanitizePng(corrupt, "image/png"));
  assert.throws(() => sanitizePng(Buffer.alloc(2*1024*1024+1), "image/png"));
  assert.throws(() => sanitizePng(encodePng(2049,1,Buffer.alloc(2049*4)), "image/png"));
});

test("media stays private pending moderation and deletes both variants; corrections never auto-merge", () => {
  const s = new PlacesService(catalog());
  const png = encodePng(2,2,Buffer.alloc(16,100));
  const a = s.addPhoto("borobudur", "user_a", png,"image/png","Teras candi", "CC0-1.0", "upload-a");
  assert.equal(a.byteSize, png.length);
  assert.equal(a.visibility,"PRIVATE");
  assert.equal(a.moderationState,"FLAGGED");
  assert.ok(a.safeUri.startsWith("julang://discover/borobudur/"));
  assert.equal(s.pendingPhotos().length,1);
  assert.ok(s.photoBytes(a.mediaId,"user_b",true,true).length);
  assert.equal(s.photos("borobudur", null).length,0);
  assert.throws(() => s.photoBytes(a.mediaId, null, false));
  assert.ok(s.photoBytes(a.mediaId,"user_a",false).length);
  assert.throws(() => s.deletePhoto(a.mediaId,"user_b","delete-b"));
  s.moderate("photo",a.mediaId,"ACTIVE");
  assert.equal(s.photos("borobudur",null).length,1);
  s.report("user_b","photo",a.mediaId,"privacy","report-photo");
  s.correct("borobudur","user_a","duplicate","prambanan","Perlu diperiksa","correction-a");
  assert.equal(s.place("prambanan").placeId,"prambanan");
  assert.equal(s.corrections().length,1);
  s.deletePhoto(a.mediaId,"user_a","delete-a");
  assert.throws(() => s.photoBytes(a.mediaId,"user_a",false));
  assert.throws(()=>s.addPhoto("borobudur","user_a",png,"image/png","Teras candi","CC0-1.0","upload-a"),/dihapus/);
});

test("pilot media storage is bounded independently of image-count and account quotas",()=>{
  const s=new PlacesService(catalog()),png=encodePng(256,256,randomBytes(256*256*4));
  let accepted=0;
  for(let i=0;i<100;i++){
    try{s.addPhoto("borobudur","quota_user_"+i,png,"image/png","Synthetic quota fixture","CC0-1.0","quota-write");accepted++;}
    catch(error){assert.match(String(error),/Kapasitas foto pilot/);break;}
  }
  assert.ok(accepted>0&&accepted<100);
  const total=s.pendingPhotos().reduce((n,p)=>n+p.byteSize,0);
  assert.ok(total<=16*1024*1024);
});
