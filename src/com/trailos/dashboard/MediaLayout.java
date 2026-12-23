package com.trailos.dashboard;

/** DP sizing policy. Reserve text room; use the largest square artwork that fits. */
final class MediaLayout {
    static int artwork(int w,int h,boolean music,boolean enabled){
        if(w<=0||h<=0||(!music&&!enabled))return 0;
        int side=music?Math.min(340,Math.min(h,Math.max(0,w-220-16))):Math.min(240,Math.min(w-4,h-120));
        return side>=48?side:0;
    }
    static int roadTitle(int width){return width>=260?23:width>=200?21:18;}
}
