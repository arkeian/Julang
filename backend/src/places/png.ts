import { deflateSync, inflateSync } from "node:zlib";
import { AppError } from "../core/errors";

// Restricted static PNG codec: 8-bit RGB/RGBA, no palette/interlace/animation. Reject everything else.
const MAGIC = Buffer.from([137,80,78,71,13,10,26,10]);
const MAX_BYTES = 2 * 1024 * 1024;
function invalid(): never { throw new AppError(400,"VALIDATION_ERROR","Foto harus PNG RGB/RGBA statis, maksimal 2 MB, 2048 piksel per sisi dan 1 megapiksel"); }
export function crc32(data: Buffer): number {
  let c = 0xffffffff;
  for (const byte of data) {
    c ^= byte;
    for (let i=0;i<8;i++) c = (c >>> 1) ^ ((c & 1) ? 0xedb88320 : 0);
  }
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type: string, body: Buffer): Buffer {
  const tag = Buffer.from(type,"ascii");
  const out = Buffer.alloc(body.length+12);
  out.writeUInt32BE(body.length); tag.copy(out,4); body.copy(out,8);
  out.writeUInt32BE(crc32(Buffer.concat([tag,body])),body.length+8);
  return out;
}
export function encodePng(width: number, height: number, rgba: Buffer): Buffer {
  const header=Buffer.alloc(13);
  header.writeUInt32BE(width); header.writeUInt32BE(height,4); header[8]=8; header[9]=6;
  const scan=Buffer.alloc(height*(1+width*4));
  for(let y=0;y<height;y++) rgba.copy(scan,y*(1+width*4)+1,y*width*4,(y+1)*width*4);
  return Buffer.concat([MAGIC,chunk("IHDR",header),chunk("IDAT",deflateSync(scan)),chunk("IEND",Buffer.alloc(0))]);
}
function paeth(a:number,b:number,c:number): number {
  const p=a+b-c, da=Math.abs(p-a), db=Math.abs(p-b), dc=Math.abs(p-c);
  return da<=db && da<=dc ? a : db<=dc ? b : c;
}
export function sanitizePng(input:Buffer,mime:string): {image:Buffer;thumbnail:Buffer;width:number;height:number} {
  if(mime!=="image/png" || input.length>MAX_BYTES || !input.subarray(0,8).equals(MAGIC)) invalid();
  let offset=8,width=0,height=0,bpp=0,ended=false,idatEnded=false;
  const compressed:Buffer[]=[];
  for(let count=0;offset<input.length && count<1024;count++) {
    if(offset+12>input.length) invalid();
    const len=input.readUInt32BE(offset);
    if(len>MAX_BYTES || offset+len+12>input.length) invalid();
    const type=input.toString("ascii",offset+4,offset+8);
    const data=input.subarray(offset+8,offset+8+len);
    if(!/^[A-Za-z]{4}$/.test(type) || crc32(input.subarray(offset+4,offset+8+len))!==input.readUInt32BE(offset+8+len)) invalid();
    if(count===0 && type!=="IHDR") invalid();
    if(type==="IHDR") {
      if(count!==0 || len!==13) invalid();
      width=data.readUInt32BE();height=data.readUInt32BE(4);
      if(!width || !height || width>2048 || height>2048 || width*height>1048576
        || data[8]!==8 || ![2,6].includes(data[9]) || data[10]!==0 || data[11]!==0 || data[12]!==0) invalid();
      bpp=data[9]===6?4:3;
    } else if(type==="IDAT") {
      if(idatEnded) invalid();
      compressed.push(data);
    } else if(type==="IEND") {
      if(len!==0 || !compressed.length) invalid();
      ended=true;offset+=12;break;
    } else {
      if(/[A-Z]/.test(type[0]) || ["acTL","fcTL","fdAT","tRNS"].includes(type)) invalid();
      if(compressed.length) idatEnded=true;
      // Ancillary chunks (including eXIf, text, color profiles) are never emitted.
    }
    offset+=len+12;
  }
  if(!ended || offset!==input.length) invalid();
  const stride=width*bpp,expected=height*(stride+1);
  let raw:Buffer;
  try { raw=inflateSync(Buffer.concat(compressed),{maxOutputLength:expected}); }
  catch { return invalid(); }
  if(raw.length!==expected) invalid();
  const decoded=Buffer.alloc(height*stride);
  for(let y=0;y<height;y++) {
    const filter=raw[y*(stride+1)];if(filter>4) invalid();
    for(let x=0;x<stride;x++) {
      const at=y*stride+x,a=x>=bpp?decoded[at-bpp]:0,b=y?decoded[at-stride]:0,c=y && x>=bpp?decoded[at-stride-bpp]:0;
      const prediction=filter===0?0:filter===1?a:filter===2?b:filter===3?Math.floor((a+b)/2):paeth(a,b,c);
      decoded[at]=(raw[y*(stride+1)+1+x]+prediction)&255;
    }
  }
  const rgba=Buffer.alloc(width*height*4);
  for(let i=0;i<width*height;i++) {
    decoded.copy(rgba,i*4,i*bpp,i*bpp+3);rgba[i*4+3]=bpp===4?decoded[i*bpp+3]:255;
  }
  const scale=Math.min(1,160/Math.max(width,height)),tw=Math.max(1,Math.round(width*scale)),th=Math.max(1,Math.round(height*scale));
  const thumb=Buffer.alloc(tw*th*4);
  for(let y=0;y<th;y++) for(let x=0;x<tw;x++) {
    const src=(Math.min(height-1,Math.floor(y/scale))*width+Math.min(width-1,Math.floor(x/scale)))*4;
    rgba.copy(thumb,(y*tw+x)*4,src,src+4);
  }
  return {image:encodePng(width,height,rgba),thumbnail:encodePng(tw,th,thumb),width,height};
}
