import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { it } from 'node:test';
import { createServer, type Server } from 'node:http';
import { createApp } from '../../src/app';
import { loadConfig } from '../../src/config/env';
import { createStructuredLogger } from '../../src/core/logger';
import { SqliteAuthStore } from '../../src/auth/sqliteStore';

it('keeps real HTTP login and revocation correct across durable server restarts',async()=>{
 const directory=mkdtempSync(join(tmpdir(),'julang-durable-http-')),path=join(directory,'auth.sqlite');
 const config=loadConfig({NODE_ENV:'test',PORT:'0',JWT_SECRET:randomBytes(48).toString('hex'),JWT_ISSUER:'https://api.example.invalid',JWT_AUDIENCE:'julang-durable-fixture',CORS_ALLOWED_ORIGINS:'https://app.example.invalid'});
 let store: SqliteAuthStore|undefined,server: Server|undefined,base='';
 async function stop(){if(server){server.closeAllConnections();await new Promise<void>((resolve,reject)=>server!.close(e=>e?reject(e):resolve()));server=undefined;}store?.close();store=undefined;}
 async function start(){store=new SqliteAuthStore(path);const {app}=createApp({config,authStore:store,logger:createStructuredLogger(()=>{})});server=createServer(app);await new Promise<void>(resolve=>server!.listen(0,'127.0.0.1',resolve));base='http://127.0.0.1:'+(server.address() as {port:number}).port;}
 async function send(method:string,path:string,body?:unknown,access?:string){const response=await fetch(base+path,{method,headers:{'Content-Type':'application/json',...(access?{Authorization:'Bearer '+access}:{})},body:body===undefined?undefined:JSON.stringify(body)});return {status:response.status,json:await response.json() as any};}
 try {
  await start();const password=randomBytes(16).toString('hex')+'Az1!';
  const registration=await send('POST','/api/v1/auth/register',{username:'durable_fixture',email:'durable@example.test',password,acceptedTerms:true});assert.equal(registration.status,201);
  const original=registration.json.data.tokens;await stop();await start();
  assert.equal((await send('GET','/api/v1/users/me',undefined,original.accessToken)).status,200);
  const rotated=await send('POST','/api/v1/auth/refresh',{refreshToken:original.refreshToken});assert.equal(rotated.status,200);
  await stop();await start();
  assert.equal((await send('POST','/api/v1/auth/refresh',{refreshToken:original.refreshToken})).status,401);
  assert.equal((await send('GET','/api/v1/users/me',undefined,rotated.json.data.tokens.accessToken)).status,401);
  const login=await send('POST','/api/v1/auth/login',{email:'durable@example.test',password});assert.equal(login.status,200);
  assert.equal((await send('DELETE','/api/v1/users/me',{password},login.json.data.tokens.accessToken)).status,200);
  await stop();await start();
  assert.equal((await send('GET','/api/v1/users/me',undefined,login.json.data.tokens.accessToken)).status,401);
  assert.equal((await send('POST','/api/v1/auth/login',{email:'durable@example.test',password})).status,401);
 } finally {await stop();rmSync(directory,{recursive:true,force:true});}
});
