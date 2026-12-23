package com.trailos.dashboard;

/** Display-only interpolation; does not predict or change measured fixes. */
final class DisplayMotion {
    private RouteModel.P from, to, rejected;
    private long started, duration, lastTime=Long.MIN_VALUE;
    private double lastAccuracy;
    int animated, held, rejectedCount;
    void reset(){from=to=rejected=null;lastTime=Long.MIN_VALUE;duration=0;}
    RouteModel.P target(){return to;}
    RouteModel.P sample(long now){
        if(to==null||from==null||duration<=0)return to;
        double t=Math.max(0,Math.min(1,(now-started)/(double)duration));
        double delta=((to.lon-from.lon+540)%360)-180;
        return new RouteModel.P(((from.lon+delta*t+540)%360)-180,from.lat+(to.lat-from.lat)*t);
    }
    boolean running(long now){return to!=null&&duration>0&&now-started<duration;}
    long duration(){return duration;}
    boolean accept(RouteModel.P p,long fixTime,long now,double accuracy,boolean precise,boolean reliableSpeed,double speed){
        if(to!=null&&fixTime<=lastTime)return false;
        if(to!=null&&!precise&&fixTime-lastTime<=4000){rejectedCount++;return false;}
        if(to==null||!precise||lastTime==Long.MIN_VALUE||fixTime-lastTime>4000){
            if(to!=null&&fixTime<lastTime)return false;
            from=to=p;started=now;duration=0;lastTime=fixTime;lastAccuracy=accuracy;rejected=null;return true;
        }
        if(fixTime<=lastTime)return false;
        long dt=fixTime-lastTime;
        double distance=RouteModel.distance(to,p);
        double max=Math.max(45,Math.max(0,speed)*dt/1000+accuracy+lastAccuracy+30);
        // Hold one implausible measurement. Two consistent measurements can reacquire.
        if(distance>max&&(rejected==null||RouteModel.distance(rejected,p)>Math.max(25,accuracy*2+Math.max(0,speed)*dt/1000))){
            rejected=p;rejectedCount++;return false;
        }
        rejected=null;lastTime=fixTime;lastAccuracy=accuracy;
        if(reliableSpeed&&speed<0.65&&distance<=Math.max(3,Math.min(8,accuracy))){
            held++;return false;
        }
        from=sample(now);to=p;started=now;
        duration=Math.max(250,Math.min(1000,dt-50));animated++;return true;
    }
}
