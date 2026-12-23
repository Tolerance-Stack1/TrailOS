package com.trailos.dashboard;
public class DisplayMotionTest {
 static int n;
 static void check(boolean v,String m){n++;if(!v)throw new AssertionError(m);}
 static RouteModel.P p(double meters){return new RouteModel.P(meters/111195,0);}
 static double meters(RouteModel.P p){return p.lon*111195;}
 public static void main(String[] args){
  DisplayMotion m=new DisplayMotion();
  check(m.accept(p(0),1000,1000,4,true,true,10),"initial");
  check(m.accept(p(10),2000,2000,4,true,true,10),"moving");
  check(Math.abs(meters(m.sample(2475))-5)<.001,"halfway interpolation");
  check(Math.abs(meters(m.sample(4000))-10)<.001&&!m.running(4000),"never extrapolate");
  check(!m.accept(p(11),2000,3000,4,true,true,10),"duplicate timestamp");
  check(!m.accept(p(12),3000,3000,4,true,true,0.05)&&m.held==1,"stopped drift");
  check(!m.accept(p(500),4000,4000,8,true,true,0),"hold isolated jump");
  check(m.accept(p(501),5000,5000,5,true,true,0),"consistent second fix reacquires");
  check(!m.accept(p(800),6000,6000,100,false,false,0),"hold coarse fallback briefly");
  check(m.accept(p(700),11000,11000,100,false,false,0),"allow fallback after gap");
  check(Math.abs(meters(m.sample(11000))-700)<.01,"no long synthetic motion after gap");
  m.reset();check(m.target()==null,"reset clears marker");
  System.out.println("PASS: "+n+" display-only motion assertions");
 }
}
