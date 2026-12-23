package com.trailos.dashboard;

/** GPS-course display only; never feeds route progress or vehicle control. */
final class VehicleHeading {
    private long stamp=Long.MIN_VALUE;
    private double angle;
    private boolean valid;
    static boolean eligible(boolean precise,boolean speedKnown,double speed,boolean bearingKnown,double bearing,double speedError,double bearingError){
        return precise&&speedKnown&&bearingKnown&&Double.isFinite(speed)&&speed>=2
            &&Double.isFinite(bearing)&&bearing>=0&&bearing<360
            &&Double.isFinite(speedError)&&speedError>=0&&speedError<=2
            &&Double.isFinite(bearingError)&&bearingError>=0&&bearingError<=30;
    }
    static double wrap(double a){return (a%360+360)%360;}
    static double blend(double previous,double next){return wrap(previous+.45*(wrap(next-previous+180)-180));}
    void accept(long timeMs,boolean good,double next){
        if(timeMs<stamp)return;
        if(!good){valid=false;stamp=timeMs;return;}
        if(timeMs==stamp&&valid)return;
        angle=valid&&timeMs-stamp<=10000?blend(angle,next):wrap(next);stamp=timeMs;valid=true;
    }
    boolean visible(long nowMs){return valid&&nowMs>=stamp&&nowMs-stamp<=10000;}
    double angle(){return angle;}
    void reset(){valid=false;stamp=Long.MIN_VALUE;angle=0;}
}
