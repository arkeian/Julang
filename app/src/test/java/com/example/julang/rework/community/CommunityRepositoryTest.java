package com.example.julang.rework.community;
import org.junit.Test;
import static org.junit.Assert.*;
import com.google.gson.JsonObject;
import java.util.*;
public class CommunityRepositoryTest {
    static class Storage implements CommunityStorage {
        Map<String,String> cache=new HashMap<>(),drafts=new HashMap<>();
        Map<String,List<CommunityModels.Pending>> pending=new HashMap<>();
        public void cache(String a,String k,String j,long now){
            cache.put(a+k,j);
        }
        public String cached(String a,String k,long now){
            return cache.get(a+k);
        }
        public void invalidate(String a){
            cache.keySet().removeIf(k->k.startsWith(a));
        }
        public void clearAccount(String a){
            invalidate(a);
            pending.remove(a);
            drafts.keySet().removeIf(k->k.startsWith(a));
        }
        public void enqueue(String a,CommunityModels.Pending p){
            pending.computeIfAbsent(a,k->new ArrayList<>()).add(p);
        }
        public List<CommunityModels.Pending> pending(String a){
            return new ArrayList<>(pending.getOrDefault(a,new ArrayList<>()));
        }
        public void finish(String a,String o,String s,long n){
            for(CommunityModels.Pending p:pending(a))if(p.operationId.equals(o)){
                if(s.equals("SYNCED"))discard(a,o);
                else{
                    p.state=s;
                    p.nextAttempt=n;
                }
            }
        }
        public void discard(String a,String o){
            pending.computeIfAbsent(a,k->new ArrayList<>()).removeIf(p->p.operationId.equals(o));
        }
        public void draft(String a,String k,String j){
            drafts.put(a+k,j);
        }
        public String draft(String a,String k){
            return drafts.get(a+k);
        }
    }
    static String envelope(String data){
        return "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":"+data+"}";
    }
    @Test public void offlineQueueReconnectUsesSameOperationAndDoesNotPretendSuccess(){
        Storage storage=new Storage();
        CommunityRepository.Identity alice=new CommunityRepository.Identity("u_alice","sess_a");
        int[] code={
            0
        }
        ;
        List<String> ops=new ArrayList<>();
        CommunityApi api=(a,s,m,p,j,o)->{
            ops.add(o);
            return new CommunityApi.Response(code[0],envelope("{\"received\":true}"));
        }
        ;
        CommunityRepository repo=new CommunityRepository(()->alice,api,storage);
        String op=repo.queue("POST","/threads",new JsonObject());
        repo.sync();
        assertEquals("PENDING",repo.pending().get(0).state);
        assertEquals(1,repo.pending().size());
        storage.pending("u_alice").get(0).nextAttempt=0;
        code[0]=200;
        repo.sync();
        assertTrue(repo.pending().isEmpty());
        assertEquals(Arrays.asList(op,op),ops);
    }
    @Test public void accountSwitchSuppressesLateResponseAndNeverUsesNewAccountForOldDraft(){
        Storage storage=new Storage();
        CommunityRepository.Identity[] identity={
            new CommunityRepository.Identity("u_alice","sess_a")
        }
        ;
        CommunityRepository.Identity old=identity[0];
        CommunityApi api=(a,s,m,p,j,o)->{
            identity[0]=new CommunityRepository.Identity("u_bob","sess_b");
            return new CommunityApi.Response(200,envelope("{\"items\":[],\"nextCursor\":null}"));
        }
        ;
        CommunityRepository repo=new CommunityRepository(()->identity[0],api,storage);
        assertEquals("CANCELED",repo.feed("","",null,"",false,null,"NEWEST").state);
        assertTrue(storage.cache.isEmpty());
        repo.saveDraftFor(old,"compose","private alice draft");
        assertNull(repo.draft("compose"));
        try{
            repo.queueFor(old,"POST","/threads",new JsonObject());
            fail();
        }
        catch(SecurityException expected){
        }
    }
    @Test public void cacheNeverFallsBackOnAuthorizationOrDeletionAndRejectedWritesStayReviewable(){
        Storage storage=new Storage();
        CommunityRepository.Identity i=new CommunityRepository.Identity("u_alice","sess_a");
        int[] code={
            200
        }
        ;
        CommunityApi api=(a,s,m,p,j,o)->new CommunityApi.Response(code[0],envelope("{\"items\":[],\"nextCursor\":null}"));
        CommunityRepository repo=new CommunityRepository(()->i,api,storage);
        assertEquals("SUCCESS",repo.feed("","",null,"",false,null,"NEWEST").state);
        code[0]=0;
        assertEquals("STALE",repo.feed("","",null,"",false,null,"NEWEST").state);
        code[0]=404;
        assertEquals("ERROR",repo.feed("","",null,"",false,null,"NEWEST").state);
        assertTrue(storage.cache.isEmpty());
        String op=repo.queue("PATCH","/content/t_fixture",new JsonObject());
        code[0]=409;
        repo.sync();
        assertEquals("REJECTED",repo.pending().get(0).state);
        repo.discard(op);
        assertTrue(repo.pending().isEmpty());
        for(String path:new String[]{
            "https://evil.test","/threads/../auth","/api/v1/users","/content/t_bad/unknown"
        }
        )try{
            repo.queue("POST",path,new JsonObject());
            fail();
        }
        catch(IllegalArgumentException expected){
        }
    }
    @Test public void unauthorizedSyncPausesAndResumesOnlyForTheSameAccount(){
        Storage storage=new Storage();CommunityRepository.Identity alice=new CommunityRepository.Identity("u_alice","sess_a");int[] code={401};
        CommunityApi api=(a,s,m,p,j,o)->new CommunityApi.Response(code[0],envelope("{\"received\":true}"));
        CommunityRepository repo=new CommunityRepository(()->alice,api,storage);repo.queue("PUT","/content/t_test",new JsonObject());repo.sync();
        assertEquals("AUTH_REQUIRED",repo.pending().get(0).state);code[0]=200;repo.resumeAfterLogin();repo.sync();assertTrue(repo.pending().isEmpty());
    }
}
