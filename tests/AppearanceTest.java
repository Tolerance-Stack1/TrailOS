package com.trailos.dashboard;
public class AppearanceTest {
 static int n;
 static void check(boolean v,String m){n++;if(!v)throw new AssertionError(m);}
 public static void main(String[] args){
  for(int i=0;i<Appearance.THEMES.length;i++){
   Appearance.Palette p=Appearance.palette(i,0);
   check(Appearance.contrast(p.text,p.key)>=4.5,"skin text contrast");
   check(Appearance.contrast(p.muted,p.key)>=4.5,"skin secondary contrast");
   check(Appearance.acceptable(p.accent,p),"skin accent contrast");
   check(Appearance.contrast(p.accent,p.bg)>=4.5,"primary button contrast");
   for(int c:Appearance.ACCENTS){if(c==0)continue;check(Appearance.palette(i,c).accent==c,"preset accent accepted");}
   check(Appearance.palette(i,0xff121212).accent==p.accent,"dark custom color fallback");
  }
  check(Appearance.theme(-1)==Appearance.TERRAIN&&Appearance.theme(100)==Appearance.TERRAIN,"bad theme fallback");
  check(Appearance.layout(-1)==Appearance.MAP_FIRST&&Appearance.layout(100)==Appearance.MAP_FIRST,"bad layout fallback");
  check(Appearance.parseHex("#aabbcc")==0xffaabbcc&&Appearance.parseHex("ABCDEF")==0xffabcdef,"custom input normalization");
  try{Appearance.parseHex("#ff");throw new AssertionError("invalid accepted");}catch(IllegalArgumentException ok){n++;}
  check(Appearance.mapWeight(0,Appearance.MAP_FIRST)>Appearance.mapWeight(0,Appearance.BALANCED),"map-first vs balanced");
  for(int width:new int[]{640,800,1024,1280}){
   float w=Appearance.fitWeight(0,Appearance.MAP_FIRST,width-24);
   check((width-24)/(1+w)>=179.9,"space reserved for compact player at "+width);
   check(w>1,"map gets majority of road width");
   check(Appearance.overlayWidth((int)((width-24)*w/(w+1)),true)<=((width-24)*w/(w+1))-119,"short viewport reserves HUD controls");
  }
  check(!Appearance.expanded(0,Appearance.MAP_FIRST,false,true,null),"auto expand disabled");
  check(Appearance.expanded(0,Appearance.MAP_FIRST,true,true,null),"active route expands");
  check(!Appearance.expanded(0,Appearance.MAP_FIRST,true,false,null),"route ends restore");
  check(Appearance.expanded(0,Appearance.MAP_ONLY,false,false,null),"full map preference");
  check(!Appearance.expanded(0,Appearance.MAP_ONLY,true,true,false),"manual collapse");
  check(Appearance.expanded(1,Appearance.MAP_FIRST,false,false,true),"Trail manual expansion");
  check(!Appearance.expanded(1,Appearance.MAP_FIRST,true,true,null),"Trail stays split");
  check(!Appearance.expanded(2,Appearance.MAP_ONLY,true,true,true),"Music never auto expands");
  check(Appearance.quickApp(0)==2&&Appearance.quickApp(4)==2&&Appearance.quickApp(-1)==2,"Maps/Waze never quick dock");
  check(Appearance.quickApp(1)==1&&Appearance.quickApp(2)==2&&Appearance.quickApp(5)==5,"valid quick apps");
  System.out.println("PASS: "+n+" appearance/layout/contrast assertions");
 }
}
