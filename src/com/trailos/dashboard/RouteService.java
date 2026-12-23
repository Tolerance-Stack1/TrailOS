package com.trailos.dashboard;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Explicit, bounded online requests; no background tracking or credential logging. */
final class RouteService {
    static final String BASE="https://api.heigit.org";
    static final class Destination {
        final String label;final RouteModel.P p;
        Destination(String label,RouteModel.P p){this.label=label;this.p=p;}
    }
    static final class Failure extends IOException {
        Failure(String message){super(message);}
    }
    private static JSONObject request(String path,String key,JSONObject body) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12000);c.setReadTimeout(20000);
            c.setRequestProperty("Authorization",key);
            c.setRequestProperty("Accept","application/geo+json, application/json");
            c.setRequestProperty("User-Agent","TrailOS/1.0.0");
            if(body!=null){
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                c.setRequestMethod("POST");c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
                c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int code=c.getResponseCode();
            if(code==401||code==403)throw new Failure("Routing key rejected. Check Settings.");
            if(code==429)throw new Failure("Routing service limit reached. Retry later.");
            if(code==404)throw new Failure("No matching route or location.");
            if(code<200||code>=300)throw new Failure("Service could not complete the request (HTTP "+code+").");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>12*1024*1024)throw new Failure("Response too large.");out.write(b,0,n);}
            }
            return new JSONObject(out.toString("UTF-8"));
        }finally{c.disconnect();}
    }
    static String clean(String value){
        String s=value.replaceAll("<[^>]*>","").replaceAll("[\\p{Cntrl}]+"," ").trim();
        return s.length()>240?s.substring(0,240):s;
    }
    static List<Destination> search(String key,String query,RouteModel.P bias) throws Exception{
        String path="/pelias/v1/search?size=6&text="+URLEncoder.encode(query,"UTF-8");
        if(bias!=null)path+="&focus.point.lon="+bias.lon+"&focus.point.lat="+bias.lat;
        JSONArray features=request(path,key,null).getJSONArray("features");
        List<Destination> result=new ArrayList<>();
        for(int i=0;i<Math.min(features.length(),6);i++){
            JSONObject f=features.getJSONObject(i);
            JSONArray p=f.getJSONObject("geometry").getJSONArray("coordinates");
            String label=clean(f.getJSONObject("properties").optString("label","Destination"));
            if(!label.isEmpty())result.add(new Destination(label,new RouteModel.P(p.getDouble(0),p.getDouble(1))));
        }
        return result;
    }
    static RouteModel route(String key,RouteModel.P origin,RouteModel.P end) throws Exception{
        JSONObject body=new JSONObject();
        body.put("coordinates",new JSONArray().put(new JSONArray().put(origin.lon).put(origin.lat)).put(new JSONArray().put(end.lon).put(end.lat)));
        body.put("instructions",true);body.put("instructions_format","text");body.put("language","en");body.put("units","m");
        return parse(request("/openrouteservice/v2/directions/driving-car/geojson",key,body));
    }
    static RouteModel parse(JSONObject reply) throws Exception{
        JSONObject f=reply.getJSONArray("features").getJSONObject(0),p=f.getJSONObject("properties");
        JSONObject geom=f.getJSONObject("geometry");
        if(!"LineString".equals(geom.getString("type")))throw new Failure("Unsupported route geometry.");
        JSONArray coordinates=geom.getJSONArray("coordinates");
        if(coordinates.length()>100000)throw new Failure("Route is too long for this preview.");
        List<RouteModel.P> points=new ArrayList<>();
        for(int i=0;i<coordinates.length();i++){JSONArray c=coordinates.getJSONArray(i);points.add(new RouteModel.P(c.getDouble(0),c.getDouble(1)));}
        List<RouteModel.Step> steps=new ArrayList<>();JSONArray segments=p.getJSONArray("segments");
        for(int i=0;i<segments.length();i++){
            JSONArray s=segments.getJSONObject(i).getJSONArray("steps");
            for(int j=0;j<s.length();j++){
                JSONObject st=s.getJSONObject(j);JSONArray wp=st.getJSONArray("way_points");
                steps.add(new RouteModel.Step(wp.getInt(0),wp.getInt(1),st.getInt("type"),clean(st.getString("instruction")),st.getDouble("duration")));
                if(steps.size()>10000)throw new Failure("Too many route maneuvers.");
            }
        }
        JSONObject summary=p.getJSONObject("summary");
        return new RouteModel(points,steps,summary.getDouble("distance"),summary.getDouble("duration"));
    }
}
