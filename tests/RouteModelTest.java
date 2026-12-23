package com.trailos.dashboard;
import java.util.*;
public final class RouteModelTest {
  static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
  static RouteModel.P p(double x,double y){return new RouteModel.P(x,y);}
  public static void main(String[] args){
    List<RouteModel.P> pts=Arrays.asList(p(0,0),p(.001,0),p(.002,0),p(.002,.001));
    RouteModel r=new RouteModel(pts,Arrays.asList(new RouteModel.Step(0,2,11,"Depart",20),new RouteModel.Step(2,3,1,"Turn left",10),new RouteModel.Step(3,3,10,"Arrive",0)),334,30);
    RouteModel.Match m=r.match(p(.001,0),0,300,110);
    check(Math.abs(m.along-111)<2&&m.offset<1,"on-route projection");
    check(r.nextStep(m.along)==1,"next instruction skips departure");
    check(r.toStep(1,m.along)>105,"turn distance");
    check(Math.abs(r.remainingMeters(m.along)-223)<3,"remaining distance");
    check(Math.abs(r.remainingSeconds(m.along)-20)<1,"remaining time");
    check(r.match(p(.001,.001),0,200,111).offset>100,"off route detection");
    check(!r.arrived(p(.002,.001),100),"prevent premature end on loop");
    check(r.arrived(p(.002,.001),r.length-2),"arrival near end");
    check(r.nextStep(240)==2,"advance after turn");
    RouteModel loop=new RouteModel(Arrays.asList(p(0,0),p(.001,0),p(.001,.001),p(0,.001),p(0,0),p(-.001,0)),Arrays.asList(new RouteModel.Step(0,5,11,"Depart",60),new RouteModel.Step(5,5,10,"Arrive",0)),560,60);
    check(loop.match(p(0,0),0,120,0).along<5,"loop does not jump to later crossing");
    check(RouteModel.distance(p(179.999,0),p(-179.999,0))<230,"dateline distance");
    boolean rejected=false;try{new RouteModel(pts,Arrays.asList(new RouteModel.Step(0,99,0,"Bad",1)),100,1);}catch(IllegalArgumentException e){rejected=true;}
    check(rejected,"malformed indices rejected");
    System.out.println("PASS: 12 route geometry and progress assertions");
  }
}
