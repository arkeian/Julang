package com.example.julang.rework.places;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Call on a worker; shared by map, discovery, discussion and AI. Bundled catalog is public. */
public final class AndroidPlaceDirectory {
    private static CanonicalPlaceRepository cached;
    private AndroidPlaceDirectory() { }
    public static synchronized CanonicalPlaceRepository load(Context context) throws IOException {
        if(cached==null) {
            try(InputStream in=context.getApplicationContext().getAssets().open("culture_places.json");
                ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1) { out.write(b,0,n);if(out.size()>1024*1024) throw new IOException("Catalog too large"); }
                cached=CanonicalPlaceRepository.fromLegacyJson(out.toString(StandardCharsets.UTF_8.name()));
            }
        }
        return cached;
    }
}
