package app.tsps.mobile;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Node runs in a separate app process: upstream process.exit cannot kill the WebView. */
public final class WorldService extends Service {
    private static native int runNode(String directory,String entry,String session);
    private boolean started=false;
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(started||intent==null)return START_NOT_STICKY;
        final String session=intent.getStringExtra("session");
        if(session==null||!session.matches("[a-f0-9-]{36}")){stopSelf();return START_NOT_STICKY;}
        started=true;
        new Thread(()->{
            File root=new File(getFilesDir(),"world");
            try {
                System.loadLibrary("tspsnode");
                int result=runNode(root.getAbsolutePath(),new File(root,"offline-entry.cjs").getAbsolutePath(),session);
                if(result!=0)writeError(root,session,"Node exited with code "+result);
            }catch(Throwable e){writeError(root,session,e.toString());}
            finally{stopSelf();android.os.Process.killProcess(android.os.Process.myPid());}
        },"tsps-world").start();
        return START_NOT_STICKY;
    }
    private void writeError(File root,String session,String message){try{
        JSONObject j=new JSONObject();j.put("session",session);j.put("state","error");j.put("message",message);
        Files.write(new File(root,"offline-status.json").toPath(),j.toString().getBytes(StandardCharsets.UTF_8));
    }catch(Exception ignored){}}
}
