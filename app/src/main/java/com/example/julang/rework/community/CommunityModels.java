package com.example.julang.rework.community;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.ThreadRef;
import java.util.ArrayList;
import java.util.List;
public final class CommunityModels {
    private CommunityModels(){
    }
    public static final class Content {
        public String id,threadId,parentId,authorUserId,authorDisplayName,title,body,kind,community,visibility,state,approval;
        public int revision,score,myVote;
        public boolean saved;
        public long createdAtEpochMs,updatedAtEpochMs;
        public List<String> placeIds=new ArrayList<>(),mediaIds=new ArrayList<>();
        public void validate(){
            ContractIds.requireValidId("content",id);
            ContractIds.requireValidId("thread",threadId);
            ContractIds.requireValidId("author",authorUserId);
            if(parentId!=null)ContractIds.requireValidId("parent",parentId);
            ContractIds.requireValidId("community",community);
            if(title==null||title.length()>160||body==null||body.length()>4000||placeIds==null||placeIds.size()>3||mediaIds==null||mediaIds.size()>3||revision<1||createdAtEpochMs<0||updatedAtEpochMs<createdAtEpochMs)throw new IllegalArgumentException("Respons diskusi tidak valid");
            if(!"ACTIVE".equals(state)||!"APPROVED".equals(approval))throw new IllegalArgumentException("Diskusi tidak tersedia");
            CommunityRules.text(body,4000);
            if(!title.isEmpty())CommunityRules.text(title,160);
            ThreadRef.Visibility.valueOf(visibility);
            for(String place:placeIds)ContractIds.requireValidId("place",place);
            for(String media:mediaIds)ContractIds.requireValidId("media",media);
        }
    }
    public static final class Page {
        public List<Content> items=new ArrayList<>();
        public String nextCursor;
        public void validate(){
            if(items==null||items.size()>20||nextCursor!=null&&!nextCursor.matches("[0-9]{1,16}"))throw new IllegalArgumentException("Halaman tidak valid");
            for(Content c:items)c.validate();
        }
    }
    public static final class Pending {
        public String operationId,method,path,json,state;
        public long nextAttempt;
    }
}
