package com.trailos.dashboard;

import android.content.Context;
import android.graphics.*;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class RasterMapView extends View {
    private static final int TILE=256, MIN=12, MAX=18;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ExecutorService worker=Executors.newFixedThreadPool(2);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final LruCache<String,Bitmap> memory=new LruCache<String,Bitmap>(32);
    private final Map<String,Long> freshness=new HashMap<>();
    private final Set<String> pending=new HashSet<>();
    private final Map<String,String> errors=new HashMap<>();
    private final Map<String,Integer> attempts=new HashMap<>();
    private int downloaded=0, diskHits=0, revalidated=0, failed=0;
    private volatile long serviceBackoff=0;
    private volatile boolean networkAvailable=false;
    public void setNetworkAvailable(boolean available){
        if(available==networkAvailable)return;networkAvailable=available;
        if(available){for(String key:new ArrayList<>(errors.keySet()))if("Offline".equals(errors.get(key))||"UnknownHostException".equals(errors.get(key))||"SocketTimeoutException".equals(errors.get(key))||"ConnectException".equals(errors.get(key))||"SocketException".equals(errors.get(key))){retryAfter.remove(key);attempts.remove(key);errors.remove(key);}}
        invalidate();
    }
    private boolean closed=false;
    private static class Tile {
        final int x,y,z; final String key; final double distance;
        Tile(int z,int x,int y,double distance){this.z=z;this.x=x;this.y=y;this.distance=distance;key=z+"_"+x+"_"+y;}
    }
    private final Map<String,Long> retryAfter=new HashMap<>();
    private volatile Set<String> visible=Collections.emptySet();
    private final File cache;
    private boolean active=false,enabled=false,following=true,centerSet=false;
    private int zoom=15;
    private double centerLat,centerLon;
    private Location fix; private boolean cachedFix=false; private int drawnTiles=0;
    private float downX,downY;
    private double downCx,downCy;
    private boolean dragging;
    
    private float density;
    private boolean showTrail=false;
    private java.util.List<TripStore.Point> trip=Collections.emptyList();
    public void setTrail(boolean enabled,java.util.List<TripStore.Point> points){showTrail=enabled;trip=points;invalidate();}

    private boolean night=true;
    private final ColorMatrixColorFilter nightFilter=new ColorMatrixColorFilter(new float[]{
        -.68f,-.15f,-.08f,0,246,
        -.15f,-.68f,-.08f,0,252,
        -.15f,-.20f,-.55f,0,255,
        0,0,0,1,0});
    public void setNight(boolean n){night=n;invalidate();}

    public RasterMapView(Context c){super(c);cache=new File(c.getCacheDir(),"trailos-osm");cache.mkdirs();density=getResources().getDisplayMetrics().density;setContentDescription("Interactive OpenStreetMap. Android location when enabled.");}
    public void setActive(boolean a){active=a;if(!a)visible=Collections.emptySet();invalidate();}
    public void setEnabledMap(boolean e){enabled=e;if(!e){visible=Collections.emptySet();fix=null;centerSet=false;}invalidate();}
    public boolean isEnabledMap(){return enabled;}
    public void clearFix(){fix=null;centerSet=false;visible=Collections.emptySet();invalidate();}
    public String tileStatus(){
        Map<String,Integer> kinds=new TreeMap<>();int missing=0, queued=0;
        for(String k:visible){if(pending.contains(k))queued++;String e=errors.get(k);if(e!=null){missing++;kinds.put(e,kinds.containsKey(e)?kinds.get(e)+1:1);}}
        StringBuilder b=new StringBuilder(drawnTiles+" / "+visible.size()+" displayed | "+queued+" pending | "+missing+" with errors");
        b.append("\nTile totals: ").append(downloaded).append(" downloaded, ").append(diskHits).append(" cached, ").append(revalidated).append(" revalidated, ").append(failed).append(" failed");
        for(Map.Entry<String,Integer> e:kinds.entrySet())b.append("\n  ").append(e.getKey()).append(": ").append(e.getValue());
        long left=serviceBackoff-System.currentTimeMillis();if(left>0)b.append("\nTile service pause: ").append((left+999)/1000).append(" sec");
        return b.toString();
    }
    public void updateFix(Location l,boolean cached){fix=l;cachedFix=cached;if(l!=null&&(!centerSet||following)){centerLat=l.getLatitude();centerLon=l.getLongitude();centerSet=true;}invalidate();}
    public void zoomBy(int d){zoom=Math.max(MIN,Math.min(MAX,zoom+d));invalidate();}
    public void recenter(){following=true;if(fix!=null){centerLat=fix.getLatitude();centerLon=fix.getLongitude();centerSet=true;}invalidate();}
    private double world(){return TILE*(double)(1<<zoom);}
    private double px(double lon){return (lon+180)/360*world();}
    private double py(double lat){double r=Math.toRadians(Math.max(-85.05112878,Math.min(85.05112878,lat)));return (1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*world();}
    private double lon(double x){return ((x/world()*360)%360+360)%360-180;}
    private double lat(double y){return Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*Math.max(0,Math.min(world(),y))/world()))));}
    private String fmt(String s){return s==null?"":s;}
    private void message(Canvas c,String a,String b){p.setColor(0xffe7efec);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(22*density);c.drawText(a,getWidth()/2f,getHeight()/2f-4*density,p);p.setColor(0xffaebcbb);p.setTextSize(14*density);c.drawText(b,getWidth()/2f,getHeight()/2f+23*density,p);p.setTextAlign(Paint.Align.LEFT);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(night?0xff101d25:0xff293539);
        if(!enabled){message(c,"Live map is off","Enable live map in Settings");return;}
        if(!centerSet){message(c,"Waiting for Android location","Checking GPS, fused and network providers");return;}
        int n=1<<zoom;double cx=px(centerLon),cy=py(centerLat),left=cx-getWidth()/2d,top=cy-getHeight()/2d;
        int xmin=(int)Math.floor(left/TILE),xmax=(int)Math.floor((left+getWidth()-1)/TILE),ymin=(int)Math.floor(top/TILE),ymax=(int)Math.floor((top+getHeight()-1)/TILE);
        Set<String> now=new HashSet<>(); List<Tile> needed=new ArrayList<>();
        for(int y=ymin;y<=ymax;y++)for(int x=xmin;x<=xmax;x++)if(y>=0&&y<n)now.add(zoom+"_"+Math.floorMod(x,n)+"_"+y);
        visible=now;
        int drawn=0;long tm=System.currentTimeMillis();
        for(int y=ymin;y<=ymax;y++)for(int x=xmin;x<=xmax;x++){
            if(y<0||y>=n)continue;int xx=Math.floorMod(x,n);String key=zoom+"_"+xx+"_"+y;float sx=(float)(x*TILE-left),sy=(float)(y*TILE-top);
            Bitmap b=memory.get(key);Long expiration=freshness.get(key);
            if(b!=null&&expiration!=null&&expiration>tm){p.setAlpha(255);p.setColorFilter(night?nightFilter:null);c.drawBitmap(b,null,new RectF(sx,sy,sx+TILE,sy+TILE),p);p.setColorFilter(null);drawn++;}
            else if(active){double dx=x*TILE+TILE/2d-cx,dy=y*TILE+TILE/2d-cy;needed.add(new Tile(zoom,xx,y,dx*dx+dy*dy));}
        }
        drawnTiles=drawn;
        if(active&&!closed){
            Collections.sort(needed,new Comparator<Tile>(){public int compare(Tile a,Tile b){return Double.compare(a.distance,b.distance);}});
            for(Tile t:needed){if(pending.size()>=2)break;load(t.key,t.z,t.x,t.y);}
        }
        if(drawn<now.size()){
            String status=!networkAvailable?"Offline · cached map only":serviceBackoff>tm?"Map service paused":pending.isEmpty()?"Waiting to retry tiles":"Loading map…";
            if(drawn==0)message(c,status,drawn+" / "+now.size()+" tiles · See TrailOS settings");
            else{p.setColor(0xe6293539);c.drawRect(0,0,175*density,26*density,p);p.setColor(0xfff3f5f0);p.setTextSize(13*density);c.drawText(drawn+" / "+now.size()+" tiles · "+(pending.isEmpty()?"Waiting":"Loading"),8*density,18*density,p);}
        }
        if(showTrail&&!trip.isEmpty()){
            p.setColor(0xfff4b86a);p.setStrokeWidth(4*density);p.setStyle(Paint.Style.STROKE);
            Path path=new Path(); boolean started=false;
            for(TripStore.Point pt:trip){if(pt.waypoint)continue;double wx=px(pt.lon);if(wx-cx>world()/2)wx-=world();if(cx-wx>world()/2)wx+=world();float xx=(float)(wx-left),yy=(float)(py(pt.lat)-top);
             if(!started||pt.start){path.moveTo(xx,yy);started=true;}else path.lineTo(xx,yy);}
            c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
            for(TripStore.Point pt:trip)if(pt.waypoint){double wx=px(pt.lon);if(wx-cx>world()/2)wx-=world();if(cx-wx>world()/2)wx+=world();float xx=(float)(wx-left),yy=(float)(py(pt.lat)-top);if(xx>=0&&xx<=getWidth()&&yy>=0&&yy<=getHeight()){p.setColor(0xfff4b86a);c.drawCircle(xx,yy,7*density,p);p.setColor(0xff10181f);c.drawCircle(xx,yy,3*density,p);}}
        }
        if(fix!=null){
            double fx=px(fix.getLongitude());if(fx-cx>world()/2)fx-=world();if(cx-fx>world()/2)fx+=world();
            float a=(float)(fx-left),b=(float)(py(fix.getLatitude())-top);
            boolean fresh=!cachedFix&&SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()<30_000_000_000L;
            if(fix.hasAccuracy()){double metersPerPixel=40075016.686*Math.cos(Math.toRadians(fix.getLatitude()))/world();float r=(float)Math.min(160*density,fix.getAccuracy()/Math.max(.01,metersPerPixel));p.setColor(0x323b83e8);c.drawCircle(a,b,r,p);}
            p.setColor(0xfff7f9f7);c.drawCircle(a,b,11*density,p);p.setColor(fresh?(night?0xff58c8f5:0xff176bd9):0xff777777);c.drawCircle(a,b,8*density,p);
        }
        p.setTextSize(12*density);String attribution="© OpenStreetMap contributors";float w=p.measureText(attribution)+14*density;p.setColor(0xeef4f2ed);c.drawRect(getWidth()-w,getHeight()-23*density,getWidth(),getHeight(),p);p.setColor(0xff17201f);c.drawText(attribution,getWidth()-w+7*density,getHeight()-7*density,p);
    }
    private static long number(String value,long fallback){try{return Long.parseLong(value);}catch(Exception e){return fallback;}}
    private void load(final String key,final int z,final int x,final int y){
        long now=System.currentTimeMillis();Long r=retryAfter.get(key);
        if(closed||!active||!enabled||pending.contains(key)||(r!=null&&r>now)||serviceBackoff>now)return;
        pending.add(key);worker.execute(new Runnable(){public void run(){
            if(!visible.contains(key)||serviceBackoff>System.currentTimeMillis()){handler.post(new Runnable(){public void run(){pending.remove(key);if(active&&enabled&&!closed)invalidate();}});return;}
            Bitmap b=null;long expires=0;String error="";int kind=0;
            File png=new File(cache,key+".png"),meta=new File(cache,key+".properties");
            Properties props=new Properties();try(FileInputStream in=new FileInputStream(meta)){props.load(in);}catch(Exception ignored){}
            try{
                long old=number(props.getProperty("expires"),0);
                if(png.isFile()&&old>System.currentTimeMillis()){b=BitmapFactory.decodeFile(png.getAbsolutePath());expires=old;if(b!=null)kind=1;}
                if(b==null&&!networkAvailable){error="Offline";}
                else if(b==null){
                    HttpURLConnection con=(HttpURLConnection)new URL("https://tile.openstreetmap.org/"+z+"/"+x+"/"+y+".png").openConnection();
                    con.setConnectTimeout(8000);con.setReadTimeout(12000);con.setRequestProperty("User-Agent","TrailOS/1.0.0 (com.trailos.dashboard; personal dashboard)");
                    if(png.isFile()){String etag=props.getProperty("etag"),lm=props.getProperty("modified");if(etag!=null)con.setRequestProperty("If-None-Match",etag);if(lm!=null)con.setRequestProperty("If-Modified-Since",lm);}
                    try{
                        int code=con.getResponseCode();
                        if(code!=200&&code!=304){
                            error="HTTP "+code;
                            if(code==403||code==429||code==503){
                                long pause=code==403?900000L:300000L;String retry=con.getHeaderField("Retry-After");
                                if(retry!=null){long sec=number(retry,-1);if(sec>=0&&sec<Long.MAX_VALUE/1000L)pause=Math.max(pause,sec*1000L);else {long date=con.getHeaderFieldDate("Retry-After",0);pause=Math.max(pause,date-System.currentTimeMillis());}}
                                serviceBackoff=Math.max(serviceBackoff,System.currentTimeMillis()+pause);
                            }
                        }else{
                            String cc=fmt(con.getHeaderField("Cache-Control")).toLowerCase(Locale.ROOT);
                            long time=System.currentTimeMillis();long lifetime=7L*86400000L;
                            String[] tokens=cc.split(",");boolean maxAge=false;
                            for(String token:tokens){String t=token.trim();if(t.startsWith("max-age=")){long v=number(t.substring(8).replace("\"",""),-1);if(v>=0&&v<Long.MAX_VALUE/1000L){lifetime=v*1000L;maxAge=true;}}}
                            if(!maxAge&&con.getExpiration()>0)lifetime=Math.max(0,con.getExpiration()-time);
                            long age=Math.max(0,con.getHeaderFieldInt("Age",0))*1000L;
                            expires=time+Math.max(0,lifetime-age);
                            boolean noStore=cc.contains("no-store"),noCache=cc.contains("no-cache");
                            if(code==304){b=BitmapFactory.decodeFile(png.getAbsolutePath());kind=3;}
                            else {try(InputStream in=con.getInputStream()){b=BitmapFactory.decodeStream(in);}kind=2;}
                            if(b==null){error="Tile decode failed";if(code==304){png.delete();meta.delete();}}
                            else{
                                if(noStore){png.delete();meta.delete();}
                                else try{
                                    if(code==200){try(FileOutputStream out=new FileOutputStream(png)){if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("compression");}props.clear();}
                                    String e=con.getHeaderField("ETag"),m=con.getHeaderField("Last-Modified");if(e!=null)props.setProperty("etag",e);if(m!=null)props.setProperty("modified",m);
                                    props.setProperty("expires",Long.toString(noCache?0:expires));try(FileOutputStream out=new FileOutputStream(meta)){props.store(out,"Tile HTTP cache");}
                                }catch(Exception disk){error="Cache write "+disk.getClass().getSimpleName();}
                                // Display the just-returned tile; avoid a tight revalidation loop on zero-TTL responses.
                                if(noCache||noStore||expires<=time)expires=time+1500;
                            }
                        }
                    }finally{con.disconnect();}
                }
            }catch(Exception e){error=e.getClass().getSimpleName();}
            final Bitmap result=b;final long ttl=expires;final String problem=error;final int hit=kind;
            handler.post(new Runnable(){public void run(){
                pending.remove(key);if(closed)return;
                if(result!=null){
                    memory.put(key,result);freshness.put(key,ttl);
                    if(hit==1)diskHits++;else if(hit==2)downloaded++;else if(hit==3)revalidated++;
                    attempts.remove(key);retryAfter.remove(key);if(problem.isEmpty())errors.remove(key);else errors.put(key,problem);
                    if(ttl-System.currentTimeMillis()<2000)retryAfter.put(key,System.currentTimeMillis()+30000);
                }else{
                    failed++;int count=attempts.containsKey(key)?attempts.get(key)+1:1;attempts.put(key,count);
                    retryAfter.put(key,System.currentTimeMillis()+("Offline".equals(problem)?(networkAvailable?1000L:300000L):Math.min(300000L,30000L*(1L<<Math.min(3,count-1)))));
                    errors.put(key,problem.isEmpty()?"Tile unavailable":problem);
                }
                if(active&&enabled)invalidate();
            }});
        }});
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!enabled||!centerSet)return false;
        if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();downCx=px(centerLon);downCy=py(centerLat);dragging=false;return true;}
        if(e.getAction()==MotionEvent.ACTION_MOVE){float dx=e.getX()-downX,dy=e.getY()-downY;if(Math.abs(dx)+Math.abs(dy)>6*density)dragging=true;if(dragging){following=false;centerLon=lon(downCx-dx);centerLat=lat(downCy-dy);invalidate();}return true;}
        if(e.getAction()==MotionEvent.ACTION_UP){performClick();return true;}return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    public void shutdown(){closed=true;active=false;visible=Collections.emptySet();worker.shutdownNow();}
}
