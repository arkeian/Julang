package com.example.julang.rework.community;
/** Transport never receives an author from a command. Identity comes from W03. */
public interface CommunityApi {
    final class Response {
        public final int status;
        public final String json;
        public Response(int status,String json){
            this.status=status;
            this.json=json;
        }
    }
    Response request(String account,String session,String method,String path,String json,String operationId);
}
