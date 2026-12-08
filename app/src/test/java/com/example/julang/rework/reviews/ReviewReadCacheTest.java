package com.example.julang.rework.reviews;
import com.google.gson.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReviewReadCacheTest {
    @Test public void switchPurgesCacheAndRejectsInFlightFormerAccountResults() {
        ReviewReadCache c = new ReviewReadCache();
        long a = c.switchAccount("user_a");
        JsonObject obj = new JsonObject(); obj.addProperty("value", "public review");
        c.put("user_a",a,"borobudur",obj,100);
        assertNotNull(c.get("user_a","borobudur",200));
        c.switchAccount("user_b");
        c.put("user_a",a,"borobudur",obj,300);
        assertNull(c.get("user_a","borobudur",400));
        assertNull(c.get("user_b","borobudur",400));
    }
    @Test public void oldDataExpiresAndReturnedDataCannotMutateCache() {
        ReviewReadCache c=new ReviewReadCache();long g=c.switchAccount("guest_local");
        JsonObject o=new JsonObject();o.addProperty("value",1);c.put("guest_local",g,"borobudur",o,100);
        c.get("guest_local","borobudur",101).addProperty("value",2);
        assertEquals(1,c.get("guest_local","borobudur",102).get("value").getAsInt());
        assertNull(c.get("guest_local","borobudur",100+ReviewReadCache.MAX_AGE_MS+1));
    }
}
