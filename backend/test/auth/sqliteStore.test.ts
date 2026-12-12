import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, statSync, symlinkSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { describe, it } from 'node:test';
import { DatabaseSync } from 'node:sqlite';
import { SqliteAuthStore } from '../../src/auth/sqliteStore';
import type { StoredUser } from "../../src/auth/store";

const input = (name = 'sari'): Omit<StoredUser, 'userId'|'createdAtEpochMs'|'updatedAtEpochMs'|'deletedAtEpochMs'> => ({
 username:name,email:name+'@example.test',displayName:'Synthetic account',role:'MEMBER',badge:null,avatarUrl:null,bio:'',interests:[],language:'id',privacy:{profileVisibility:'PRIVATE',remoteAiConsent:false},authProvider:'PASSWORD',googleSub:null,passwordHash:'synthetic-prehashed-password',
});
function fixture() {
 const directory=mkdtempSync(join(tmpdir(),'julang-auth-sqlite-'));
 return {directory,path:join(directory,'auth.sqlite'),cleanup:()=>rmSync(directory,{recursive:true,force:true})};
}
describe('durable SQLite auth repository',()=>{
 it('invalidates all outstanding recovery tokens after a successful password reset in both adapters',async()=>{
  const f=fixture(),durable=new SqliteAuthStore(f.path);
  try {
   for(const store of [new SqliteAuthStore(":memory:"),durable]) {
    const u=await store.createUser(input('recovery_all'));
    const other=await store.createUser(input('recovery_other'));
    const now=Date.now();
    for(const tokenHash of ['first_reset','second_reset'])await store.saveRecoveryToken({tokenHash,userId:u.userId,expiresAtEpochMs:now+60000,usedAtEpochMs:null});
    await store.saveRecoveryToken({tokenHash:'other_account_reset',userId:other.userId,expiresAtEpochMs:now+60000,usedAtEpochMs:null});
    const results=await Promise.all([store.confirmPasswordRecovery('first_reset','new_hash',now),store.confirmPasswordRecovery('second_reset','stolen_old_hash',now)]);
    assert.deepEqual(results,[true,false]);
    assert.equal((await store.findActiveUserById(u.userId))?.passwordHash,'new_hash');
    assert.equal(await store.confirmPasswordRecovery('other_account_reset','other_new_hash',now),true);
   }
  } finally {durable.close();f.cleanup();}
 });
 it('persists independent account/profile/session/recovery records after restart',async()=>{
  const f=fixture();let store=new SqliteAuthStore(f.path);
  try {
   const user=await store.createUser(input());
   await store.updateUserProfile(user.userId,{bio:'Cerita sintetis',interests:['budaya']});
   await store.registerFamilyJti('sess_fixture','jti_fixture');
   await store.saveRefreshToken({tokenHash:'refresh_hash_fixture',userId:user.userId,sessionFamilyId:'sess_fixture',issuedAtEpochMs:Date.now(),expiresAtEpochMs:Date.now()+60000,usedAtEpochMs:null,revokedAtEpochMs:null});
   await store.saveRecoveryToken({tokenHash:'recovery_hash_fixture',userId:user.userId,expiresAtEpochMs:Date.now()+60000,usedAtEpochMs:null});
   store.close();store=new SqliteAuthStore(f.path);
   assert.equal((await store.findActiveUserByEmail(' SARI@EXAMPLE.TEST '))?.bio,'Cerita sintetis');
   assert.equal((await store.findRefreshToken('refresh_hash_fixture'))?.userId,user.userId);
   assert.equal((await store.findRecoveryToken('recovery_hash_fixture'))?.userId,user.userId);
   await store.revokeSessionFamily('sess_fixture',Date.now());store.close();store=new SqliteAuthStore(f.path);
   assert.equal(await store.isSessionFamilyRevoked('sess_fixture'),true);assert.equal(await store.isJtiRevoked('jti_fixture'),true);
   assert.notEqual((await store.findRefreshToken('refresh_hash_fixture'))?.revokedAtEpochMs,null);
  } finally {store.close();f.cleanup();}
 });
 it('enforces identity uniqueness and conditional token claims across two connections',async()=>{
  const f=fixture(),a=new SqliteAuthStore(f.path),b=new SqliteAuthStore(f.path);
  try {
   const users=await Promise.allSettled([a.createUser(input()),b.createUser({...input(),email:' SARI@EXAMPLE.TEST ',username:' SARI '})]);
   assert.equal(users.filter(x=>x.status==='fulfilled').length,1);
   const rejected=users.find(x=>x.status==='rejected') as PromiseRejectedResult;assert.equal(rejected.reason.statusCode,409);
   const u=await a.findActiveUserByUsername('sari');assert.ok(u);
   const now=Date.now();await a.registerFamilyJti('sess_race','jti_race');
   await a.saveRefreshToken({tokenHash:'refresh_race_fixture',userId:u.userId,sessionFamilyId:'sess_race',issuedAtEpochMs:now,expiresAtEpochMs:now+60000,usedAtEpochMs:null,revokedAtEpochMs:null});
   assert.deepEqual(await Promise.all([a.markRefreshTokenUsed('refresh_race_fixture',now),b.markRefreshTokenUsed('refresh_race_fixture',now)]),[true,false]);
   await a.saveRecoveryToken({tokenHash:'recovery_race_fixture',userId:u.userId,expiresAtEpochMs:now+60000,usedAtEpochMs:null});
   assert.deepEqual(await Promise.all([b.markRecoveryTokenUsed('recovery_race_fixture',now),a.markRecoveryTokenUsed('recovery_race_fixture',now)]),[true,false]);
   assert.equal(await a.markRecoveryTokenUsed('missing',now),false);
   await b.revokeSessionFamily('sess_race',now);assert.equal(await a.isJtiRevoked('jti_race'),true);
  } finally {a.close();b.close();f.cleanup();}
 });
 it('rejects expired claims and never revives a revoked family with a new token',async()=>{
  const f=fixture(),s=new SqliteAuthStore(f.path);
  try {
   const u=await s.createUser(input()),now=Date.now();await s.registerFamilyJti('sess_expired','jti_expired');
   const token={tokenHash:'expired_fixture',userId:u.userId,sessionFamilyId:'sess_expired',issuedAtEpochMs:now-10,expiresAtEpochMs:now,usedAtEpochMs:null,revokedAtEpochMs:null};
   await s.saveRefreshToken(token);assert.equal(await s.markRefreshTokenUsed(token.tokenHash,now),false);
   await s.saveRecoveryToken({tokenHash:'expired_recovery',userId:u.userId,expiresAtEpochMs:now,usedAtEpochMs:null});assert.equal(await s.markRecoveryTokenUsed('expired_recovery',now),false);
   await s.revokeSessionFamily('sess_expired',now);
   await assert.rejects(s.saveRefreshToken({...token,tokenHash:'revived_fixture',expiresAtEpochMs:now+60000}),e=>(e as any).statusCode===401);
  } finally {s.close();f.cleanup();}
 });
 it('erases account records and cascades credentials; unrelated accounts remain',async()=>{
  const f=fixture(),s=new SqliteAuthStore(f.path);
  try {
   const u=await s.createUser(input()),other=await s.createUser(input('ayu'));
   await s.registerFamilyJti('sess_delete','jti_delete');
   await s.saveRefreshToken({tokenHash:'delete_refresh_fixture',sessionFamilyId:'sess_delete',userId:u.userId,issuedAtEpochMs:Date.now(),expiresAtEpochMs:Date.now()+60000,usedAtEpochMs:null,revokedAtEpochMs:null});
   await s.saveRecoveryToken({tokenHash:'delete_recovery_fixture',userId:u.userId,expiresAtEpochMs:Date.now()+60000,usedAtEpochMs:null});
   assert.equal(await s.deleteUser(u.userId),true);assert.equal(await s.deleteUser(u.userId),false);
   assert.equal(await s.findActiveUserById(u.userId),null);assert.equal(await s.findActiveUserByEmail(u.email),null);
   assert.equal(await s.findRefreshToken('delete_refresh_fixture'),null);assert.equal(await s.findRecoveryToken('delete_recovery_fixture'),null);
   assert.ok(await s.findActiveUserById(other.userId));
   const db=new DatabaseSync(f.path);try{assert.equal(db.prepare('SELECT count(*) n FROM auth_users WHERE userId=?').get(u.userId)?.n,0);}finally{db.close();}
  } finally {s.close();f.cleanup();}
 });
 it('creates a consistent private snapshot, restores it, and refuses overwrite',async()=>{
  const f=fixture(),s=new SqliteAuthStore(f.path),backup=join(f.directory,'snapshot.sqlite');
  try {
   const u=await s.createUser(input());await s.revokeJti('jti_snapshot');s.snapshotTo(backup);
   assert.equal(statSync(f.path).mode&0o077,0);assert.equal(statSync(backup).mode&0o077,0);
   assert.throws(()=>s.snapshotTo(backup),/exist/i);
   const restored=new SqliteAuthStore(backup);try{assert.equal((await restored.findActiveUserById(u.userId))?.email,u.email);assert.equal(await restored.isJtiRevoked('jti_snapshot'),true);}finally{restored.close();}
  } finally {s.close();f.cleanup();}
 });
 it('fails closed on symlinks and unknown schema versions',()=>{
  const f=fixture();
  try {
   const s=new SqliteAuthStore(f.path);s.close();const link=join(f.directory,'link.sqlite');symlinkSync(f.path,link);assert.throws(()=>new SqliteAuthStore(link),/symlink|regular/i);
   const db=new DatabaseSync(f.path);db.exec('PRAGMA user_version=999');db.close();assert.throws(()=>new SqliteAuthStore(f.path),/schema/i);
  } finally {f.cleanup();}
 });
 it('commits recovery claim, password change and session revocation as one transaction',async()=>{
  const f=fixture(),s=new SqliteAuthStore(f.path),fault=new DatabaseSync(f.path);
  try {
   const u=await s.createUser(input()),now=Date.now();await s.registerFamilyJti('sess_recover_atomic','jti_recover_atomic');
   await s.saveRefreshToken({tokenHash:'atomic_refresh_fixture',sessionFamilyId:'sess_recover_atomic',userId:u.userId,issuedAtEpochMs:now,expiresAtEpochMs:now+60000,usedAtEpochMs:null,revokedAtEpochMs:null});
   await s.saveRecoveryToken({tokenHash:'atomic_recovery_fixture',userId:u.userId,expiresAtEpochMs:now+60000,usedAtEpochMs:null});
   fault.exec("CREATE TRIGGER synthetic_storage_failure BEFORE UPDATE OF revokedAtEpochMs ON auth_families BEGIN SELECT RAISE(ABORT,'synthetic storage failure'); END");
   await assert.rejects(s.confirmPasswordRecovery('atomic_recovery_fixture','synthetic-new-hash',now),/synthetic storage failure/);
   assert.equal((await s.findActiveUserById(u.userId))?.passwordHash,u.passwordHash);
   assert.equal((await s.findRecoveryToken('atomic_recovery_fixture'))?.usedAtEpochMs,null);
   assert.equal(await s.isSessionFamilyRevoked('sess_recover_atomic'),false);
   fault.exec('DROP TRIGGER synthetic_storage_failure');
   assert.deepEqual(await Promise.all([s.confirmPasswordRecovery('atomic_recovery_fixture','synthetic-new-hash',now),s.confirmPasswordRecovery('atomic_recovery_fixture','synthetic-loser-hash',now)]),[true,false]);
   assert.equal((await s.findActiveUserById(u.userId))?.passwordHash,'synthetic-new-hash');
   assert.equal(await s.isSessionFamilyRevoked('sess_recover_atomic'),true);assert.equal(await s.isJtiRevoked('jti_recover_atomic'),true);
  } finally {fault.close();s.close();f.cleanup();}
 });
});
