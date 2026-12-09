package com.example.julang.rework.community;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.server.BackendEndpointConfig;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
/** Call on a worker. TLS is platform verified; redirects and response sizes are bounded. */
public final class HttpCommunityApi implements CommunityApi {
    private final BackendEndpointConfig endpoint;
    private final AuthSessionManager sessions;
    public HttpCommunityApi(BackendEndpointConfig endpoint,AuthSessionManager sessions){
        this.endpoint=endpoint;
        this.sessions=sessions;
    }
    private boolean same(String account,String session){
        return !sessions.getCurrentSession().isGuest()&&account.equals(sessions.getCurrentAccountRef().getUserId())&&session.equals(sessions.getCurrentAccountRef().getSessionContextId());
    }
    @Override public Response request(String account,String session,String method,String path,String json,String operationId){
        boolean guestPublicRead = "guest_local".equals(account) && "GET".equalsIgnoreCase(method) && path != null && path.startsWith("/public/");
        String bearer = null;
        if(!guestPublicRead){
            if(!same(account,session))return new Response(401,"");
            AppResult<String> token=sessions.ensureFreshAccessToken(System.currentTimeMillis());
            if(token.getState()!=AppResult.State.SUCCESS)return new Response(token.getState()==AppResult.State.UNAUTHORIZED?401:0,"");
            if(!same(account,session))return new Response(401,"");
            bearer = token.getData();
        }
        HttpURLConnection connection=null;
        try {
            java.net.URI relative=java.net.URI.create(path);
            String route=relative.getRawPath();
            if(!route.startsWith("/")||route.contains("..")||relative.getRawAuthority()!=null||relative.getRawFragment()!=null||path.contains("\\")||path.contains("\r")||path.contains("\n"))throw new IllegalArgumentException("Invalid path");
            String wireMethod=CommunityRules.wireMethod(method);
            String wirePath=path;
            boolean sendBody=json!=null;
            // Android's platform HttpURLConnection rejects output streams on HTTP DELETE with ProtocolException.
            if("DELETE".equalsIgnoreCase(wireMethod)&&json!=null){
                sendBody=false;
                try{
                    com.google.gson.JsonObject parsed=com.google.gson.JsonParser.parseString(json).getAsJsonObject();
                    if(parsed.has("revision")){
                        wirePath+=(wirePath.contains("?")?"&":"?")+"revision="+parsed.get("revision").getAsInt();
                    }
                }catch(RuntimeException ignored){}
            }
            connection=(HttpURLConnection)new URL(endpoint.endpointUrl("/api/v1/community")+wirePath).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod(wireMethod);
            if(bearer!=null)connection.setRequestProperty("Authorization","Bearer "+bearer);
            connection.setRequestProperty("Accept","application/json");
            if(operationId!=null)connection.setRequestProperty("Idempotency-Key",operationId);
            if(sendBody){
                byte[] body=json.getBytes(StandardCharsets.UTF_8);
                if(body.length>8192)throw new IllegalArgumentException("Payload terlalu besar");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json");
                connection.setFixedLengthStreamingMode(body.length);
                try(java.io.OutputStream stream=connection.getOutputStream()){
                    stream.write(body);
                }
            }
            int status=connection.getResponseCode();
            if(status>=300&&status<400)return new Response(400,"");
            InputStream input=status<400?connection.getInputStream():connection.getErrorStream();
            if(input==null)return new Response(status,"");
            try(InputStream stream=input;ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];
                int n;
                while((n=stream.read(buffer))!=-1){
                    if(bytes.size()+n>262144)throw new IllegalArgumentException("Respons terlalu besar");
                    bytes.write(buffer,0,n);
                }
                return new Response(status,bytes.toString(StandardCharsets.UTF_8.name()));
            }
        }
        catch(java.io.IOException e){
            return new Response(0,"");
        }
        finally{
            if(connection!=null)connection.disconnect();
        }
    }

    public Response uploadMedia(String account, String session, String mime, byte[] payload) {
        if (!same(account, session)) return new Response(401, "");
        AppResult<String> token = sessions.ensureFreshAccessToken(System.currentTimeMillis());
        if (token.getState() != AppResult.State.SUCCESS) {
            return new Response(token.getState() == AppResult.State.UNAUTHORIZED ? 401 : 0, "");
        }
        if (payload == null || payload.length == 0 || payload.length > 2 * 1024 * 1024) {
            return new Response(400, "");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint.endpointUrl("/api/v1/community") + "/media").openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(12000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Authorization", "Bearer " + token.getData());
            connection.setRequestProperty("Content-Type", mime);
            connection.setRequestProperty("Accept", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(payload.length);
            try (java.io.OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }
            int status = connection.getResponseCode();
            InputStream input = status < 400 ? connection.getInputStream() : connection.getErrorStream();
            if (input == null) return new Response(status, "");
            try (InputStream stream = input; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = stream.read(buf)) != -1) {
                    if (bytes.size() + n > 65536) throw new IllegalArgumentException("Respons terlalu besar");
                    bytes.write(buf, 0, n);
                }
                return new Response(status, bytes.toString(StandardCharsets.UTF_8.name()));
            }
        } catch (java.io.IOException e) {
            return new Response(0, "");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public byte[] downloadRelativeImage(String relativePath) {
        if (relativePath == null || !relativePath.matches("^/api/v1/community/media/[a-z][a-z0-9_-]{1,63}$")) {
            return null;
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint.getBaseUrl() + relativePath).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod("GET");
            if (connection.getResponseCode() != 200) return null;
            try (InputStream stream = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = stream.read(buf)) != -1) {
                    if (out.size() + n > 2 * 1024 * 1024) return null;
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        } catch (java.io.IOException e) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public Response fetchPublicUser(String userId) {
        if (userId == null || !userId.matches("^[a-z][a-z0-9_-]{1,63}$")) {
            return new Response(400, "");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint.getBaseUrl() + "/api/v1/users/" + userId).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod("GET");
            if (!sessions.getCurrentSession().isGuest()) {
                AppResult<String> token = sessions.ensureFreshAccessToken(System.currentTimeMillis());
                if (token.getState() == AppResult.State.SUCCESS && token.getData() != null) {
                    connection.setRequestProperty("Authorization", "Bearer " + token.getData());
                }
            }
            int status = connection.getResponseCode();
            InputStream input = status < 400 ? connection.getInputStream() : connection.getErrorStream();
            if (input == null) return new Response(status, "");
            try (InputStream stream = input; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = stream.read(buf)) != -1) {
                    if (bytes.size() + n > 65536) return new Response(500, "");
                    bytes.write(buf, 0, n);
                }
                return new Response(status, bytes.toString(StandardCharsets.UTF_8.name()));
            }
        } catch (java.io.IOException e) {
            return new Response(0, "");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
