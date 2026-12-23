package com.trailos.dashboard;
import java.util.*;
import org.json.*;

public class ReleaseTest {
    static int n;
    static void check(boolean cond,String msg){n++;if(!cond)throw new AssertionError(msg);}
    static void reject(String input)throws Exception{try{SettingsArchive.decode(input);throw new AssertionError("Invalid backup accepted");}catch(JSONException expected){n++;}}
    static String input(JSONObject obj)throws JSONException{return new JSONObject().put("format","TrailOS-settings").put("schema",1).put("settings",obj).toString();}
    public static void main(String[] args)throws Exception{
        StartupMetrics s=new StartupMetrics();
        s.begin(1000,"Home start");s.network(1500,false,false);s.network(2400,true,false);s.network(4900,true,true);
        s.playRequested(5000);s.spotify(6500,true);s.network(7200,false,false);s.network(9200,true,true);
        String r=s.report();check(r.contains("Wi-Fi connected: 1.4 s"),"first Wi-Fi");check(r.contains("Internet validated: 3.9 s"),"first internet");
        check(r.contains("Play requested: 4.0 s"),"Play request timing");check(r.contains("Spotify playing: 5.5 s"),"observed playback timing");
        check(r.contains("losses: 1 | matched recoveries: 1 | last recovery: 2.0 s"),"recovery timing");
        s.suspend();s.network(15000,false,false);s.network(20000,true,true);
        check(s.report().contains("losses: 1 | matched recoveries: 1"),"do not count unobserved foreground gap");
        s.begin(40000,"Wake");s.network(40000,true,true);s.spotify(40000,false);
        check(s.report().contains("Timing from: Wake"),"wake reset");
        check(s.report().contains("Wi-Fi connected: 0.0 s"),"already connected");
        check(s.report().contains("Spotify playing: Not observed"),"not false playing");
        PlaceStore store=new PlaceStore("[]","[]");
        RouteService.Destination d=new RouteService.Destination("Test location",new RouteModel.P(0,0));
        check(store.quickCandidates("Home").isEmpty(),"unset shortcut");
        store.save("a","Cabin","Home",d);check(store.quickCandidates("Home").size()==1,"category match");
        store.save("b","Home","Favorite",d);check(store.quickCandidates("home").get(0).id.equals("b"),"prefer exact name");
        store.save("c","HOME","Other",d);check(store.quickCandidates("Home").size()==2,"ambiguous favorites require picker");
        check(store.quickCandidates("Work").isEmpty(),"no unintended shortcut");
        Map<String,Object> prefs=new HashMap<>();prefs.put("skin080",2);prefs.put("resumeSpotify",true);
        prefs.put("navFavorites",PlaceStore.encode(store.favorites));prefs.put("orsKey","TEST-SECRET");prefs.put("navRecent","PRIVATE");prefs.put("offlineMapFile","PRIVATE.mbtiles");prefs.put("liveMap",true);
        String encoded=SettingsArchive.encode(prefs);Map<String,Object> restored=SettingsArchive.decode(encoded);
        check(!encoded.contains("SECRET")&&!encoded.contains("PRIVATE")&&!encoded.contains("liveMap"),"exclude secrets, history, permission-like values and offline map references");
        check(restored.get("skin080").equals(2)&&restored.get("resumeSpotify").equals(true),"restore skin and autoplay choice");
        check(restored.get("roadArtwork080").equals(true)&&restored.get("navVoice").equals(false),"include effective defaults");
        check(SettingsArchive.favoriteCount(restored)==3,"round trip favorites");
        check(restored.get("quickApp080").equals(2),"default quick app");
        reject(input(new JSONObject().put("skin080",9)));reject(input(new JSONObject().put("resumeSpotify","true")));
        reject(input(new JSONObject().put("quickApp080",4)));reject(input(new JSONObject().put("accent080",123)));
        reject(input(new JSONObject().put("navFavorites","[]bad"))); // parser may accept trailing text; see strict canonical parsing below
        reject(input(new JSONObject().put("navFavorites","[{}]")));
        reject(input(new JSONObject().put("navFavorites",new JSONArray())));
        JSONArray invalid=new JSONArray(PlaceStore.encode(store.favorites));invalid.getJSONObject(0).put("lat",91);
        reject(input(new JSONObject().put("navFavorites",invalid.toString())));
        invalid=new JSONArray(PlaceStore.encode(store.favorites));invalid.getJSONObject(1).put("id","a");
        reject(input(new JSONObject().put("navFavorites",invalid.toString())));
        reject(new JSONObject().put("format","TrailOS-settings").put("schema",2).put("settings",new JSONObject()).toString());
        check(SettingsArchive.decode(input(new JSONObject().put("skin080",1).put("orsKey","IGNORE"))).size()==1,"unknown ignored, secret never written");
        System.out.println("PASS: "+n+" v1 release assertions (startup timing, quick favorites, safe backup)");
    }
}
