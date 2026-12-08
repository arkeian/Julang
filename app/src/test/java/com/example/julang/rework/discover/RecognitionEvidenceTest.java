package com.example.julang.rework.discover;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class RecognitionEvidenceTest {
    @Test public void labelsNeverConfirmPlaceEvenWithStrongConfidence() {
        RecognitionEvidence e = new RecognitionEvidence(Arrays.asList(new RecognitionEvidence.Label("Temple", .99f)), "borobudur", false);
        assertNull(e.confirmedPlaceId);
        assertEquals("borobudur", e.contextPlaceId);
        assertEquals(.99f,e.labels.get(0).confidence,.0001f);
        assertFalse(e.demo);
    }
    @Test public void emptyAndInvalidLabelsDoNotManufactureConfidence() {
        RecognitionEvidence e = new RecognitionEvidence(Collections.emptyList(), null, true);
        assertTrue(e.demo);
        assertTrue(e.labels.isEmpty());
        assertNull(e.confirmedPlaceId);
        assertThrows(IllegalArgumentException.class, () -> new RecognitionEvidence.Label("Temple", Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new RecognitionEvidence.Label("Temple", 1.1f));
    }
}
