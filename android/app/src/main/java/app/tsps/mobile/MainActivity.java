package app.tsps.mobile;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.net.Uri;
import android.view.View;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.TextView;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final int PORT=17864;
    private static final String ORIGIN="http://127.0.0.1:"+PORT;
    private AssetServer assets;
    private WebView web;
    private File world;
    private String session;
    private volatile boolean destroyed=false;
    private boolean stopping=false;
    private TextView loading;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);immersive();
        loading=new TextView(this);loading.setTextColor(0xffffffff);loading.setTextSize(20);loading.setGravity(android.view.Gravity.CENTER);loading.setText("Preparing your offline world…\nFirst launch extracts the game cache.");setContentView(loading);
        session=UUID.randomUUID().toString();
        new Thread(()->{try{
            world=WorldFiles.prepare(this);
            // If the previous activity was killed while its service lived, reuse its session.
            JSONObject previous=status();
            if(previous!=null&&ready(previous.optString("session")))session=previous.optString("session");
            else {
                Files.deleteIfExists(new File(world,"offline-stop").toPath());
                Files.deleteIfExists(new File(world,"offline-status.json").toPath());
                Intent i=new Intent(this,WorldService.class);i.putExtra("session",session);
                if(destroyed)return;
                runOnUiThread(()->{if(!destroyed){loading.setText("Starting the local game server…");startService(i);}});
            }
            long deadline=android.os.SystemClock.elapsedRealtime()+240000;
            while(!destroyed&&android.os.SystemClock.elapsedRealtime()<deadline){
                if(ready(session)){runOnUiThread(()->{if(!destroyed)showGame();});return;}
                JSONObject j=status();if(j!=null&&session.equals(j.optString("session"))&&"error".equals(j.optString("state")))throw new IOException(j.optString("message"));
                Thread.sleep(500);
            }
            if(!destroyed)throw new IOException("Server did not start. Check free storage/RAM and the private world/logs/server.log file.");
        }catch(Exception e){if(!destroyed)runOnUiThread(()->failure(e.toString()));}},"world-startup").start();
    }
    private JSONObject status(){try{return new JSONObject(new String(Files.readAllBytes(new File(world,"offline-status.json").toPath()),StandardCharsets.UTF_8));}catch(Exception e){return null;}}
    private boolean ready(String id){if(id==null||!id.matches("[a-f0-9-]{36}"))return false;HttpURLConnection c=null;try{
        c=(HttpURLConnection)new URL("http://127.0.0.1:43594/__offline_ready").openConnection(Proxy.NO_PROXY);c.setConnectTimeout(400);c.setReadTimeout(400);
        try(InputStream in=c.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[64];for(int n;(n=in.read(b))!=-1;){out.write(b,0,n);if(out.size()>64)return false;}return id.equals(out.toString("UTF-8"));}
    }catch(Exception e){return false;}finally{if(c!=null)c.disconnect();}}
    private void showGame(){try{
        assets=new AssetServer(getAssets(),PORT,world);assets.start(10000,true);
        web=new WebView(this);web.setBackgroundColor(0xff000000);WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setMediaPlaybackRequiresUserGesture(true);
        web.setWebChromeClient(new WebChromeClient());web.setWebViewClient(new WebViewClient(){
            private boolean allowed(Uri u){return "http".equals(u.getScheme())&&"127.0.0.1".equals(u.getHost())&&(u.getPort()==PORT||u.getPort()==43594);}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&(!allowed(r.getUrl())||r.getUrl().getPort()!=PORT);}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){Uri u=r.getUrl();if(("http".equals(u.getScheme())||"https".equals(u.getScheme()))&&!allowed(u))return new WebResourceResponse("text/plain","UTF-8",403,"Offline mode",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));return null;}
        });setContentView(web);web.loadUrl(ORIGIN+"/?mobile=1");
    }catch(Exception e){failure(e.toString());}}
    private void failure(String message){if(destroyed)return;new AlertDialog.Builder(this).setTitle("TSPS offline startup failed").setMessage(message).setPositiveButton("Close",(d,w)->finish()).setCancelable(false).show();}
    @Override public void onBackPressed(){if(stopping)return;if(world==null||web==null){finish();return;}new AlertDialog.Builder(this).setTitle("Save and exit?").setMessage("The local world will save your progress and stop.").setNegativeButton("Continue playing",null).setPositiveButton("Save and exit",(d,w)->saveExit()).show();}
    private void saveExit(){stopping=true;new Thread(()->{try{
        Files.write(new File(world,"offline-stop").toPath(),session.getBytes(StandardCharsets.UTF_8));
        long deadline=android.os.SystemClock.elapsedRealtime()+45000;
        while(!destroyed&&android.os.SystemClock.elapsedRealtime()<deadline){JSONObject j=status();if(j!=null&&session.equals(j.optString("session"))){String st=j.optString("state");if("saved".equals(st)){runOnUiThread(this::finish);return;}if("save-error".equals(st))throw new IOException(j.optString("message"));}Thread.sleep(250);}throw new IOException("No save confirmation. Keep the app open and retry.");
    }catch(Exception e){if(!destroyed)runOnUiThread(()->{stopping=false;new AlertDialog.Builder(this).setTitle("Save not confirmed").setMessage(e.toString()).setPositiveButton("OK",null).show();});}},"world-save").start();}
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)immersive();}
    @Override protected void onPause(){if(web!=null)web.onPause();super.onPause();}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override protected void onDestroy(){destroyed=true;if(web!=null){web.stopLoading();web.destroy();}if(assets!=null)assets.stop();super.onDestroy();}
}
