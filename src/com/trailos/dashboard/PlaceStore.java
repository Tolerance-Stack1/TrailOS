package com.trailos.dashboard;
import java.util.*;
import org.json.*;

/** Pure local, bounded favorite and recent stores; serialized in private preferences. */
final class PlaceStore {
    static final int FAVORITE_LIMIT=100, RECENT_LIMIT=20;
    static final class Place {
        final String id,name,category; final RouteService.Destination destination;
        Place(String id,String name,String category,RouteService.Destination destination){
            this.id=id;this.name=clean(name,80);this.category=clean(category,40);this.destination=destination;
            if(this.name.isEmpty()||this.category.isEmpty()||id.isEmpty()||destination==null)throw new IllegalArgumentException("Invalid place");
        }
        String label(){return name+"  ·  "+category;}
    }
    static String clean(String s,int max){
        String v=s==null?"":s.replaceAll("[\\p{Cntrl}]"," ").trim();return v.substring(0,Math.min(v.length(),max));
    }
    final List<Place> favorites=new ArrayList<>(), recent=new ArrayList<>();
    PlaceStore(String fav,String rec){read(fav,favorites,FAVORITE_LIMIT);read(rec,recent,RECENT_LIMIT);}
    private static void read(String json,List<Place> out,int max){
        try{JSONArray a=new JSONArray(json);for(int i=0;i<a.length()&&out.size()<max;i++)try{
            JSONObject o=a.getJSONObject(i);
            RouteService.Destination d=new RouteService.Destination(clean(o.getString("label"),240),new RouteModel.P(o.getDouble("lon"),o.getDouble("lat")));
            Place p=new Place(o.getString("id"),o.getString("name"),o.getString("category"),d);
            out.add(p);
        }catch(Exception ignored){}}catch(Exception ignored){}
    }
    static String encode(List<Place> list){
        JSONArray a=new JSONArray();for(Place p:list)try{a.put(new JSONObject().put("id",p.id).put("name",p.name).put("category",p.category)
            .put("label",p.destination.label).put("lat",p.destination.p.lat).put("lon",p.destination.p.lon));}catch(JSONException e){throw new IllegalStateException(e);}
        return a.toString();
    }
    boolean save(String id,String name,String category,RouteService.Destination d){
        Place p=new Place(id==null?UUID.randomUUID().toString():id,name,category,d);
        for(int i=0;i<favorites.size();i++)if(favorites.get(i).id.equals(p.id)){favorites.set(i,p);return true;}
        if(favorites.size()>=FAVORITE_LIMIT)return false;favorites.add(p);return true;
    }
    List<Place> quickCandidates(String name){
        List<Place> exact=new ArrayList<>(),category=new ArrayList<>();
        for(Place p:favorites){if(name.equalsIgnoreCase(p.name))exact.add(p);if(name.equalsIgnoreCase(p.category))category.add(p);}
        return exact.isEmpty()?category:exact;
    }
    void remove(String id){favorites.removeIf(p->p.id.equals(id));}
    void remember(RouteService.Destination d){
        recent.removeIf(p->RouteModel.distance(p.destination.p,d.p)<15);
        recent.add(0,new Place(UUID.randomUUID().toString(),d.label,"Recent",d));
        while(recent.size()>RECENT_LIMIT)recent.remove(recent.size()-1);
    }
}
