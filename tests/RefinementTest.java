package com.trailos.dashboard;
import org.json.*;import java.io.File;
public class RefinementTest {
 static int n;
 static void check(boolean v,String m){n++;if(!v)throw new AssertionError(m);}
 static int color(String c){return Appearance.parseHex(c);}
 static void near(double got,double expected,String m){check(Math.abs(got-expected)<.0001,m);}
 public static void main(String[] args)throws Exception{
  for(boolean night:new boolean[]{false,true}){
   String prior=null;
   for(int i=0;i<3;i++){
    MapPalette p=MapPalette.of(i,night,true);
    check(!p.bg.equals(prior),"distinct map pigments");prior=p.bg;
    check(Appearance.contrast(color(p.label),color(p.bg))>=4.5,"background label contrast");
    check(Appearance.contrast(color(p.label),color(p.land))>=4.5,"park label contrast");
    check(Appearance.contrast(color(p.label),color(p.water))>=4.5,"water label contrast");
    check(p.onlineFill("road_motorway")==null&&p.onlineFill("place_label")==null,"provider roads and labels unchanged");
    check(p.onlineFill("park").equals(p.land)&&p.onlineFill("water").equals(p.water),"only known area layers themed");
    String raw=OfflineStyle.json(new File("/data/local/region.mbtiles"),night,i,true);
    JSONObject json=new JSONObject(raw);JSONArray layers=json.getJSONArray("layers");
    check(layers.getJSONObject(0).getJSONObject("paint").getString("background-color").equals(p.bg),"offline map theme applied");
    check(!raw.contains("https://")&&!raw.contains("http://"),"offline no network sources");
    check(json.getJSONObject("sources").getJSONObject("local").getString("url").equals("mbtiles:///data/local/region.mbtiles"),"offline source unchanged");
   }
   check(OfflineStyle.json(new File("/data/local/region.mbtiles"),night,0,false).equals(OfflineStyle.json(new File("/data/local/region.mbtiles"),night,2,false)),"provider default option");
  }
  VehicleHeading h=new VehicleHeading();
  check(!h.visible(1000),"no GPS no arrow");
  check(VehicleHeading.eligible(true,true,2,true,359,2,30),"reliable course exactly thresholds");
  check(!VehicleHeading.eligible(true,true,1.99,true,359,2,30),"stationary dot");
  check(!VehicleHeading.eligible(false,true,3,true,0,1,10),"poor fix dot");
  check(!VehicleHeading.eligible(true,true,3,false,0,1,10),"missing bearing dot");
  check(!VehicleHeading.eligible(true,true,3,true,0,2.1,10),"unreliable speed dot");
  check(!VehicleHeading.eligible(true,true,3,true,0,1,31),"unreliable course dot");
  check(!VehicleHeading.eligible(true,true,Double.NaN,true,0,1,10),"invalid speed dot");
  check(!VehicleHeading.eligible(true,true,3,true,360,1,10),"invalid course dot");
  h.accept(1000,true,359);check(h.visible(1000),"arrow acquired");near(h.angle(),359,"initial measured heading");
  h.accept(2000,true,1);near(h.angle(),359.9,"shortest angle across north");
  h.accept(2000,true,90);near(h.angle(),359.9,"duplicate ignored");
  check(h.visible(12000)&&!h.visible(12001),"stale becomes dot");
  h.accept(3000,false,0);check(!h.visible(3000),"stationary becomes dot");
  h.accept(4000,true,182);near(h.angle(),182,"fresh course re-acquired");
  h.accept(3500,true,10);near(h.angle(),182,"older fix ignored");
  h.accept(15000,true,20);near(h.angle(),20,"reacquire after stale interval");
  h.reset();check(!h.visible(5000),"reset no arrow");
  MapRegion broad=MapRegion.parse("-5,-5,5,5"),small=MapRegion.parse("-2,-2,2,2"),date=MapRegion.parse("170,-10,-170,10");
  check(broad!=null&&small!=null&&date!=null,"valid bounds parsing");
  check(broad.covers(0,0)&&broad.covers(5,5)&&!broad.covers(6,0),"inside, boundary and outside");
  check(date.covers(0,179)&&date.covers(0,-179)&&!date.covers(0,0),"antimeridian");
  for(String s:new String[]{null,"","bad","-181,0,3,4","0,-91,3,4","0,0,0,4","0,4,3,0","NaN,0,4,5","180,0,-180,5"})check(MapRegion.parse(s)==null,"reject invalid bounds");
  check(!broad.covers(Double.NaN,0),"invalid fix");
  MapRegion[] r={null,broad,small,date};
  check(MapRegion.best(r,0,0,-1)==2,"prefer smaller covering region");
  check(MapRegion.best(r,0,0,1)==1,"retain already covering region");
  check(MapRegion.best(r,0,179,1)==3,"other region with declared coverage");
  check(MapRegion.best(r,70,0,-1)==-1,"no coverage no guess");
  check(MapRegion.name("  Camp\nMap  ").equals("Camp Map"),"clean label");
  check(MapRegion.name(null).isEmpty(),"empty label");
  check(MapRegion.name(new String(new char[100]).replace((char)0,'a')).length()==64,"label length");
  check(MediaLayout.artwork(270,400,false,true)==240,"larger artwork spacious panel");
  check(MediaLayout.artwork(240,300,false,true)==180,"reserve text space");
  check(MediaLayout.artwork(180,140,false,true)==0,"hide art instead of clipping text");
  check(MediaLayout.artwork(250,400,false,false)==0,"existing artwork toggle");
  check(MediaLayout.artwork(800,400,true,false)==340,"large music mode image");
  check(MediaLayout.artwork(380,400,true,false)==144,"music mode reserve title width");
  check(MediaLayout.roadTitle(270)>MediaLayout.roadTitle(180),"responsive title");
  check(Appearance.overlayWidth(820,false)==460,"wide navigation card");
  check(Appearance.overlayWidth(820,true)==390,"short card max");
  System.out.println("PASS: "+n+" refinement assertions (map palettes, direction safety, region metadata, media/HUD sizing)");
 }
}
