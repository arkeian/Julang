package com.example.julang.rework.reviews;
import org.junit.Test;
import static org.junit.Assert.*;
public final class ReviewDraftTest {
    @Test public void rotationOrProcessSnapshotKeepsPayloadAndRetryKeyForSameAccount() {
        ReviewDraft draft=ReviewDraft.empty("user_a").edited(4,"Cerita belum terkirim");
        ReviewDraft restored=ReviewDraft.restore("user_a",draft.json());
        assertEquals(draft.comment,restored.comment);assertEquals(4,restored.rating);assertEquals(draft.key,restored.key);
        assertEquals(draft.key,restored.edited(4,restored.comment).key);
        assertNotEquals(draft.key,restored.edited(5,restored.comment).key);
    }
    @Test public void foreignMalformedAndOutOfRangeStateIsDiscarded() {
        assertEquals("",ReviewDraft.restore("user_b",ReviewDraft.empty("user_a").edited(5,"Private draft").json()).comment);
        assertEquals(0,ReviewDraft.restore("user_a","{}").rating);
        assertEquals(0,ReviewDraft.restore("user_a","not json").rating);
        assertEquals(0,ReviewDraft.restore("user_a",ReviewDraft.empty("user_a").json().replace("\"rating\":0","\"rating\":99")).rating);
    }
}
