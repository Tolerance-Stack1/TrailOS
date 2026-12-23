package com.trailos.dashboard;
public class NavigationZoomTest {
    private static int n;
    private static void check(boolean value,String msg){n++;if(!value)throw new AssertionError(msg);}
    public static void main(String[] args){
        double slowFar=NavigationZoom.desired(4,true,3000),fastFar=NavigationZoom.desired(32,true,3000);
        double near=NavigationZoom.desired(4,true,30),fastNear=NavigationZoom.desired(32,true,30);
        check(slowFar>fastFar,"zoom out on motorway");
        check(near>slowFar,"zoom in near turn");
        check(fastNear>fastFar&&near>fastNear,"distance and speed both influence target");
        check(near<=17.85&&fastFar>=15.25,"reasonable bounds");
        check(NavigationZoom.desired(Double.NaN,false,500)==NavigationZoom.desired(18,true,500),"unreliable speed conservative default");
        check(Double.isFinite(NavigationZoom.desired(Double.NaN,true,Double.NaN)),"invalid speed/distance safely handled");
        NavigationZoom z=new NavigationZoom();check(!z.applies(true),"not during free map");
        z.begin(5,true,900,10000);check(z.applies(true),"start guidance immediately targets driving zoom");
        double initial=z.target();
        check(!z.update(5,true,15,11000,true)&&z.target()==initial,"minimum time between zoom changes");
        check(z.update(5,true,15,14000,true)&&z.target()>initial,"approach updates when stable");
        double close=z.target();
        check(!z.update(5,true,20,18000,true)&&z.target()==close,"hysteresis suppresses jitter");
        z.manualOverride();check(z.manual()&&!z.applies(true),"manual zoom override");
        check(!z.update(30,true,2000,23000,true)&&z.target()==close,"manual zoom does not fight driver");
        z.recenter();check(!z.manual()&&z.update(30,true,2000,24000,true),"recenter restores adaptive mode");
        check(!z.applies(false),"panning prevents adaptive control");
        check(!z.update(4,true,12,29000,false),"no adaptive change while browsing");
        z.pause();check(!z.applies(true),"invalid GPS or hidden guidance suspends");
        check(z.update(4,true,12,30000,true)&&z.applies(true),"fresh matched fix restores");
        z.enable(false);check(!z.applies(true),"settings toggle off");
        z.enable(true);check(z.update(4,true,2000,31000,true),"settings on retargets");
        z.end();check(!z.applies(true)&&!z.session(),"clear/arrival ends camera session");
        System.out.println("PASS: "+n+" adaptive camera policy assertions");
    }
}
