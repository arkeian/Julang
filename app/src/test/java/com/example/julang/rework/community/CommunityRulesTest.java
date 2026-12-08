package com.example.julang.rework.community;
import org.junit.Test;
import static org.junit.Assert.*;
public class CommunityRulesTest {
    @Test public void safePlaceAndThreadLinksRejectEncodedAndForeignTargets() {
        assertEquals("indomaret_synthetic",CommunityLinks.parsePlace("julang://discover/indomaret_synthetic"));
        assertEquals("t_test",CommunityLinks.parseThread("julang://community/thread/t_test")[0]);
        for(String raw:new String[]{
            "https://evil.test/x","julang://discover/%69ndomaret_synthetic","julang://discover/a_b?x=1","julang://discover/a_b/extra","julang://u@discover/a_b"
        }
        ) {
            try {
                CommunityLinks.parsePlace(raw);
                fail(raw);
            }
            catch(IllegalArgumentException expected){
            }
        }
    }
    @Test public void textRejectsMarkupLinksControlsAndOversize() {
        assertEquals("Pertanyaan lokal",CommunityRules.text("Pertanyaan lokal",160));
        assertEquals("Saran warga: coba besok",CommunityRules.text("Saran warga: coba besok",4000));
        for(String raw:new String[]{
            "<b>bad</b>","javascript:bad","https://evil.test","data:image/x","a\u202eb","&#60;bad"
        }
        ) {
            try {
                CommunityRules.text(raw,4000);
                fail(raw);
            }
            catch(IllegalArgumentException expected){
            }
        }
    }
    @Test public void retryAndRollbackNeverTurnRejectedWritesIntoSuccess() {
        assertEquals("PENDING",CommunityRules.syncState(0));
        assertEquals("PENDING",CommunityRules.syncState(429));
        assertEquals("REJECTED",CommunityRules.syncState(409));
        assertEquals("AUTH_REQUIRED",CommunityRules.syncState(401));
        assertEquals("SYNCED",CommunityRules.syncState(200));
    }
    @Test public void responseAndOutboxAreBoundToExactSessionGeneration() {
        CommunityAccountGate gate=new CommunityAccountGate();
        gate.activate("u_alice","sess_alice");
        long first=gate.generation();
        assertTrue(gate.accepts("u_alice",first));
        gate.activate("u_bob","sess_bob");
        assertFalse(gate.accepts("u_alice",first));
        gate.activate("u_alice","sess_new");
        assertFalse(gate.accepts("u_alice",first));
        assertTrue(gate.accepts("u_alice",gate.generation()));
    }
    @Test public void communitiesUseFriendlyNamesAndStableStructuredPlaceIdentity(){
        assertEquals("region_surabaya_selatan",CommunityRules.communityId("region","Surabaya Selatan"));
        assertTrue(CommunityRules.placeCommunity("indomaret_synthetic").matches("place_[a-f0-9]{32}"));
        assertEquals("PUT",CommunityRules.wireMethod("PATCH"));
        try{CommunityRules.communityId("region","");fail();}catch(IllegalArgumentException expected){}
    }
}
