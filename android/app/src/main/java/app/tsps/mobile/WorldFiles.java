package app.tsps.mobile;
import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

/** Extract once into private storage. Never overwrite a saved world during APK updates. */
final class WorldFiles {
    static File prepare(Context context) throws IOException {
        File root=new File(context.getFilesDir(),"world"), stage=new File(context.getFilesDir(),"world-installing");
        String version;
        try(InputStream in=context.getAssets().open("world-version.txt")){version=read(in).trim();}
        File marker=new File(root,".installed-version");
        if(root.exists()){
            if(marker.isFile()&&version.equals(new String(Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).trim()))return root;
            throw new IOException("Existing world belongs to another build. Back up its saves before installing a new world; existing files were not changed.");
        }
        delete(stage);if(!stage.mkdirs())throw new IOException("Cannot create world directory");
        byte[] buffer=new byte[65536];
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(context.getAssets().open("world.zip")))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                File f=new File(stage,e.getName());
                if(!f.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator))throw new IOException("Unsafe payload path");
                if(e.isDirectory()){if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Cannot create "+f);}
                else{if(!f.getParentFile().isDirectory()&&!f.getParentFile().mkdirs())throw new IOException("Cannot create parent");try(OutputStream out=new BufferedOutputStream(new FileOutputStream(f))){for(int n;(n=zip.read(buffer))!=-1;)out.write(buffer,0,n);}}
                zip.closeEntry();
            }
        }catch(IOException e){delete(stage);throw e;}
        for(String f:new String[]{"target.txt","offline-entry.cjs","dist/Server.js","caches/caches.json"})if(!new File(stage,f).isFile()){delete(stage);throw new IOException("Incomplete world: "+f);}
        Files.write(new File(stage,".installed-version").toPath(),version.getBytes(StandardCharsets.UTF_8));
        if(!stage.renameTo(root))throw new IOException("Cannot activate extracted world");
        return root;
    }
    private static String read(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);return out.toString("UTF-8");}
    private static void delete(File f)throws IOException{if(!f.exists())return;if(f.isDirectory()){File[] children=f.listFiles();if(children!=null)for(File child:children)delete(child);}if(!f.delete())throw new IOException("Cannot delete "+f);}
}
