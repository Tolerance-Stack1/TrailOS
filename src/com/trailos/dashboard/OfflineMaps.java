package com.trailos.dashboard;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.location.Location;
import android.widget.EditText;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** User-selected Shortbread MBTiles imports through Android scoped storage. */
final class OfflineMaps {
 static final int REQUEST=752;
 private final MainActivity a; private final LiveMapView map; private final SharedPreferences prefs; private final File folder;
 private final Handler main=new Handler(Looper.getMainLooper()); private final ExecutorService io=Executors.newSingleThreadExecutor();
 private volatile boolean closed,cancelImport; private boolean busy,scanning; private ProgressDialog progress; private int imports,failures,cancelled;
 private final Map<String,MapRegion> regionCache=new HashMap<>();
 OfflineMaps(MainActivity a,LiveMapView map){this.a=a;this.map=map;prefs=a.getPreferences(0);folder=new File(a.getFilesDir(),"offline-maps");folder.mkdirs();apply();}
 private File[] files(){File[] f=folder.listFiles(x->x.isFile()&&x.getName().endsWith(".mbtiles"));if(f==null)return new File[0];Arrays.sort(f,Comparator.comparing(File::getName));return f;}
 private File selected(){String n=prefs.getString("offlineMapFile","");if(n.contains("/")||n.contains("\\"))return null;File f=new File(folder,n);return f.isFile()&&f.getName().endsWith(".mbtiles")?f:null;}
 private static String size(long bytes){return String.format(Locale.US,"%.1f MB",bytes/1000000.0);}
 boolean force(){return prefs.getBoolean("offlineMapForce",false);}
 void apply(){File[] list=files();long bytes=0;for(File f:list)bytes+=f.length();map.setLocalMap(selected(),force(),list.length,bytes);}
 boolean busy(){return busy||scanning;}
 String report(){return "Offline imports: "+imports+" | Import failures: "+failures+" | Cancelled imports: "+cancelled+" | Import in progress: "+busy;}
 private String label(File f){String fallback=f.getName().replaceFirst("\\.mbtiles$","");String name=MapRegion.name(prefs.getString("regionName090:"+f.getName(),fallback));return name.isEmpty()?fallback:name;}
 private boolean parked(){Location fix=a.preciseOfflineFix();if(fix!=null&&fix.hasSpeed()&&fix.getSpeed()>1.5f){a.warn("Park before managing maps.");return false;}return !closed&&a.mapManagementForeground();}
 private void rename(File f){
  if(!parked())return;EditText name=new EditText(a);name.setSingleLine(true);name.setText(label(f));name.setSelectAllOnFocus(true);
  new AlertDialog.Builder(a).setTitle("Display name for imported map").setView(name).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
   if(!parked())return;String value=MapRegion.name(name.getText().toString());if(value.isEmpty()){a.warn("Enter a map name.");return;}
   prefs.edit().putString("regionName090:"+f.getName(),value).apply();manage();
  }).show();
 }
 private MapRegion readRegion(File f){
  // Metadata may be absent. No inference from filenames, tile counts or GPS history.
  if(regionCache.containsKey(f.getName()))return regionCache.get(f.getName());
  MapRegion r=null;
  try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS)){
   try(Cursor c=db.rawQuery("SELECT value FROM metadata WHERE name='bounds' LIMIT 1",null)){if(c.moveToFirst())r=MapRegion.parse(c.getString(0));}
  }catch(Exception ignored){}
  regionCache.put(f.getName(),r);return r;
 }
 interface RegionAction{void run(File[] files,MapRegion[] regions,Location current);}
 private void scan(RegionAction action){
  if(busy||scanning||closed){a.warn("Map operation in progress.");return;}scanning=true;
  final File[] list=files();
  io.execute(()->{MapRegion[] r=new MapRegion[list.length];for(int i=0;i<list.length&&!closed;i++)r[i]=readRegion(list[i]);
   main.post(()->{scanning=false;if(closed||!parked())return;Location current=a.preciseOfflineFix();action.run(list,r,current);});
  });
 }
 private String coverage(MapRegion region,Location fix){
  if(region==null)return "Coverage not declared";
  if(fix==null)return "GPS not ready for coverage check";
  return region.covers(fix.getLatitude(),fix.getLongitude())?"Current position in declared bounds":"Current position outside declared bounds";
 }
 private void select(File f){
  if(!parked()||!f.isFile())return;prefs.edit().putString("offlineMapFile",f.getName()).apply();apply();a.warn("Offline map selected: "+label(f));
 }
 private void chooseHere(){
  if(a.preciseOfflineFix()==null){a.warn("Wait for fresh accurate GPS while parked.");return;}
  scan((list,regions,fix)->{
   if(fix==null){a.warn("Fresh GPS no longer available.");return;}
   int current=-1;for(int i=0;i<list.length;i++)if(list[i].equals(selected()))current=i;
   int best=MapRegion.best(regions,fix.getLatitude(),fix.getLongitude(),current);
   if(best<0){a.warn("No saved region declares coverage here. You can still select a map manually.");return;}
   File f=list[best];MapRegion r=regions[best];
   new AlertDialog.Builder(a).setTitle("Select "+label(f)+"?").setMessage("Your position is inside the map's declared bounding box. This does not guarantee coverage at every zoom or provide offline routing.")
    .setNegativeButton("Cancel",null).setPositiveButton("Select",(d,w)->{Location latest=a.preciseOfflineFix();if(latest==null||!r.covers(latest.getLatitude(),latest.getLongitude())){a.warn("Coverage check no longer current.");return;}select(f);}).show();
  });
 }

 void show(){
  if(!parked())return;
  if(busy||scanning){a.warn("Map operation in progress.");return;}
  File f=selected();long total=0;File[] list=files();for(File x:list)total+=x.length();
  new AlertDialog.Builder(a).setTitle("Offline maps · "+list.length+" saved")
   .setItems(new String[]{"Imported storage: "+size(total)+" · Free: "+size(folder.getUsableSpace()),"Import Shortbread .mbtiles file","Saved maps (select / name / remove)","Find a map covering my GPS position","Always use local map: "+(force()?"On":"Off"),"Selected: "+(f==null?"None":label(f))},(d,i)->{
   if(i==1)pick();else if(i==2||i==5)manage();else if(i==3)chooseHere();else if(i==4){prefs.edit().putBoolean("offlineMapForce",!force()).apply();apply();show();}else show();
  }).setNegativeButton("Done",null).show();
 }
 private void manage(){
  scan((list,regions,fix)->{
   if(list.length==0){a.warn("No imported maps yet.");return;}
   String[] labels=new String[list.length];for(int i=0;i<list.length;i++)labels[i]=(list[i].equals(selected())?"✓ ":"")+label(list[i])+" · "+size(list[i].length())+"\n"+coverage(regions[i],fix);
   new AlertDialog.Builder(a).setTitle("Saved offline regions").setItems(labels,(d,i)->{File f=list[i];new AlertDialog.Builder(a).setTitle(label(f))
    .setItems(new String[]{"Use this map","Rename display label","Coverage and storage details","Remove imported copy"},(x,y)->{
     if(y==0)select(f);
     else if(y==1)rename(f);
     else if(y==2)new AlertDialog.Builder(a).setTitle(label(f)).setMessage("Storage: "+size(f.length())+"\n"+coverage(regions[i],a.preciseOfflineFix())+"\n\nCoverage is based on declared metadata, not a tile-by-tile availability check. Tile data is for display; new routes require internet.").setPositiveButton("Back",(dd,w)->manage()).show();
     else new AlertDialog.Builder(a).setTitle("Remove imported map?").setMessage("Only TrailOS's private imported copy will be removed. The original file is unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(dd,w)->{
      if(!parked())return;
      if(f.equals(selected())){prefs.edit().remove("offlineMapFile").apply();apply();}
      if(!f.delete())a.warn("Could not remove file.");else{prefs.edit().remove("regionName090:"+f.getName()).apply();regionCache.remove(f.getName());}apply();manage();
     }).show();
    }).setNegativeButton("Back",(x,y)->manage()).show();
   }).setNegativeButton("Done",null).show();
  });
 }
 private void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{a.startActivityForResult(i,REQUEST);}catch(Exception e){a.warn("No Android file picker available.");}}
 void onResult(int rc,Intent data){
  if(closed||busy||rc!=Activity.RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();busy=true;cancelImport=false;
  progress=new ProgressDialog(a);progress.setTitle("Importing offline map");progress.setMessage("Copying to TrailOS…");progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setMax(100);progress.setIndeterminate(true);progress.setCancelable(false);progress.setButton(ProgressDialog.BUTTON_NEGATIVE,"Cancel import",(d,w)->{cancelImport=true;});progress.show();
  progress.getButton(ProgressDialog.BUTTON_NEGATIVE).setOnClickListener(v->{cancelImport=true;progress.getButton(ProgressDialog.BUTTON_NEGATIVE).setEnabled(false);progress.setMessage("Cancelling safely…");});
  io.execute(()->{
   File temp=null,done=null;String error=null;
   try{
    String name="region.mbtiles";long bytes=-1;
    try(Cursor c=a.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()){name=c.getString(0);if(!c.isNull(1))bytes=c.getLong(1);}}catch(Exception ignored){}
    if(name==null||!name.toLowerCase(Locale.US).endsWith(".mbtiles"))throw new IOException("Select a Shortbread .mbtiles file.");
    name=name.replaceAll("[^A-Za-z0-9._-]","_").toLowerCase(Locale.US);if(name.length()>120)name=name.substring(0,100)+".mbtiles";if(name.startsWith("."))name="region"+name;
    if(bytes>0&&bytes>folder.getUsableSpace()-64L*1024*1024)throw new IOException("Not enough free storage for the imported copy.");
    temp=File.createTempFile("import-",".part",folder);
    try(InputStream in=a.getContentResolver().openInputStream(uri);OutputStream out=new BufferedOutputStream(new FileOutputStream(temp))){
     if(in==null)throw new IOException("Cannot open file.");byte[] buf=new byte[256*1024];long count=0,last=0;int n;
     while((n=in.read(buf))!=-1){if(closed||cancelImport||Thread.currentThread().isInterrupted())throw new IOException("Import cancelled.");out.write(buf,0,n);count+=n;
      if(count-last>=8L*1024*1024){last=count;if(folder.getUsableSpace()<64L*1024*1024)throw new IOException("Storage is almost full.");
       final int pc=bytes>0?(int)Math.min(99,count*100.0/bytes):0;final long copied=count; main.post(()->{if(progress!=null&&!closed&&!cancelImport){progress.setMessage("Copied "+size(copied));if(pc>0){progress.setIndeterminate(false);progress.setProgress(pc);}}});}
     }
     if(bytes>=0&&count!=bytes)throw new IOException("Incomplete file copy.");
    }
    if(closed||cancelImport)throw new IOException("Import cancelled.");validate(temp);if(closed||cancelImport)throw new IOException("Import cancelled.");done=new File(folder,name);if(done.exists())done=new File(folder,System.currentTimeMillis()+"-"+name);
    if(!temp.renameTo(done))throw new IOException("Could not finish map import.");temp=null;
   }catch(Exception e){done=null;error=e instanceof IOException?e.getMessage():"File is not a supported Shortbread map.";}finally{if(temp!=null)temp.delete();}
   final File f=done;final String fail=error;final boolean stopped=cancelImport;main.post(()->{busy=false;if(progress!=null){try{progress.dismiss();}catch(Exception ignored){}progress=null;}if(closed)return;
    if(f!=null){imports++;prefs.edit().putString("offlineMapFile",f.getName()).apply();apply();a.warn("Offline map imported. Enable Always use local map to test.");}
    else if(stopped){cancelled++;a.warn("Map import cancelled. Existing maps unchanged.");}else{failures++;new AlertDialog.Builder(a).setTitle("Map import failed").setMessage(fail==null?"Unable to import map.":fail).setPositiveButton("OK",null).show();}
   });
  });
 }
 private static void validate(File f)throws Exception{
  if(f.length()<1024)throw new IOException("File is incomplete.");
  try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS)){
   String format="",metadata="";try(Cursor c=db.rawQuery("SELECT name,value FROM metadata WHERE name IN ('format','json')",null)){while(c.moveToNext()){if("format".equals(c.getString(0)))format=c.getString(1);else metadata=c.getString(1);}}
   if(!"pbf".equalsIgnoreCase(format)&&!"mvt".equalsIgnoreCase(format))throw new IOException("Only vector MBTiles are supported.");
   JSONArray layers=new JSONObject(metadata).getJSONArray("vector_layers");Set<String> ids=new HashSet<>();for(int i=0;i<layers.length();i++)ids.add(layers.getJSONObject(i).getString("id"));
   if(!ids.contains("streets")||!ids.contains("place_labels")||!ids.contains("street_labels"))throw new IOException("This file does not use Shortbread schema.");
   try(Cursor c=db.rawQuery("SELECT zoom_level FROM tiles LIMIT 1",null)){if(!c.moveToFirst())throw new IOException("No map tiles in file.");}
  }
 }
 void close(){closed=true;io.shutdownNow();if(progress!=null){try{progress.dismiss();}catch(Exception ignored){}progress=null;}}
}
