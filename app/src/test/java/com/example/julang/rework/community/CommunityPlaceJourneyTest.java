package com.example.julang.rework.community;
import org.junit.Test;
import static org.junit.Assert.*;
import com.example.julang.rework.core.contracts.*;
import java.util.*;
public class CommunityPlaceJourneyTest {
    @Test public void syntheticHotWheelsReplyOpensAuthorizedPlaceAndMissingPlaceRecovers(){
        PlaceRef synthetic=new PlaceRef("indomaret_synthetic","fixture","branch_synthetic",-7.3,112.7,"Indomaret cabang sintetis","fixture","Surabaya Selatan",DataProvenance.FIXTURE,1730000000000L,null,"Asia/Jakarta");
        CommunityPlaceLookup lookup=new CommunityPlaceLookup(){
            public AppResult<PlaceRef> findById(String id){
                return synthetic.getPlaceId().equals(id)?AppResult.success(synthetic):AppResult.empty("Tempat tidak tersedia");
            }
            public AppResult<List<PlaceRef>> search(String q,int limit){
                return AppResult.success(Collections.singletonList(synthetic));
            }
        }
        ;
        String link=CommunityLinks.place(lookup.search("Indomaret",10).getData().get(0).getPlaceId());
        AppResult<PlaceRef> found=lookup.findById(CommunityLinks.parsePlace(link));
        assertEquals(AppResult.State.SUCCESS,found.getState());
        assertEquals(DataProvenance.FIXTURE,found.getData().getProvenance());
        assertTrue(found.getData().hasCoordinates());
        assertEquals(AppResult.State.EMPTY,lookup.findById("place_missing").getState());
    }
}
