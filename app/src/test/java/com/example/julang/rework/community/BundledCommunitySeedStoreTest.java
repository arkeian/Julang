package com.example.julang.rework.community;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class BundledCommunitySeedStoreTest {

    @Test
    public void offlineCommunityNeverFabricatesFakeSeedPosts() {
        CommunityMediaApi offlineLive = new CommunityMediaApi() {
            @Override
            public Response request(String account, String session, String method, String path, String json, String operationId) {
                return new Response(0, "");
            }

            @Override
            public Response uploadMedia(String account, String session, String mime, byte[] payload) {
                return new Response(0, "");
            }

            @Override
            public byte[] downloadRelativeImage(String relativePath) {
                return null;
            }

            @Override
            public Response fetchPublicUser(String userId) {
                return new Response(0, "");
            }
        };

        SeededFallbackCommunityApi wrapper = new SeededFallbackCommunityApi(offlineLive, null);
        CommunityApi.Response feed = wrapper.request("guest_local", null, "GET", "/public/threads?order=NEWEST", null, null);
        assertEquals(0, feed.status);
        assertEquals("", feed.json);

        CommunityApi.Response user = wrapper.fetchPublicUser("user_demo");
        assertEquals(0, user.status);
        assertNull(BundledCommunitySeedStore.fromAssets(null));
    }
}
