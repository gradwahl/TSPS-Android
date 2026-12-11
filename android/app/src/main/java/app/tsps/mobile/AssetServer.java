package app.tsps.mobile;

import android.content.res.AssetManager;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;

/** Serves only the build's explicit asset inventory on loopback, including cache byte ranges. */
final class AssetServer extends NanoHTTPD {
    private final AssetManager assets;
    private final Map<String,Long> sizes = new HashMap<>();
    private final int port;
    private final File world;
    AssetServer(AssetManager assets, int port, File world) throws Exception {
        super("127.0.0.1", port); this.assets = assets; this.port = port; this.world = world;
        try (InputStream in = assets.open("asset-index.json"); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192]; for (int n; (n = in.read(b)) != -1;) out.write(b,0,n);
            JSONObject j = new JSONObject(out.toString("UTF-8"));
            for (Iterator<String> it = j.keys(); it.hasNext();) { String k = it.next(); sizes.put(k, j.getLong(k)); }
        }
        if (!sizes.containsKey("index.html") || !sizes.containsKey("caches/caches.json")) throw new IOException("Client or cache is missing");
    }
    @Override protected boolean useGzipWhenAccepted(Response r) { return false; }
    private Response headers(Response r) {
        r.addHeader("Cross-Origin-Opener-Policy", "same-origin");
        r.addHeader("Cross-Origin-Embedder-Policy", "require-corp");
        r.addHeader("Cross-Origin-Resource-Policy", "same-origin");
        r.addHeader("X-Content-Type-Options", "nosniff");
        r.addHeader("Cache-Control", "no-store");
        r.addHeader("Content-Security-Policy", "connect-src 'self' ws://127.0.0.1:43594 http://127.0.0.1:43594 blob: data:");
        return r;
    }
    private Response err(Response.Status s, String t) { return headers(newFixedLengthResponse(s, "text/plain", t)); }
    private Response invalidRange(long size) {
        Response r = err(Response.Status.RANGE_NOT_SATISFIABLE,"Invalid range");
        r.addHeader("Content-Range","bytes */"+size); return r;
    }
    @Override public Response serve(IHTTPSession req) {
        String host = req.getHeaders().get("host");
        if (!("127.0.0.1:"+port).equals(host)) return err(Response.Status.FORBIDDEN,"Invalid host");
        if (req.getMethod() != Method.GET && req.getMethod() != Method.HEAD) return err(Response.Status.METHOD_NOT_ALLOWED,"GET/HEAD only");
        String path = req.getUri();
        if (path == null || !path.startsWith("/") || path.contains("\\") || path.indexOf(0) >= 0) return err(Response.Status.NOT_FOUND,"Not found");
        path = path.substring(1);
        if (path.isEmpty()) path = "index.html";
        if (!sizes.containsKey(path)) return err(Response.Status.NOT_FOUND,"Not found");
        long size = sizes.get(path), start=0, end=size-1;
        String range = req.getHeaders().get("range");
        boolean partial = range != null;
        if (partial) {
            Matcher m = Pattern.compile("^bytes=(\\d*)-(\\d*)$").matcher(range);
            if (!m.matches() || (m.group(1).isEmpty() && m.group(2).isEmpty()) || size == 0) return invalidRange(size);
            try {
                if (m.group(1).isEmpty()) { long suffix=Long.parseLong(m.group(2)); if (suffix<=0) return invalidRange(size); start=Math.max(0,size-suffix); }
                else { start=Long.parseLong(m.group(1)); if (!m.group(2).isEmpty()) end=Math.min(end,Long.parseLong(m.group(2))); }
            } catch (NumberFormatException e) { return invalidRange(size); }
            if (start>=size || end<start) return invalidRange(size);
        }
        InputStream in = null;
        try {
            in=path.startsWith("caches/") ? new FileInputStream(new File(world,path)) : assets.open("web/"+path,AssetManager.ACCESS_RANDOM);
            for (long left=start; left>0;) { long n=in.skip(left); if(n<=0){if(in.read()==-1)throw new EOFException(); n=1;} left-=n; }
            Response r=headers(newFixedLengthResponse(partial?Response.Status.PARTIAL_CONTENT:Response.Status.OK,mime(path),in,end-start+1));
            r.addHeader("Accept-Ranges","bytes");
            if (partial) r.addHeader("Content-Range","bytes "+start+"-"+end+"/"+size);
            return r;
        } catch (IOException e) { if(in!=null)try{in.close();}catch(IOException ignored){} return err(Response.Status.INTERNAL_ERROR,"Asset read failed"); }
    }
    private static String mime(String path) {
        String p=path.toLowerCase(Locale.ROOT);
        if(p.endsWith(".html"))return "text/html; charset=utf-8";
        if(p.endsWith(".js")||p.endsWith(".mjs"))return "text/javascript; charset=utf-8";
        if(p.endsWith(".css"))return "text/css";
        if(p.endsWith(".json"))return "application/json";
        if(p.endsWith(".wasm"))return "application/wasm";
        if(p.endsWith(".png"))return "image/png";
        if(p.endsWith(".jpg")||p.endsWith(".jpeg"))return "image/jpeg";
        if(p.endsWith(".svg"))return "image/svg+xml";
        if(p.endsWith(".webp"))return "image/webp";
        if(p.endsWith(".gif"))return "image/gif";
        if(p.endsWith(".ico"))return "image/x-icon";
        if(p.endsWith(".woff2"))return "font/woff2";
        if(p.endsWith(".woff"))return "font/woff";
        if(p.endsWith(".ttf"))return "font/ttf";
        if(p.endsWith(".ogg"))return "audio/ogg";
        if(p.endsWith(".mp3"))return "audio/mpeg";
        if(p.endsWith(".txt"))return "text/plain";
        return "application/octet-stream";
    }
}
