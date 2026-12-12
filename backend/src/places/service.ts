import { randomUUID, createHash } from "node:crypto";
import { readFileSync, existsSync, mkdirSync, openSync, writeFileSync, fsyncSync, closeSync, renameSync, unlinkSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { AppError } from "../core/errors";
import { ensurePrivateFile } from "../core/privateFile";
import { sanitizePng } from "./png";

export const ID = /^[a-z][a-z0-9_-]{1,63}$/;
export function validId(value:string): string { if(!ID.test(value)) throw new AppError(400,"VALIDATION_ERROR","ID tidak valid"); return value; }
export interface Place {
  placeId:string;sourceNamespace:string;sourceProviderId:string;displayName:string;category:string;
  latitude:number|null;longitude:number|null;region:string|null;
  provenance:"VERIFIED_CATALOG"|"COMMUNITY_UGC"|"PROVIDER_LIVE"|"PROVIDER_CACHED"|"MODEL_INFERENCE"|"FIXTURE";
  updatedAtEpochMs:number|null;verifiedAtEpochMs:number|null;ianaTimezone:null;description:string|null;license:null;
}
export function loadLegacyCatalog(file:string): Place[] {
  const raw:unknown=JSON.parse(readFileSync(file,"utf8"));
  if(!Array.isArray(raw)) throw new Error("Invalid catalog");
  const seen=new Set<string>();
  return raw.map((v:any) => {
    const id=validId(v.id);if(seen.has(id) || typeof v.name!=="string" || !v.name.trim()) throw new Error("Invalid/duplicate catalog entry");seen.add(id);
    const coords=Number.isFinite(v.lat)&&Number.isFinite(v.lng)&&Math.abs(v.lat)<=90&&Math.abs(v.lng)<=180&&!(v.lat===0&&v.lng===0);
    return {placeId:id,sourceNamespace:"julang_catalog",sourceProviderId:id,displayName:v.name,category:v.category||"Lainnya",
      latitude:coords?v.lat:null,longitude:coords?v.lng:null,region:v.region||null,provenance:"PROVIDER_CACHED",
      updatedAtEpochMs:null,verifiedAtEpochMs:null,ianaTimezone:null,description:v.description||null,license:null};
  });
}
type Moderation="ACTIVE"|"HIDDEN"|"FLAGGED";
interface Review {reviewId:string;placeId:string;authorUserId:string;rating:number;comment:string|null;createdAtEpochMs:number;updatedAtEpochMs:number;verifiedAtEpochMs:null;moderationState:Moderation}
interface Photo {mediaId:string;placeId:string;ownerUserId:string;attributionName:string;contentType:"image/png";byteSize:number;sha256:string;safeUri:string;visibility:"PRIVATE"|"PUBLIC";altDescription:string;license:"CC0-1.0"|"CC-BY-4.0";moderationState:Moderation;createdAtEpochMs:number;width:number;height:number;image:string;thumbnail:string}
interface Report {id:string;reporter:string;kind:"photo"|"review";targetId:string;reason:string;createdAtEpochMs:number}
interface Correction {id:string;placeId:string;author:string;kind:"duplicate"|"correction";duplicateOf:string|null;details:string;createdAtEpochMs:number;status:"PENDING"}
interface State {version:1;reviews:Review[];photos:Photo[];reports:Report[];corrections:Correction[];holds:{placeId:string;authorUserId:string}[];receipts:Record<string,{hash:string;result:unknown;at:number;tombstone?:true}>}
function empty():State { return {version:1,reviews:[],photos:[],reports:[],corrections:[],holds:[],receipts:{}}; }
function text(s:string,max:number,allowEmpty=false):string {
  if(typeof s!=="string" || s.trim().length>max || (!allowEmpty && !s.trim()) || /[\u0000-\u0008\u000b\u000c\u000e-\u001f]/.test(s)) throw new AppError(400,"VALIDATION_ERROR","Teks tidak valid");
  return s.trim();
}
function missing():never { throw new AppError(404,"NOT_FOUND","Data tidak ditemukan"); }
function forbidden():never { throw new AppError(403,"FORBIDDEN","Tidak memiliki izin"); }
export class PlacesService {
  private state:State;
  private readonly directory:Map<string,Place>;
  constructor(places:readonly Place[],private readonly file?:string) {
    this.directory=new Map(places.map(p=>[validId(p.placeId),structuredClone(p)]));
    if(this.directory.size!==places.length) throw new Error("Duplicate directory ID");
    if(file && existsSync(file))ensurePrivateFile(resolve(file));
    this.state=file && existsSync(file)?JSON.parse(readFileSync(file,"utf8")):empty();
    if(this.state.version!==1 || !Array.isArray(this.state.reviews) || !Array.isArray(this.state.photos) || !Array.isArray(this.state.holds)) throw new Error("Unsupported places state; migration required");
  }
  all():Place[] { return structuredClone([...this.directory.values()]); }
  place(id:string):Place { validId(id);const p=this.directory.get(id);if(!p) missing();return structuredClone(p); }
  private write<T>(owner:string,key:string,payload:unknown,change:(draft:State)=>T):T {
    validId(owner);
    if(typeof key!=="string" || !/^[A-Za-z0-9_.:-]{1,128}$/.test(key)) throw new AppError(400,"VALIDATION_ERROR","Idempotency-Key diperlukan");
    const rk=owner+":"+key,hash=createHash("sha256").update(JSON.stringify(payload)).digest("hex");
    const receipt=this.state.receipts[rk];
    if(receipt && receipt.at>Date.now()-86400000) {
      if(receipt.hash!==hash) throw new AppError(409,"CONFLICT","Kunci digunakan untuk payload berbeda");
      if(receipt.tombstone)throw new AppError(409,"CONFLICT","Kiriman ini telah dihapus. Kunci lama tidak dapat dipakai kembali");
      this.syncDirectory();
      return structuredClone(receipt.result) as T;
    }
    const draft=structuredClone(this.state),result=change(draft);
    for(const [k,v] of Object.entries(draft.receipts)) if(v.at<Date.now()-86400000) delete draft.receipts[k];
    if(Object.keys(draft.receipts).length>=10000) throw new AppError(503,"UNAVAILABLE","Kapasitas sementara penuh",{retryAfterSec:60});
    draft.receipts[rk]={hash,result:structuredClone(result),at:Date.now()};
    if(this.file) {
      mkdirSync(dirname(this.file),{recursive:true,mode:0o700});
      const tmp=this.file+"."+randomUUID()+".tmp";
      try {
        const fd=openSync(tmp,"wx",0o600);
        try { writeFileSync(fd,JSON.stringify(draft));fsyncSync(fd); } finally { closeSync(fd); }
        renameSync(tmp,this.file);
        // Once renamed, retain the committed view even if the following durability barrier fails.
        this.state=draft;
        this.syncDirectory();
      } finally { if(existsSync(tmp)) unlinkSync(tmp); }
    }
    this.state=draft;return structuredClone(result);
  }
  reviews(placeId:string):Review[] { this.place(placeId);return structuredClone(this.state.reviews.filter(r=>r.placeId===placeId&&r.moderationState==="ACTIVE").sort((a,b)=>a.reviewId.localeCompare(b.reviewId))); }
  mine(placeId:string,owner:string):Review|null { this.place(placeId);return structuredClone(this.state.reviews.find(r=>r.placeId===placeId&&r.authorUserId===owner)??null); }
  aggregate(placeId:string):{reviewCount:number;averageRating:number|null} {
    const rows=this.reviews(placeId);return {reviewCount:rows.length,averageRating:rows.length?Math.round(rows.reduce((n,r)=>n+r.rating,0)/rows.length*10)/10:null};
  }
  putReview(placeId:string,owner:string,rating:number,comment:string,key:string):Review {
    this.place(placeId);if(!Number.isInteger(rating)||rating<1||rating>5) throw new AppError(400,"VALIDATION_ERROR","Nilai harus 1 sampai 5");
    const clean=text(comment,2000,true);
    return this.write(owner,key,["review",placeId,rating,clean],draft=>{
      let r=draft.reviews.find(r=>r.placeId===placeId&&r.authorUserId===owner);
      if(!r) { if(draft.reviews.length>=10000) throw new AppError(503,"UNAVAILABLE","Kapasitas ulasan penuh");
        r={reviewId:"review_"+randomUUID().replace(/-/g,""),placeId,authorUserId:owner,rating,comment:clean||null,createdAtEpochMs:Date.now(),updatedAtEpochMs:Date.now(),verifiedAtEpochMs:null,moderationState:draft.holds.some(h=>h.placeId===placeId&&h.authorUserId===owner)?"HIDDEN":"ACTIVE"};draft.reviews.push(r);
      } else { r.rating=rating;r.comment=clean||null;r.updatedAtEpochMs=Date.now(); }
      return r;
    });
  }
  deleteReview(placeId:string,owner:string,reviewId:string,key:string):{deleted:true} {
    this.place(placeId);validId(reviewId);
    return this.write(owner,key,["delete-review",placeId,reviewId],draft=>{
      const r=draft.reviews.find(r=>r.reviewId===reviewId&&r.placeId===placeId);if(!r) missing();if(r.authorUserId!==owner) forbidden();
      draft.reviews=draft.reviews.filter(x=>x!==r);this.forgetReceipts(draft,reviewId);draft.reports=draft.reports.filter(x=>x.targetId!==reviewId);return {deleted:true};
    });
  }
  photos(placeId:string,owner:string|null):Omit<Photo,"image"|"thumbnail">[] {
    this.place(placeId);return this.state.photos.filter(p=>p.placeId===placeId&&(p.moderationState==="ACTIVE"||p.ownerUserId===owner)).map(p=>this.photoRef(p));
  }
  private photoRef(p:Photo):Omit<Photo,"image"|"thumbnail"> { const {image,thumbnail,...ref}=p;return structuredClone(ref); }
  addPhoto(placeId:string,owner:string,bytes:Buffer,mime:string,alt:string,license:"CC0-1.0"|"CC-BY-4.0",key:string,attributionName=owner):Omit<Photo,"image"|"thumbnail"> {
    this.place(placeId);const clean=text(alt,200),credit=text(attributionName,100);
    if(!["CC0-1.0","CC-BY-4.0"].includes(license)) throw new AppError(400,"VALIDATION_ERROR","Konfirmasi hak pakai foto diperlukan");
    const hash=createHash("sha256").update(bytes).digest("hex");
    return this.write(owner,key,["photo",placeId,hash,mime,clean,license],draft=>{
      if(draft.photos.length>=100 || draft.photos.filter(p=>p.ownerUserId===owner).length>=10) throw new AppError(409,"CONFLICT","Batas foto pilot tercapai");
      const safe=sanitizePng(bytes,mime);
      const storedBytes=draft.photos.reduce((total,p)=>total+p.byteSize+Buffer.byteLength(p.thumbnail,"base64"),0);
      if(safe.image.length>2*1024*1024||storedBytes+safe.image.length+safe.thumbnail.length>16*1024*1024)throw new AppError(409,"CONFLICT","Kapasitas foto pilot penuh atau hasil foto terlalu besar. Hapus foto lama atau pilih foto lebih kecil");
      const mediaId="media_"+randomUUID().replace(/-/g,"");
      const p:Photo={mediaId,placeId,ownerUserId:owner,attributionName:credit,contentType:"image/png",byteSize:safe.image.length,sha256:createHash("sha256").update(safe.image).digest("hex"),safeUri:`julang://discover/${placeId}/${mediaId}`,visibility:"PRIVATE",altDescription:clean,license,moderationState:"FLAGGED",createdAtEpochMs:Date.now(),width:safe.width,height:safe.height,image:safe.image.toString("base64"),thumbnail:safe.thumbnail.toString("base64")};
      draft.photos.push(p);return this.photoRef(p);
    });
  }
  photoBytes(id:string,owner:string|null,thumbnail:boolean,staff=false):Buffer {
    validId(id);const p=this.state.photos.find(p=>p.mediaId===id);if(!p || (!staff&&p.moderationState!=="ACTIVE"&&p.ownerUserId!==owner)) missing();
    return Buffer.from(thumbnail?p.thumbnail:p.image,"base64");
  }
  photoOwner(id:string):string {
    validId(id);const p=this.state.photos.find(p=>p.mediaId===id);if(!p) missing();return p.ownerUserId;
  }
  deletePhoto(id:string,owner:string,key:string):{deleted:true} {
    validId(id);return this.write(owner,key,["delete-photo",id],draft=>{
      const p=draft.photos.find(p=>p.mediaId===id);if(!p) missing();if(p.ownerUserId!==owner) forbidden();draft.photos=draft.photos.filter(x=>x!==p);this.forgetReceipts(draft,id);draft.reports=draft.reports.filter(x=>x.targetId!==id);return {deleted:true};
    });
  }
  report(owner:string,kind:"photo"|"review",id:string,reason:string,key:string):{received:true} {
    validId(id);const clean=text(reason,500);
    return this.write(owner,key,["report",kind,id,clean],draft=>{
      const found=kind==="review"?draft.reviews.some(r=>r.reviewId===id&&r.moderationState==="ACTIVE"):draft.photos.some(p=>p.mediaId===id&&(p.moderationState==="ACTIVE"||p.ownerUserId===owner));if(!found) missing();
      if(draft.reports.length>=10000) throw new AppError(503,"UNAVAILABLE","Antrean laporan penuh");
      if(!draft.reports.some(r=>r.reporter===owner&&r.kind===kind&&r.targetId===id)) draft.reports.push({id:"report_"+randomUUID().replace(/-/g,""),reporter:owner,kind,targetId:id,reason:clean,createdAtEpochMs:Date.now()});
      return {received:true};
    });
  }
  reports():Report[] { return structuredClone(this.state.reports); }
  corrections():Correction[] { return structuredClone(this.state.corrections); }
  pendingPhotos():Omit<Photo,"image"|"thumbnail">[] { return this.state.photos.filter(p=>p.moderationState==="FLAGGED").map(p=>this.photoRef(p)); }
  heldReviews():Review[] { return structuredClone(this.state.reviews.filter(p=>p.moderationState==="HIDDEN")); }
  correct(placeId:string,owner:string,kind:"duplicate"|"correction",duplicateOf:string|null,details:string,key:string):{received:true} {
    this.place(placeId);const clean=text(details,1000);if(kind==="duplicate") { if(!duplicateOf||duplicateOf===placeId) throw new AppError(400,"VALIDATION_ERROR","Tujuan duplikat tidak valid");this.place(duplicateOf); }
    return this.write(owner,key,["correction",placeId,kind,duplicateOf,clean],draft=>{
      if(draft.corrections.length>=10000) throw new AppError(503,"UNAVAILABLE","Antrean koreksi penuh");
      draft.corrections.push({id:"correction_"+randomUUID().replace(/-/g,""),placeId,author:owner,kind,duplicateOf,details:clean,createdAtEpochMs:Date.now(),status:"PENDING"});return {received:true};
    });
  }
  moderate(kind:"review"|"photo",id:string,status:"ACTIVE"|"HIDDEN",actor="moderator_internal",key:string=randomUUID()):void {
    validId(id);this.write(actor,key,["moderate",kind,id,status],draft=>{
      if(kind==="review") {
        const row=draft.reviews.find(r=>r.reviewId===id);if(!row)missing();row.moderationState=status;
        draft.holds=draft.holds.filter(h=>!(h.placeId===row.placeId&&h.authorUserId===row.authorUserId));
        if(status==="HIDDEN")draft.holds.push({placeId:row.placeId,authorUserId:row.authorUserId});
      }else{const row=draft.photos.find(p=>p.mediaId===id);if(!row)missing();row.moderationState=status;row.visibility=status==="ACTIVE"?"PUBLIC":"PRIVATE";}
      for(const receipt of Object.values(draft.receipts)) {
        const result=receipt.result as {reviewId?:string;mediaId?:string;moderationState?:Moderation;visibility?:string}|null;
        if(result&&(result.reviewId===id||result.mediaId===id)){result.moderationState=status;if(kind==="photo")result.visibility=status==="ACTIVE"?"PUBLIC":"PRIVATE";}
      }
      return {updated:true,targetId:id,kind,status,moderatedBy:actor};
    });
  }
  purgeAccount(owner:string):void {
    this.write(owner,randomUUID(),["purge"],draft=>{
      draft.reviews=draft.reviews.filter(r=>r.authorUserId!==owner);draft.photos=draft.photos.filter(p=>p.ownerUserId!==owner);
      draft.reports=draft.reports.filter(r=>r.reporter!==owner);draft.corrections=draft.corrections.filter(r=>r.author!==owner);
      draft.holds=draft.holds.filter(r=>r.authorUserId!==owner);
      for(const k of Object.keys(draft.receipts)) if(k.startsWith(owner+":")) delete draft.receipts[k];return {deleted:true};
    });
  }
  private forgetReceipts(draft:State,id:string):void {
    for(const [k,v] of Object.entries(draft.receipts)) {
      const result=v.result as {reviewId?:string;mediaId?:string}|null;
      if(result&&(result.reviewId===id||result.mediaId===id)){v.result=null;v.tombstone=true;}
    }
  }
  private syncDirectory():void {
    if(!this.file)return;
    const fd=openSync(dirname(this.file),"r");
    try{fsyncSync(fd);}finally{closeSync(fd);}
  }
}
