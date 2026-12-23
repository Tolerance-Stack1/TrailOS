package com.trailos.dashboard;
import org.json.*;
import java.io.File;
/** Original local style for Shortbread 1.x; no remote glyphs or tiles. */
final class OfflineStyle {
 static JSONObject o(Object... a)throws JSONException{JSONObject j=new JSONObject();for(int i=0;i<a.length;i+=2)j.put((String)a[i],a[i+1]);return j;}
 static JSONArray a(Object... v){JSONArray r=new JSONArray();for(Object x:v)r.put(x);return r;}
 static JSONObject l(String id,String type,String src,JSONObject paint)throws JSONException{JSONObject j=o("id",id,"type",type,"paint",paint);if(src!=null)j.put("source","local").put("source-layer",src);return j;}
 static JSONArray scale(double lo,double hi){return a("interpolate",a("linear"),a("zoom"),5,lo,18,hi);}
 static String json(File f,boolean n){return json(f,n,Appearance.TERRAIN,false);}
 static String json(File f,boolean n,int skin,boolean matching){
  try{
   MapPalette c=MapPalette.of(skin,n,matching);
   String bg=c.bg,land=c.land,water=c.water,road=c.road,edge=c.edge,major=c.major;
   JSONArray layers=a(l("bg","background",null,o("background-color",bg)),l("land","fill","land",o("fill-color",land,"fill-opacity",.82)),l("ocean","fill","ocean",o("fill-color",water)),l("water","fill","water_polygons",o("fill-color",water)),l("streams","line","water_lines",o("line-color",water,"line-width",scale(.5,3))),l("boundary","line","boundaries",o("line-color",edge,"line-width",1,"line-dasharray",a(4,3))),l("buildings","fill","buildings",o("fill-color",c.building)).put("minzoom",14));
   JSONArray paths=a("path","track","footway","cycleway","bridleway","steps","pedestrian"),mains=a("motorway","trunk","primary","secondary","tertiary");
   JSONArray roads=a("match",a("get","kind"),paths,false,a("rail","light_rail","tram","subway","runway","taxiway"),false,true);
   layers.put(l("road-outline","line","streets",o("line-color",edge,"line-width",scale(1.5,14))).put("filter",roads).put("layout",o("line-join","round","line-cap","round")));
   layers.put(l("roads","line","streets",o("line-color",a("match",a("get","kind"),mains,major,road),"line-width",scale(.6,10))).put("filter",roads).put("layout",o("line-join","round","line-cap","round")));
   layers.put(l("trails","line","streets",o("line-color",c.trail,"line-width",scale(.6,3),"line-dasharray",a(2,2))).put("filter",a("match",a("get","kind"),paths,true,false)).put("minzoom",11));
   JSONObject paint=o("text-color",c.label,"text-halo-color",bg,"text-halo-width",1.4);
   JSONArray label=a("coalesce",a("get","name_en"),a("get","name"),a("get","ref"),"");
   layers.put(l("road-labels","symbol","street_labels",paint).put("minzoom",11).put("layout",o("symbol-placement","line","text-field",label,"text-font",a("Noto Sans Regular"),"text-size",12,"symbol-spacing",230)));
   layers.put(l("town-labels","symbol","place_labels",paint).put("layout",o("text-field",label,"text-font",a("Noto Sans Regular"),"text-size",scale(12,19),"text-max-width",10)));
   layers.put(l("poi-labels","symbol","pois",paint).put("minzoom",15).put("layout",o("text-field",label,"text-font",a("Noto Sans Regular"),"text-size",11,"text-max-width",8)));
   return o("version",8,"name","TrailOS Offline","glyphs","asset://trailos-fonts/{fontstack}/{range}.pbf","sources",o("local",o("type","vector","url","mbtiles://"+f.getAbsolutePath(),"attribution","© OpenStreetMap contributors · Shortbread")),"layers",layers).toString();
  }catch(JSONException e){throw new IllegalStateException(e);}
 }
}
