package com.trailos.dashboard;

/** Pure adaptive camera policy. Changing a route does not reset a driver's manual override. */
final class NavigationZoom {
    static final long MIN_INTERVAL_MS=4000;
    private boolean session, enabled=true, manual, fresh;
    private long changed=-1;
    private double target=16.5;
    static double desired(double speedMps, boolean speedReliable, double meters){
        double speed=speedReliable&&Double.isFinite(speedMps)?Math.max(0,Math.min(55,speedMps)):18;
        double base=16.65-1.35*Math.max(0,Math.min(1,(speed-7)/29));
        double horizon=Math.max(200,speed*16);
        double approach=Double.isFinite(meters)?Math.max(0,Math.min(1,1-meters/horizon)):0;
        double zoom=base+1.2*approach;
        return Math.max(15.25,Math.min(17.85,Math.round(zoom*4)/4.0));
    }
    void begin(double speed,boolean reliable,double meters,long now){
        session=true;manual=false;fresh=true;target=desired(speed,reliable,meters);changed=now;
    }
    void end(){session=false;manual=false;fresh=false;changed=-1;}
    void enable(boolean value){if(enabled!=value){enabled=value;if(value){manual=false;changed=-1;}}}
    void manualOverride(){if(session)manual=true;}
    void recenter(){if(session){manual=false;changed=-1;}}
    void pause(){fresh=false;}
    boolean update(double speed,boolean reliable,double meters,long now,boolean following){
        if(!session)return false;
        fresh=true;
        if(!enabled||manual||!following)return false;
        double next=desired(speed,reliable,meters);
        if(changed<0||(now-changed>=MIN_INTERVAL_MS&&Math.abs(next-target)>=.49)){
            target=next;changed=now;return true;
        }
        return false;
    }
    boolean applies(boolean following){return session&&enabled&&!manual&&fresh&&following;}
    boolean session(){return session;}
    boolean enabled(){return enabled;}
    boolean manual(){return manual;}
    double target(){return target;}
}
