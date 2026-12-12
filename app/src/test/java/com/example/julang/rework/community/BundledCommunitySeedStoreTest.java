package com.example.julang.rework.community;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.util.HashSet;
import java.util.Set;

public class BundledCommunitySeedStoreTest {

    private static CommunityMediaApi stubLive(int status, String body) {
        return new CommunityMediaApi() {
            @Override
            public Response request(String account, String session, String method, String path, String json, String operationId) {
                return new Response(status, body);
            }

            @Override
            public Response uploadMedia(String account, String session, String mime, byte[] payload) {
                return new Response(status, body);
            }

            @Override
            public byte[] downloadRelativeImage(String relativePath) {
                return null;
            }

            @Override
            public Response fetchPublicUser(String userId) {
                return new Response(status, body);
            }
        };
    }

    private static BundledCommunitySeedStore loadBundledSeedAsset() throws Exception {
        File[] candidates = new File[]{
                new File("src/main/assets/rework/community/community_seed_v1.json"),
                new File("app/src/main/assets/rework/community/community_seed_v1.json")
        };
        for (File f : candidates) {
            if (f.exists()) {
                try (FileInputStream in = new FileInputStream(f)) {
                    BundledCommunitySeedStore store = BundledCommunitySeedStore.fromInputStream(in);
                    assertNotNull(store);
                    return store;
                }
            }
        }
        throw new AssertionError("Could not locate community_seed_v1.json asset for test");
    }

    @Test
    public void nullSeedStorePreservesOfflineBehavior() {
        assertNull(BundledCommunitySeedStore.fromAssets(null));
        SeededFallbackCommunityApi wrapper = new SeededFallbackCommunityApi(stubLive(0, ""), null);

        CommunityApi.Response feed = wrapper.request("guest_local", null, "GET", "/public/threads?order=NEWEST", null, null);
        assertEquals(0, feed.status);
        assertEquals("", feed.json);

        CommunityApi.Response user = wrapper.fetchPublicUser("u_seed_01");
        assertEquals(0, user.status);
    }

    @Test
    public void unreachableBackendFallsBackToBundledMultiAccountPostsAndComments() throws Exception {
        BundledCommunitySeedStore store = loadBundledSeedAsset();
        SeededFallbackCommunityApi api = new SeededFallbackCommunityApi(stubLive(0, ""), store);
        CommunityRepository repo = new CommunityRepository(
                () -> null,
                api,
                new CommunityRepositoryTest.Storage());

        CommunityRepository.Result<CommunityModels.Page> page1 =
                repo.feed("", "", null, "", false, null, "NEWEST");
        assertEquals("SUCCESS", page1.state);
        assertNotNull(page1.data);
        assertEquals(20, page1.data.items.size());
        assertNotNull(page1.data.nextCursor);

        Set<String> distinctAuthors = new HashSet<>();
        for (CommunityModels.Content item : page1.data.items) {
            assertNotNull(item.authorDisplayName);
            assertFalse(item.authorDisplayName.trim().isEmpty());
            distinctAuthors.add(item.authorUserId);
        }
        assertTrue("Expected posts from multiple distinct dummy accounts", distinctAuthors.size() >= 5);

        // Pagination
        CommunityRepository.Result<CommunityModels.Page> page2 =
                repo.feed("", "", null, "", false, page1.data.nextCursor, "NEWEST");
        assertEquals("SUCCESS", page2.state);
        assertNotNull(page2.data);
        assertEquals(20, page2.data.items.size());
        assertFalse(page1.data.items.get(0).id.equals(page2.data.items.get(0).id));

        // Filter by place and search query
        CommunityRepository.Result<CommunityModels.Page> borobudur =
                repo.feed("Borobudur", "", "borobudur", "", false, null, "BEST");
        assertEquals("SUCCESS", borobudur.state);
        assertNotNull(borobudur.data);
        assertFalse(borobudur.data.items.isEmpty());
        for (CommunityModels.Content item : borobudur.data.items) {
            assertTrue(item.placeIds.contains("borobudur"));
        }

        // Thread detail & comments
        String threadId = "t_seed_001";
        CommunityRepository.Result<CommunityModels.Content> detail = repo.detail(threadId);
        assertEquals("SUCCESS", detail.state);
        assertNotNull(detail.data);
        assertEquals(threadId, detail.data.id);
        assertTrue(detail.data.commentCount > 0);

        CommunityRepository.Result<CommunityModels.Page> comments = repo.comments(threadId, null);
        assertEquals("SUCCESS", comments.state);
        assertNotNull(comments.data);
        assertFalse(comments.data.items.isEmpty());
        for (CommunityModels.Content c : comments.data.items) {
            assertEquals(threadId, c.threadId);
            assertFalse("Top-level comment parentId should not equal threadId", threadId.equals(c.parentId));
        }

        // Author public profile by ID and username
        CommunityRepository.Result<CommunityModels.PublicProfile> byId = repo.publicProfile("u_seed_01");
        assertEquals("SUCCESS", byId.state);
        assertNotNull(byId.data);
        assertEquals("Raka Pratama", byId.data.displayName);
        assertEquals("raka_pratama", byId.data.username);

        CommunityRepository.Result<CommunityModels.PublicProfile> byUsername = repo.publicProfile("raka_pratama");
        assertEquals("SUCCESS", byUsername.state);
        assertNotNull(byUsername.data);
        assertEquals("u_seed_01", byUsername.data.userId);
    }

    @Test
    public void liveResponsesAndWriteRequestsAreNeverMaskedBySeedFallback() throws Exception {
        BundledCommunitySeedStore store = loadBundledSeedAsset();

        // Live 200 wins over seed
        String emptyOk = CommunityRepositoryTest.envelope("{\"items\":[],\"nextCursor\":null}");
        SeededFallbackCommunityApi liveOkApi = new SeededFallbackCommunityApi(stubLive(200, emptyOk), store);
        CommunityApi.Response liveRes = liveOkApi.request("guest_local", null, "GET", "/public/threads?order=NEWEST", null, null);
        assertEquals(200, liveRes.status);
        assertEquals(emptyOk, liveRes.json);

        // Live 401 is preserved
        SeededFallbackCommunityApi unauthApi = new SeededFallbackCommunityApi(stubLive(401, ""), store);
        CommunityApi.Response unauthRes = unauthApi.request("u_alice", "sess_a", "GET", "/threads?order=NEWEST", null, null);
        assertEquals(401, unauthRes.status);

        // Mutations when offline stay status 0 (never faked)
        SeededFallbackCommunityApi offlineApi = new SeededFallbackCommunityApi(stubLive(0, ""), store);
        CommunityApi.Response writeRes = offlineApi.request("u_alice", "sess_a", "POST", "/threads", "{}", "op_123456");
        assertEquals(0, writeRes.status);
    }
}
