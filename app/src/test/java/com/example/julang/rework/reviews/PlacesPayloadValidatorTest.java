package com.example.julang.rework.reviews;
import com.google.gson.*;
import org.junit.Test;
import static org.junit.Assert.*;
public final class PlacesPayloadValidatorTest {
    private JsonObject json(String s){return JsonParser.parseString(s).getAsJsonObject();}
    @Test public void emptyPageUsesNullAverageAndRejectsMissingOrFakedValues(){
        PlacesPayloadValidator.reviews(json("{\"reviews\":[],\"aggregate\":{\"reviewCount\":0,\"averageRating\":null}}"));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{}")));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":[],\"aggregate\":{\"reviewCount\":0,\"averageRating\":4.9}}")));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":[],\"aggregate\":{\"reviewCount\":2,\"averageRating\":null}}")));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":[],\"aggregate\":{\"reviewCount\":0.5,\"averageRating\":2}}")));
    }
    @Test public void invalidIdentityAndOldModerationEnumsNeverReachRenderer(){
        String valid="{\"reviewId\":\"review_a\",\"placeId\":\"borobudur\",\"authorUserId\":\"user_a\",\"rating\":5,\"comment\":null,\"createdAtEpochMs\":0,\"moderationState\":\"ACTIVE\"}";
        PlacesPayloadValidator.review(json(valid));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.review(json(valid.replace("ACTIVE","VISIBLE"))));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.review(json(valid.replace("borobudur","../bad"))));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.review(json(valid.replace("\"rating\":5","\"rating\":5.5"))));
    }
    @Test public void thumbnailBoundsAreCheckedBeforeAndroidDecodesPixels(){
        byte[] png=new byte[33];byte[] magic={(byte)137,80,78,71,13,10,26,10};System.arraycopy(magic,0,png,0,8);
        java.nio.ByteBuffer h=java.nio.ByteBuffer.wrap(png);h.putInt(8,13);h.putInt(12,0x49484452);h.putInt(16,160);h.putInt(20,80);
        assertTrue(PlacesPayloadValidator.boundedThumbnail(png));
        h.putInt(16,Integer.MAX_VALUE);assertFalse(PlacesPayloadValidator.boundedThumbnail(png));
        assertFalse(PlacesPayloadValidator.boundedThumbnail(new byte[12]));
    }
    @Test public void aggregateRejectsNumericStringsAndContradictoryVisibleRows(){
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":[],\"aggregate\":{\"reviewCount\":1,\"averageRating\":\"4.5\"}}")));
        String row="{\"reviewId\":\"review_a\",\"placeId\":\"borobudur\",\"authorUserId\":\"user_a\",\"rating\":5,\"comment\":null,\"createdAtEpochMs\":0,\"moderationState\":\"ACTIVE\"}";
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":["+row+"],\"aggregate\":{\"reviewCount\":0,\"averageRating\":null}}")));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":["+row+","+row+"],\"aggregate\":{\"reviewCount\":2,\"averageRating\":5}}")));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(json("{\"reviews\":["+row.replace("ACTIVE","HIDDEN")+"],\"aggregate\":{\"reviewCount\":1,\"averageRating\":5}}")));
    }
    @Test public void ownReviewAndSavedReviewMustMatchRequestedPlaceAndAccount(){
        JsonObject row=json("{\"reviewId\":\"review_a\",\"placeId\":\"borobudur\",\"authorUserId\":\"user_a\",\"rating\":5,\"comment\":null,\"createdAtEpochMs\":0,\"moderationState\":\"HIDDEN\"}");
        JsonObject data=new JsonObject();data.add("review",row);
        PlacesPayloadValidator.mine(data,"borobudur","user_a");
        PlacesPayloadValidator.savedReview(data,"borobudur","user_a");
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.mine(data,"prambanan","user_a"));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.mine(data,"borobudur","user_b"));
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.savedReview(data,"borobudur","user_b"));
        row.addProperty("moderationState","ACTIVE");
        JsonObject page=new JsonObject();JsonArray rows=new JsonArray();rows.add(row);page.add("reviews",rows);
        page.add("aggregate",json("{\"reviewCount\":1,\"averageRating\":5}"));
        PlacesPayloadValidator.reviews(page,"borobudur");
        assertThrows(RuntimeException.class,()->PlacesPayloadValidator.reviews(page,"prambanan"));
    }
    @Test public void deletionRequiresExplicitBooleanConfirmation(){
        PlacesPayloadValidator.deleted(json("{\"deleted\":true}"));
        for(String invalid:new String[]{"{}","{\"deleted\":false}","{\"deleted\":\"true\"}"})
            assertThrows(RuntimeException.class,()->PlacesPayloadValidator.deleted(json(invalid)));
    }
}
