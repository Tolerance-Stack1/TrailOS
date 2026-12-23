package com.trailos.dashboard;

/** Basemap pigments; independent of user accent, route geometry, and map source. */
final class MapPalette {
    final String bg,land,water,road,edge,major,building,trail,label;
    private MapPalette(String bg,String land,String water,String road,String edge,String major,String building,String trail,String label){
        this.bg=bg;this.land=land;this.water=water;this.road=road;this.edge=edge;this.major=major;this.building=building;this.trail=trail;this.label=label;
    }
    static MapPalette of(int skin,boolean night,boolean match){
        if(!match)return night?
            new MapPalette("#142329","#213b33","#183e52","#b2b8b5","#34464e","#e6b66d","#405058","#c8a987","#e6e8e5"):
            new MapPalette("#f3f0e6","#dce8cb","#a9d2e1","#ffffff","#d1cbbb","#e7bf7b","#dcd4c9","#987f5c","#3b494a");
        switch(Appearance.theme(skin)){
            case Appearance.FOCUS:return night?
                new MapPalette("#15212d","#253b42","#183a51","#a7b9c7","#32495a","#91c8ed","#354653","#9eaebf","#e8f3fa"):
                new MapPalette("#eff4f7","#d8e8e6","#b1d8eb","#ffffff","#b9cbd5","#b8d9f0","#d9e1e7","#6c8495","#263c4e");
            case Appearance.HERITAGE:return night?
                new MapPalette("#241e19","#353d2c","#203d48","#c5b6a2","#51443a","#e8b07d","#43382f","#d0ac88","#f5e5cd"):
                new MapPalette("#f6ecdf","#e5e6c9","#b6d0d4","#fffdfa","#cdbca7","#eab986","#e4d6c6","#997654","#493b30");
            default:return night?
                new MapPalette("#18251e","#293f2e","#1b3c4a","#b9c5b0","#3d5042","#e8c58c","#39483c","#c5b389","#edf0db"):
                new MapPalette("#f5f0e4","#d8e8ca","#acd2db","#fffdf8","#c4cbb7","#e7c591","#dfdecf","#86724d","#33463a");
        }
    }
    // Change only known non-road areas in the provider's online style. Preserve
    // labels, road widths/colors, filters, expressions, visibility, resources and attribution.
    String onlineFill(String id){
        if("park".equals(id)||"landcover_wood".equals(id)||"landcover_grass".equals(id)||"landcover_forest".equals(id))return land;
        if("water".equals(id)||"water_intermittent".equals(id))return water;
        if("building".equals(id)||"building-top".equals(id))return building;
        return null;
    }
}
