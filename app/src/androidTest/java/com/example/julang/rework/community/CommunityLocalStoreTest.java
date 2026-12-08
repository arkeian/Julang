package com.example.julang.rework.community;
import android.content.Context;
import android.content.ContextWrapper;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import java.io.File;
@RunWith(AndroidJUnit4.class) public class CommunityLocalStoreTest {
    @Test public void noBackupSqliteSurvivesRestartAndEnforcesAccountIsolationAndExpiry(){
        Context base=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File folder=new File(base.getCacheDir(),"w06_test_"+System.nanoTime());
        assertTrue(folder.mkdir());
        Context context=new ContextWrapper(base){
            @Override public File getNoBackupFilesDir(){
                return folder;
            }
        }
        ;
        CommunityLocalStore store=new CommunityLocalStore(context);
        try {
            store.cache("u_alice","feed","alice_only",1000);
            store.draft("u_alice","new_thread","alice_draft");
            CommunityModels.Pending p=new CommunityModels.Pending();
            p.operationId="op_fixture";
            p.method="POST";
            p.path="/threads";
            p.json="{}";
            store.enqueue("u_alice",p);
            assertNull(store.cached("u_bob","feed",1001));
            assertNull(store.draft("u_bob","new_thread"));
            assertTrue(store.pending("u_bob").isEmpty());
            store.close();
            store=new CommunityLocalStore(context);
            assertEquals("alice_only",store.cached("u_alice","feed",1001));
            assertEquals(1,store.pending("u_alice").size());
            assertEquals("alice_draft",store.draft("u_alice","new_thread"));
            assertNull(store.cached("u_alice","feed",CommunityLocalStore.CACHE_TTL_MS+1001));
            store.finish("u_alice","op_fixture","REJECTED",0);
            assertEquals("REJECTED",store.pending("u_alice").get(0).state);
            store.clearAccount("u_alice");
            assertTrue(store.pending("u_alice").isEmpty());
            assertNull(store.cached("u_alice","feed",1001));
            assertNull(store.draft("u_alice","new_thread"));
        }
        finally{
            store.close();
            for(File f:folder.listFiles())assertTrue(f.delete());
            assertTrue(folder.delete());
        }
    }
}
