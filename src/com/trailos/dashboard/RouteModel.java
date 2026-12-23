package com.trailos.dashboard;

import java.util.*;

/** Immutable route and a geometry-only progress matcher. No Android or network dependencies. */
final class RouteModel {
    static final double R=6371000;
    static final class P {
        final double lon,lat;
        P(double lon,double lat){
            if(!Double.isFinite(lon)||!Double.isFinite(lat)||Math.abs(lon)>180||Math.abs(lat)>90)
                throw new IllegalArgumentException("Invalid coordinates");
            this.lon=lon;this.lat=lat;
        }
    }
    static final class Step {
        final int from,to,type; final String instruction; final double seconds;
        Step(int from,int to,int type,String instruction,double seconds){
            this.from=from;this.to=to;this.type=type;this.instruction=instruction;this.seconds=seconds;
        }
    }
    static final class Match {
        final double along,offset;
        Match(double along,double offset){this.along=along;this.offset=offset;}
    }
    final List<P> points; final List<Step> steps;
    final double[] cumulative; final double meters,seconds,length;
    RouteModel(List<P> points,List<Step> steps,double meters,double seconds){
        if(points.size()<2||points.size()>100000||steps.isEmpty()||steps.size()>10000||
            !Double.isFinite(meters)||!Double.isFinite(seconds)||meters<=0||seconds<0)
            throw new IllegalArgumentException("Invalid route");
        this.points=Collections.unmodifiableList(new ArrayList<>(points));
        this.steps=Collections.unmodifiableList(new ArrayList<>(steps));
        cumulative=new double[points.size()];
        for(int i=1;i<points.size();i++)cumulative[i]=cumulative[i-1]+distance(points.get(i-1),points.get(i));
        length=cumulative[cumulative.length-1];
        if(length<1||!Double.isFinite(length))throw new IllegalArgumentException("Empty geometry");
        int prior=0;
        for(Step s:steps){
            if(s.from<prior||s.from<0||s.to<s.from||s.to>=points.size()||s.instruction==null||s.instruction.isEmpty()||s.seconds<0||!Double.isFinite(s.seconds))
                throw new IllegalArgumentException("Invalid maneuver");
            prior=s.from;
        }
        this.meters=meters;this.seconds=seconds;
    }
    static double deltaLon(double d){return ((d+540)%360)-180;}
    static double distance(P a,P b){
        double dy=Math.toRadians(b.lat-a.lat),dx=Math.toRadians(deltaLon(b.lon-a.lon));
        double h=Math.sin(dy/2)*Math.sin(dy/2)+Math.cos(Math.toRadians(a.lat))*Math.cos(Math.toRadians(b.lat))*Math.sin(dx/2)*Math.sin(dx/2);
        return 2*R*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));
    }
    /** Only match near prior route progress, to reduce jumps across loops/intersections. */
    Match match(P p,double low,double high,double expected){
        low=Math.max(0,Math.min(length,low));high=Math.min(length,Math.max(low,high));
        int start=Arrays.binarySearch(cumulative,low);
        start=start>=0?Math.max(0,start-1):Math.max(0,-start-2);
        double best=Double.POSITIVE_INFINITY,bestOffset=Double.POSITIVE_INFINITY,along=low;
        double xscale=R*Math.PI/180*Math.max(.001,Math.cos(Math.toRadians(p.lat))),yscale=R*Math.PI/180;
        for(int i=start;i<points.size()-1&&cumulative[i]<=high;i++){
            double seg=cumulative[i+1]-cumulative[i];
            if(seg<.001)continue;
            P a=points.get(i),b=points.get(i+1);
            double ax=deltaLon(a.lon-p.lon)*xscale,ay=(a.lat-p.lat)*yscale;
            double dx=deltaLon(b.lon-a.lon)*xscale,dy=(b.lat-a.lat)*yscale;
            double den=dx*dx+dy*dy;
            if(den<.000001)continue;
            double minT=Math.max(0,(low-cumulative[i])/seg),maxT=Math.min(1,(high-cumulative[i])/seg);
            if(maxT<minT)continue;
            double t=Math.max(minT,Math.min(maxT,-(ax*dx+ay*dy)/den));
            double d=Math.hypot(ax+t*dx,ay+t*dy),at=cumulative[i]+t*seg;
            double score=d+Math.min(12,Math.abs(at-expected)*.025);
            if(score<best){best=score;along=at;bestOffset=d;}
        }
        return new Match(along,bestOffset);
    }
    int nextStep(double along){
        // Departure is not a turn. Keep a maneuver until the route progress is beyond it.
        for(int i=0;i<steps.size();i++){
            Step s=steps.get(i);
            if(s.type==11)continue;
            if(s.type==10||cumulative[s.from]+12>=along)return i;
        }
        return steps.size()-1;
    }
    double toStep(int step,double along){return Math.max(0,cumulative[steps.get(step).from]-along);}
    double remainingMeters(double along){return Math.max(0,meters*(1-along/length));}
    double remainingSeconds(double along){
        double sum=0,total=0;
        for(Step s:steps){
            double a=cumulative[s.from],b=cumulative[s.to];
            total+=s.seconds;
            if(b>a)sum+=s.seconds*Math.max(0,Math.min(1,(b-along)/(b-a)));
        }
        return total>0?Math.max(0,seconds*sum/total):Math.max(0,seconds*(1-along/length));
    }
    boolean arrived(P p,double along){return length-along<=35&&distance(p,points.get(points.size()-1))<=35;}
}
