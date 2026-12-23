package com.trailos.dashboard;
public class PlaceStoreTest {
 static int n;
 static void check(boolean v,String m){n++;if(!v)throw new AssertionError(m);}
 static RouteService.Destination p(String label,double lon){return new RouteService.Destination(label,new RouteModel.P(lon,35));}
 public static void main(String[] args){
  PlaceStore s=new PlaceStore("[]","[]");check(s.save(null,"Home","Home",p("Destination",-80)),"save");
  String id=s.favorites.get(0).id;check(s.save(id,"Cabin","Camp",p("Destination",-80))&&s.favorites.size()==1,"edit");
  s.remember(p("A",-80));s.remember(p("B",-80.00001));check(s.recent.size()==1&&s.recent.get(0).name.equals("B"),"dedupe");
  for(int i=0;i<30;i++)s.remember(p("R"+i,-80+i*.01));check(s.recent.size()==20,"bounded history");
  PlaceStore t=new PlaceStore(PlaceStore.encode(s.favorites),PlaceStore.encode(s.recent));
  check(t.favorites.size()==1&&t.favorites.get(0).name.equals("Cabin"),"favorite persists");
  check(t.recent.size()==20&&t.recent.get(0).name.equals("R29"),"recents persist");
  t.remove(id);check(t.favorites.isEmpty(),"remove");
  try{s.save(null,"","Home",p("X",-80));throw new AssertionError("blank accepted");}catch(IllegalArgumentException ok){n++;}
  check(new PlaceStore("bad","bad").recent.isEmpty(),"corrupt data handled");
  System.out.println("PASS: "+n+" favorite / recent assertions");
 }
}
