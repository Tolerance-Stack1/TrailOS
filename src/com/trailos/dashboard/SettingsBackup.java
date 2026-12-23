package com.trailos.dashboard;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** User-chosen Storage Access Framework file; never uploads or reads arbitrary paths. */
final class SettingsBackup {
    private static final int EXPORT=1001,IMPORT=1002;
    private final MainActivity a;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private boolean busy;
    private static final String SCOPE="Includes appearance, dashboard/startup/navigation preferences and favorites. Favorites contain names and coordinates in plain text. Keep the file private. API key, recent destinations, trip recordings, permissions and offline map files/selections are excluded.";
    SettingsBackup(MainActivity a){this.a=a;}
    void close(){closed=true;worker.shutdownNow();}
    void exportSettings(){
        if(busy){a.warn("Backup operation already in progress.");return;}
        new AlertDialog.Builder(a).setTitle("Export settings & favorites").setMessage(SCOPE).setNegativeButton("Cancel",null).setPositiveButton("Choose file",(d,w)->choose(EXPORT)).show();
    }
    void importSettings(){
        if(busy||!a.canRestoreSettings())return;
        new AlertDialog.Builder(a).setTitle("Restore settings & favorites").setMessage(SCOPE+"\n\nYou will review the file before replacing settings and favorites.").setNegativeButton("Cancel",null).setPositiveButton("Choose file",(d,w)->choose(IMPORT)).show();
    }
    private void choose(int request){
        try{Intent i=new Intent(request==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(request==EXPORT?"application/json":"*/*");
            if(request==EXPORT)i.putExtra(Intent.EXTRA_TITLE,"TrailOS-settings.json");a.startActivityForResult(i,request);
        }catch(Exception e){a.warn("File picker unavailable.");}
    }
    boolean onResult(int req,int result,Intent data){
        if(req!=EXPORT&&req!=IMPORT)return false;
        if(closed||busy||result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();busy=true;
        if(req==EXPORT){
            final byte[] bytes;
            try{bytes=SettingsArchive.encode(a.getPreferences(0).getAll()).getBytes(StandardCharsets.UTF_8);if(bytes.length>SettingsArchive.LIMIT)throw new IOException();}
            catch(Exception e){busy=false;a.warn("Could not prepare settings backup.");return true;}
            worker.execute(()->{
                boolean ok=false;try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException();out.write(bytes);out.flush();ok=true;}catch(Exception ignored){}
                final boolean written=ok;main.post(()->{busy=false;if(!closed)a.warn(written?"Settings and favorites exported.":"Backup write failed; file may be incomplete.");});
            });
        }else worker.execute(()->{
            try(InputStream in=a.getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int read;
                while((read=in.read(buf))!=-1){if(out.size()+read>SettingsArchive.LIMIT)throw new IOException("Too large");out.write(buf,0,read);}
                Map<String,Object> values=SettingsArchive.decode(out.toString("UTF-8"));
                int favorites=SettingsArchive.favoriteCount(values);main.post(()->{busy=false;if(!closed)review(values,favorites);});
            }catch(Exception e){main.post(()->{busy=false;if(!closed)a.warn("Invalid or unreadable TrailOS backup. Nothing restored.");});}
        });
        return true;
    }
    private void review(Map<String,Object> values,int favorites){
        if(a.isFinishing()||!a.canRestoreSettings())return;
        String count=favorites<0?"Favorites unchanged.":"Replace saved favorites with "+favorites+" from backup.";
        new AlertDialog.Builder(a).setTitle("Confirm settings restore").setMessage("Restore "+(values.size()-(favorites<0?0:1))+" stored preferences. "+count+"\n\nOther data stays on this device. TrailOS will reload; no Android permission will be granted.").setNegativeButton("Cancel",null).setPositiveButton("Restore & reload",(d,w)->{
            if(!a.canRestoreSettings())return;
            SharedPreferences.Editor e=a.getPreferences(0).edit();
            for(Map.Entry<String,Object> item:values.entrySet()){
                Object v=item.getValue();if(v instanceof Boolean)e.putBoolean(item.getKey(),(Boolean)v);else if(v instanceof Integer)e.putInt(item.getKey(),(Integer)v);else if(v instanceof String)e.putString(item.getKey(),(String)v);
            }
            if(e.commit())a.reloadAfterRestore();else a.warn("Storage write failed. Check settings before retrying.");
        }).show();
    }
}
