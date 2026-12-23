package com.trailos.dashboard;

/** Only provider-declared bounding-box coverage, never a guarantee of every tile. */
final class MapRegion {
    final double west,south,east,north;
    private MapRegion(double w,double s,double e,double n){west=w;south=s;east=e;north=n;}
    static MapRegion parse(String bounds){
        if(bounds==null)return null;
        String[] a=bounds.split(",",-1);if(a.length!=4)return null;
        try{
            double w=Double.parseDouble(a[0].trim()),s=Double.parseDouble(a[1].trim()),e=Double.parseDouble(a[2].trim()),n=Double.parseDouble(a[3].trim());
            if(!Double.isFinite(w)||!Double.isFinite(s)||!Double.isFinite(e)||!Double.isFinite(n)||w < -180||w>180||e < -180||e>180||s < -90||n>90||s>=n||e==w)return null;
            if(w>e&&w-e>=360)return null;
            return new MapRegion(w,s,e,n);
        }catch(NumberFormatException ex){return null;}
    }
    boolean covers(double lat,double lon){
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||lon < -180||lon>180)return false;
        return lat>=south&&lat<=north&&(west<=east?(lon>=west&&lon<=east):(lon>=west||lon<=east));
    }
    double area(){return (north-south)*(west<=east?east-west:360+east-west);}
    static int best(MapRegion[] regions,double lat,double lon,int selected){
        if(selected>=0&&selected<regions.length&&regions[selected]!=null&&regions[selected].covers(lat,lon))return selected;
        int best=-1;double area=Double.POSITIVE_INFINITY;
        for(int i=0;i<regions.length;i++){MapRegion r=regions[i];if(r!=null&&r.covers(lat,lon)&&r.area()<area){area=r.area();best=i;}}
        return best;
    }
    static String name(String raw){
        if(raw==null)return "";
        String v=raw.replaceAll("[\\p{Cntrl}]"," ").trim();
        return v.length()<=64?v:v.substring(0,64);
    }
}
