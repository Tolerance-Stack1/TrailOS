package com.trailos.dashboard;
import android.content.Context;
import android.location.Location;
import android.os.SystemClock;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class TripStore {
 static final int MAX=10000;
 static class Point {
  final double lat,lon,alt; final long time; final boolean start,waypoint;
  Point(double a,double o,double e,long t,boolean s,boolean w){lat=a;lon=o;alt=e;time=t;start=s;waypoint=w;}
 }
 final File file; final ArrayList<Point> all=new ArrayList<>();
 int altSamples=0; boolean recording=false, newSegment=true; long lastNs=0; double meters=0,ascent=0,descent=0,altAnchor=Double.NaN; Point last=null;
 String error="";
 TripStore(Context c){file=new File(c.getFilesDir(),"current-trip.csv");load();}
 void load(){
  try(BufferedReader r=new BufferedReader(new FileReader(file))){String line;while((line=r.readLine())!=null&&all.size()<MAX){
   String[] a=line.split(",",-1);if(a.length!=6)continue;Point p=new Point(Double.parseDouble(a[0]),Double.parseDouble(a[1]),Double.parseDouble(a[2]),Long.parseLong(a[3]),"1".equals(a[4]),"1".equals(a[5]));if(Double.isFinite(p.lat)&&Double.isFinite(p.lon)&&Math.abs(p.lat)<=90&&Math.abs(p.lon)<=180){all.add(p);accumulate(p);}
  }}catch(FileNotFoundException ignored){}catch(Exception e){error="Unable to read saved trip";}
 }
 boolean start(){
  if(all.size()>=MAX){error="Trip full — export or clear it";return false;}
  recording=true;newSegment=true;lastNs=0;error="";return true;
 }
 void stop(){recording=false;newSegment=true;lastNs=0;}
 boolean clear(){
  stop();
  if(file.exists()&&!file.delete()){error="Could not delete saved trip";return false;}
  all.clear();last=null;altSamples=0;meters=ascent=descent=0;altAnchor=Double.NaN;error="";return true;
 }
 static boolean good(Location l){
  if(l==null||!l.hasAccuracy()||l.getAccuracy()<=0||l.getAccuracy()>25||"network".equals(l.getProvider())||!Double.isFinite(l.getLatitude())||!Double.isFinite(l.getLongitude()))return false;
  long age=SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos();return age>=0&&age<=10000000000L&&Math.abs(l.getLatitude())<=90&&Math.abs(l.getLongitude())<=180;
 }
 static double dist(Point a,Point b){float[] r=new float[1];Location.distanceBetween(a.lat,a.lon,b.lat,b.lon,r);return r[0];}
 void accumulate(Point p){
  if(p.waypoint)return;
  if(Double.isFinite(p.alt))altSamples++;
  if(p.start||last==null){altAnchor=p.alt;last=p;return;}
  meters+=dist(last,p);
  if(Double.isFinite(p.alt)){if(!Double.isFinite(altAnchor))altAnchor=p.alt;else if(Math.abs(p.alt-altAnchor)>=10){double d=p.alt-altAnchor;if(d>0)ascent+=d;else descent-=d;altAnchor=p.alt;}}
  last=p;
 }
 boolean append(Point p){
  if(all.size()>=MAX){stop();error="Trip full — export or clear it";return false;}
  try(BufferedWriter w=new BufferedWriter(new FileWriter(file,true))){w.write(p.lat+","+p.lon+","+p.alt+","+p.time+","+(p.start?1:0)+","+(p.waypoint?1:0));w.newLine();}catch(Exception e){stop();error="Storage error — recording stopped";return false;}
  all.add(p);accumulate(p);return true;
 }
 boolean accept(Location l){
  if(!recording||!good(l))return false;
  long n=l.getElapsedRealtimeNanos();if(lastNs!=0&&n<=lastNs)return false;
  boolean newSeg=newSegment||lastNs==0||n-lastNs>45000000000L;
  // Altitude is only recorded when vertical accuracy is reported and reasonable.
  double alt=l.hasAltitude()&&l.hasVerticalAccuracy()&&l.getVerticalAccuracyMeters()<=15?l.getAltitude():Double.NaN;
  Point p=new Point(l.getLatitude(),l.getLongitude(),alt,l.getTime(),newSeg,false);
  if(!newSeg&&last!=null){double d=dist(last,p);if(d<Math.max(8,l.getAccuracy()))return false;if(d/((n-lastNs)/1e9)>65){newSegment=true;return false;}}
  if(append(p)){lastNs=n;newSegment=false;return true;}return false;
 }
 boolean waypoint(Location l){
  if(!good(l))return false;
  double alt=l.hasAltitude()&&l.hasVerticalAccuracy()&&l.getVerticalAccuracyMeters()<=15?l.getAltitude():Double.NaN;
  return append(new Point(l.getLatitude(),l.getLongitude(),alt,l.getTime(),false,true));
 }
 int count(){int n=0;for(Point p:all)if(!p.waypoint)n++;return n;}
 int waypoints(){int n=0;for(Point p:all)if(p.waypoint)n++;return n;}
 void export(OutputStream out)throws IOException{
  SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
  Writer w=new OutputStreamWriter(out,"UTF-8");
  w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?><gpx version=\"1.1\" creator=\"TrailOS\" xmlns=\"http://www.topografix.com/GPX/1/1\">");int i=0;
  for(Point p:all)if(p.waypoint){w.write("<wpt lat=\""+p.lat+"\" lon=\""+p.lon+"\">");if(Double.isFinite(p.alt))w.write("<ele>"+p.alt+"</ele>");w.write("<time>"+fmt.format(new Date(p.time))+"</time><name>Waypoint "+(++i)+"</name></wpt>");}
  w.write("<trk><name>TrailOS trip</name>");boolean seg=false;
  for(Point p:all)if(!p.waypoint){if(!seg||p.start){if(seg)w.write("</trkseg>");w.write("<trkseg>");seg=true;}w.write("<trkpt lat=\""+p.lat+"\" lon=\""+p.lon+"\">");if(Double.isFinite(p.alt))w.write("<ele>"+p.alt+"</ele>");w.write("<time>"+fmt.format(new Date(p.time))+"</time></trkpt>");}
  if(seg)w.write("</trkseg>");w.write("</trk></gpx>");w.flush();
 }
}
