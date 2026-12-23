package com.trailos.dashboard;
import java.util.*;
import org.json.*;

/** Portable preference export, deliberately excludes keys, history and permissions. */
final class SettingsArchive {
    static final int LIMIT=256*1024;
    static final String[] BOOL={"autoExpand080","roadArtwork080","roadTelemetry080","matchMapSkin090","nightMap","immersive","rememberMode","resumeSpotify","vectorMap","headingUp","navVoice","navAdaptiveZoom","smoothGps"};
    static final String[] INT={"skin080","roadLayout080","accent080","quickApp080","startupMode","lastMode"};
    static Map<String,Object> select(Map<String,?> prefs)throws JSONException{
        Map<String,Object> out=new LinkedHashMap<>();
        Set<String> off=new HashSet<>(Arrays.asList("autoExpand080","roadTelemetry080","resumeSpotify","navVoice"));
        for(String key:BOOL)out.put(key,prefs.containsKey(key)?prefs.get(key):!off.contains(key));
        for(String key:INT)out.put(key,prefs.containsKey(key)?prefs.get(key):"quickApp080".equals(key)?2:0);
        out.put("navFavorites",prefs.containsKey("navFavorites")?prefs.get("navFavorites"):"[]");
        return validate(out);
    }
    static String encode(Map<String,?> prefs)throws JSONException{
        JSONObject values=new JSONObject();
        for(Map.Entry<String,Object> e:select(prefs).entrySet())values.put(e.getKey(),e.getValue());
        return new JSONObject().put("format","TrailOS-settings").put("schema",1).put("settings",values).toString(2);
    }
    static Map<String,Object> decode(String json)throws JSONException{
        if(json.length()>LIMIT)throw new JSONException("Backup too large");
        JSONTokener token=new JSONTokener(json);Object parsed=token.nextValue();
        if(!(parsed instanceof JSONObject)||token.nextClean()!=0)throw new JSONException("Invalid backup JSON");
        JSONObject root=(JSONObject)parsed;
        if(!"TrailOS-settings".equals(root.optString("format"))||!(root.opt("schema") instanceof Number)||((Number)root.opt("schema")).doubleValue()!=1)throw new JSONException("Unsupported backup format");
        JSONObject settings=root.getJSONObject("settings");Map<String,Object> values=new LinkedHashMap<>();
        Iterator<String> keys=settings.keys();while(keys.hasNext()){String key=keys.next();values.put(key,settings.get(key));}
        return validate(values);
    }
    private static Map<String,Object> validate(Map<String,Object> values)throws JSONException{
        Map<String,Object> out=new LinkedHashMap<>();
        for(String key:BOOL)if(values.containsKey(key)){
            Object v=values.get(key);if(!(v instanceof Boolean))throw new JSONException("Invalid boolean: "+key);out.put(key,v);
        }
        for(String key:INT)if(values.containsKey(key)){
            Object v=values.get(key);if(!(v instanceof Number))throw new JSONException("Invalid number: "+key);
            Number n=(Number)v;int i=n.intValue();if(n.doubleValue()!=i)throw new JSONException("Invalid integer: "+key);
            if("accent080".equals(key)){if(i!=0&&(i>>>24)!=255)throw new JSONException("Invalid accent");}
            else if("quickApp080".equals(key)){if(Appearance.quickApp(i)!=i)throw new JSONException("Invalid quick app");}
            else if(i<0||i>2)throw new JSONException("Invalid option: "+key);
            out.put(key,i);
        }
        if(values.containsKey("navFavorites")){
            Object v=values.get("navFavorites");if(!(v instanceof String))throw new JSONException("Invalid favorites");
            JSONTokener token=new JSONTokener((String)v);Object parsed=token.nextValue();
            if(!(parsed instanceof JSONArray)||token.nextClean()!=0)throw new JSONException("Invalid favorites JSON");
            JSONArray a=(JSONArray)parsed;if(a.length()>PlaceStore.FAVORITE_LIMIT)throw new JSONException("Too many favorites");
            Set<String> ids=new HashSet<>();
            for(int i=0;i<a.length();i++){
                JSONObject o=a.getJSONObject(i);
                for(String k:new String[]{"id","name","category","label"})if(!(o.opt(k) instanceof String))throw new JSONException("Invalid favorite");
                String id=o.getString("id");if(id.isEmpty()||id.length()>100||!ids.add(id))throw new JSONException("Invalid favorite ID");
                String name=o.getString("name"),category=o.getString("category"),label=o.getString("label");
                if(name.isEmpty()||category.isEmpty()||label.isEmpty()||name.length()>80||category.length()>40||label.length()>240)throw new JSONException("Invalid favorite details");
                if(!(o.opt("lat") instanceof Number)||!(o.opt("lon") instanceof Number))throw new JSONException("Invalid favorite position");
                try{new RouteModel.P(o.getDouble("lon"),o.getDouble("lat"));}catch(IllegalArgumentException e){throw new JSONException("Invalid favorite position");}
            }
            PlaceStore store=new PlaceStore((String)v,"[]");
            if(store.favorites.size()!=a.length())throw new JSONException("Invalid favorites");
            out.put("navFavorites",PlaceStore.encode(store.favorites));
        }
        if(out.isEmpty())throw new JSONException("No supported settings");
        return out;
    }
    static int favoriteCount(Map<String,Object> values)throws JSONException{
        return values.containsKey("navFavorites")?new JSONArray((String)values.get("navFavorites")).length():-1;
    }
}
