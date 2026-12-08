package com.example.julang.rework.discover;
import com.example.julang.rework.core.contracts.ContractIds;
import java.util.*;

/** A general image label score is never a landmark identity probability. */
public final class RecognitionEvidence {
    public static final class Label {
        public final String text;
        public final float confidence;
        public Label(String text, float confidence) {
            this.text=ContractIds.requireNonBlank("label",text);
            if(!Float.isFinite(confidence)||confidence<0||confidence>1) throw new IllegalArgumentException("Invalid label confidence");
            this.confidence=confidence;
        }
    }
    public final List<Label> labels;
    public final String confirmedPlaceId = null;
    public final String contextPlaceId;
    public final boolean demo;
    public RecognitionEvidence(List<Label> labels,String contextPlaceId,boolean demo) {
        List<Label> copy=new ArrayList<>(labels);copy.sort((a,b)->Float.compare(b.confidence,a.confidence));
        this.labels=Collections.unmodifiableList(copy);
        this.contextPlaceId=contextPlaceId==null?null:ContractIds.requireValidId("contextPlaceId",contextPlaceId);
        this.demo=demo;
    }
}
