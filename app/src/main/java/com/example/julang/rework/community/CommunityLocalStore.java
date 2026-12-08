package com.example.julang.rework.community;
import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.example.julang.rework.core.contracts.ContractIds;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
/** Private no-backup database. All access is account-keyed and runs on the feature worker. */
public final class CommunityLocalStore extends SQLiteOpenHelper implements CommunityStorage {
    public static final long CACHE_TTL_MS=24*60*60*1000L;
    public CommunityLocalStore(Context context){
        super(context,new File(context.getNoBackupFilesDir(),"rw_community.db").getAbsolutePath(),null,1);
    }
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE cache(account TEXT,key TEXT,json TEXT,at INTEGER,PRIMARY KEY(account,key))");
        db.execSQL("CREATE TABLE outbox(account TEXT,op TEXT,method TEXT,path TEXT,json TEXT,state TEXT,nextAttempt INTEGER,PRIMARY KEY(account,op))");
        db.execSQL("CREATE TABLE drafts(account TEXT,key TEXT,json TEXT,PRIMARY KEY(account,key))");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        throw new IllegalStateException("Community migration required");
    }
    private String account(String value){
        return ContractIds.requireValidId("account",value);
    }
    public synchronized void cache(String account,String key,String json,long now){
        ContentValues v=new ContentValues();
        v.put("account",account(account));
        v.put("key",key);
        v.put("json",json);
        v.put("at",now);
        SQLiteDatabase db=getWritableDatabase();
        db.insertWithOnConflict("cache",null,v,SQLiteDatabase.CONFLICT_REPLACE);
        db.delete("cache","at<?",new String[]{
            String.valueOf(now-CACHE_TTL_MS)
        }
        );
        db.execSQL("DELETE FROM cache WHERE account=? AND key NOT IN(SELECT key FROM cache WHERE account=? ORDER BY at DESC LIMIT 40)",new Object[]{
            account,account
        }
        );
    }
    public synchronized String cached(String account,String key,long now){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT json FROM cache WHERE account=? AND key=? AND at>=?",new String[]{
            account(account),key,String.valueOf(now-CACHE_TTL_MS)
        }
        )){
            return c.moveToFirst()?c.getString(0):null;
        }
    }
    public synchronized void invalidate(String account){
        getWritableDatabase().delete("cache","account=?",new String[]{
            account(account)
        }
        );
    }
    public synchronized void clearAccount(String account){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            for(String table:new String[]{
                "cache","outbox","drafts"
            }
            )db.delete(table,"account=?",new String[]{
                account(account)
            }
            );
            db.setTransactionSuccessful();
        }
        finally{
            db.endTransaction();
        }
    }
    public synchronized void enqueue(String account,CommunityModels.Pending p){
        if(pending(account).size()>=20)throw new IllegalStateException("OUTBOX_FULL");
        ContentValues v=new ContentValues();
        v.put("account",account(account));
        v.put("op",ContractIds.requireValidId("operation",p.operationId));
        v.put("method",p.method);
        v.put("path",p.path);
        v.put("json",p.json);
        v.put("state","PENDING");
        v.put("nextAttempt",0);
        getWritableDatabase().insertOrThrow("outbox",null,v);
    }
    public synchronized List<CommunityModels.Pending> pending(String account){
        List<CommunityModels.Pending> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT op,method,path,json,state,nextAttempt FROM outbox WHERE account=? ORDER BY rowid LIMIT 20",new String[]{
            account(account)
        }
        )){
            while(c.moveToNext()){
                CommunityModels.Pending p=new CommunityModels.Pending();
                p.operationId=c.getString(0);
                p.method=c.getString(1);
                p.path=c.getString(2);
                p.json=c.getString(3);
                p.state=c.getString(4);
                p.nextAttempt=c.getLong(5);
                result.add(p);
            }
        }
        return result;
    }
    public synchronized void finish(String account,String operation,String state,long nextAttempt){
        if("SYNCED".equals(state)){
            discard(account,operation);
            return;
        }
        ContentValues v=new ContentValues();
        v.put("state",state);
        v.put("nextAttempt",nextAttempt);
        getWritableDatabase().update("outbox",v,"account=? AND op=?",new String[]{
            account(account),operation
        }
        );
    }
    public synchronized void discard(String account,String operation){
        getWritableDatabase().delete("outbox","account=? AND op=?",new String[]{
            account(account),operation
        }
        );
    }
    public synchronized void draft(String account,String key,String json){
        if(json.length()>12000)throw new IllegalArgumentException("Draf terlalu besar");
        ContentValues v=new ContentValues();
        v.put("account",account(account));
        v.put("key",key);
        v.put("json",json);
        getWritableDatabase().insertWithOnConflict("drafts",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    public synchronized String draft(String account,String key){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT json FROM drafts WHERE account=? AND key=?",new String[]{
            account(account),key
        }
        )){
            return c.moveToFirst()?c.getString(0):null;
        }
    }
}
