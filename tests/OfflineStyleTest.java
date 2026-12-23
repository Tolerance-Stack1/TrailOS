package com.trailos.dashboard;
import org.json.*;import java.io.File;
public class OfflineStyleTest {
 static int n;
 static void check(boolean v,String m){n++;if(!v)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{
  for(boolean night:new boolean[]{false,true}){
   String raw=OfflineStyle.json(new File("/data/user/0/test/nc.mbtiles"),night);JSONObject json=new JSONObject(raw);
   check(json.getInt("version")==8,"style v8");
   check(json.getJSONObject("sources").getJSONObject("local").getString("url").equals("mbtiles:///data/user/0/test/nc.mbtiles"),"absolute local vector source");
   check(json.getString("glyphs").startsWith("asset://"),"local fonts");
   check(!raw.contains("https://")&&!raw.contains("http://"),"no remote style resources");
   JSONArray l=json.getJSONArray("layers");boolean roads=false,towns=false;
   for(int i=0;i<l.length();i++){String id=l.getJSONObject(i).getString("id");roads|=id.equals("roads");towns|=id.equals("town-labels");}
   check(roads&&towns,"roads and place labels");
  }
  System.out.println("PASS: "+n+" offline-style structural assertions");
 }
}
