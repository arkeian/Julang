package com.example.julang.rework.community;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;
import java.net.URI;
public final class CommunityLinks {
    private CommunityLinks(){
    }
    public static String place(String id){
        return ReworkDeepLink.toPlace(ReworkTab.DISCOVER,ContractIds.requireValidId("place",id)).toUriString();
    }
    public static String parsePlace(String raw){
        if(raw==null||raw.contains("%"))throw new IllegalArgumentException("Tautan tidak valid");
        ReworkDeepLink link=ReworkDeepLink.parse(raw);
        if(link.getTab()!=ReworkTab.DISCOVER||link.getPlaceId()==null||link.getTargetId()!=null)throw new IllegalArgumentException("Tautan tempat tidak valid");
        return link.getPlaceId();
    }
    public static String[] parseThread(String raw){
        URI uri=URI.create(raw);
        if(!"julang".equals(uri.getScheme())||!"community".equals(uri.getHost())||uri.getRawQuery()!=null||uri.getRawFragment()!=null||uri.getRawUserInfo()!=null||uri.getPort()!=-1||raw.contains("%"))throw new IllegalArgumentException("Tautan diskusi tidak valid");
        String[] segments=uri.getPath().split("/",-1);
        if(segments.length<3||segments.length>4||!"thread".equals(segments[1]))throw new IllegalArgumentException("Tautan diskusi tidak valid");
        String thread=ContractIds.requireValidId("thread",segments[2]);
        String comment=segments.length==4?ContractIds.requireValidId("comment",segments[3]):null;
        return new String[]{
            thread,comment
        }
        ;
    }
}
