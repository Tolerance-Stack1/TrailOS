package com.trailos.dashboard;

/** Versioned local appearance and layout policy; no Android or location dependencies. */
final class Appearance {
    static final int TERRAIN=0, FOCUS=1, HERITAGE=2;
    static final int MAP_FIRST=0, BALANCED=1, MAP_ONLY=2;
    static final String[] THEMES={"Terrain","Focus","Heritage"};
    static final String[] LAYOUTS={"Map first","Balanced","Full map"};
    static final String[] ACCENT_NAMES={"Skin default","Amber","Copper","Ice blue","Sage","Parchment"};
    static final int[] ACCENTS={0,0xfff0b460,0xfff49772,0xff73d9f4,0xffb6d59c,0xfff6e1b3};
    static final class Palette {
        final int bg,card,key,edge,text,muted,accent,route,radius;
        final String brand;
        Palette(int bg,int card,int key,int edge,int text,int muted,int accent,int route,int radius,String brand){
            this.bg=bg;this.card=card;this.key=key;this.edge=edge;this.text=text;this.muted=muted;this.accent=accent;this.route=route;this.radius=radius;this.brand=brand;
        }
        Palette withAccent(int c){return new Palette(bg,card,key,edge,text,muted,c,route,radius,brand);}
    }
    private static final Palette[] PALETTES={
        new Palette(0xff101813,0xff202b22,0xff303d2b,0xff54654a,0xfff6efe0,0xffc5cebb,0xffe8c58c,0xffe5b96c,11,"sans-serif-condensed"),
        new Palette(0xff0c141c,0xff17242f,0xff263644,0xff466074,0xfff4f8fa,0xffb7ccd6,0xff79ddf8,0xff45c9e9,15,"sans-serif-medium"),
        new Palette(0xff171510,0xff29251d,0xff383125,0xff6b5940,0xffffedcc,0xffd1bea1,0xfff39e6f,0xffef8c56,7,"serif")
    };
    static int theme(int n){return n>=0&&n<THEMES.length?n:TERRAIN;}
    static int layout(int n){return n>=0&&n<LAYOUTS.length?n:MAP_FIRST;}
    static Palette palette(int theme,int accent){
        Palette p=PALETTES[theme(theme)];int c=accent|0xff000000;
        return accent!=0&&acceptable(c,p)?p.withAccent(c):p;
    }
    static int parseHex(String input){
        if(input==null||!input.trim().matches("#?[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Use six hex digits, e.g. #E8C58C.");
        String v=input.trim();if(v.startsWith("#"))v=v.substring(1);
        return (int)(0xff000000L|Long.parseLong(v,16));
    }
    static boolean acceptable(int c,Palette p){return contrast(c,p.bg)>=4.5&&contrast(c,p.card)>=4.5&&contrast(c,p.key)>=4.5;}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private static double linear(int v){double s=v/255.0;return s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);}
    private static double luminance(int color){return .2126*linear((color>>16)&255)+.7152*linear((color>>8)&255)+.0722*linear(color&255);}
    static boolean expanded(int mode,int layout,boolean autoExpand,boolean guiding,Boolean override){
        if(mode==2)return false;
        if(override!=null)return override;
        return mode==0&&(layout(layout)==MAP_ONLY||(autoExpand&&guiding));
    }
    static float mapWeight(int mode,int layout){return mode==1?2.3f:layout(layout)==BALANCED?2.0f:3.55f;}
    /** Only native navigation in the dock; Google Maps and Waze stay in app drawer. */
    static int quickApp(int requested){return requested>=1&&requested<=8&&requested!=4?requested:2;}
    static int overlayWidth(int availableDp,boolean shortMap){
        int reserve=shortMap?120:70;return Math.max(0,Math.min(shortMap?390:460,Math.min(availableDp-reserve,Math.max(280,(int)(availableDp*.60)))));
    }
    static float fitWeight(int mode,int layout,int availableDp){
        float desired=mapWeight(mode,layout);int minPanel=mode==1?248:180;
        if(availableDp<=minPanel+220)return Math.max(1.0f,Math.min(desired,(availableDp-minPanel)/(float)minPanel));
        return Math.min(desired,(availableDp-minPanel)/(float)minPanel);
    }
}
