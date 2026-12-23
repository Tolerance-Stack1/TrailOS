package com.trailos.dashboard;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.BackgroundLayer;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import static org.maplibre.android.style.layers.PropertyFactory.*;
import static org.maplibre.android.style.layers.Property.*;

/** Lifecycle-aware MapLibre native vector map. Existing raster renderer remains an explicit fallback. */
public final class LiveMapView extends FrameLayout {
    static final String DAY = "https://tiles.openfreemap.org/styles/liberty";
    static final String NIGHT = "https://tiles.openfreemap.org/styles/dark";
    private static final String FIX = "trailos-vehicle", TRACK = "trailos-track", WAYPOINTS = "trailos-waypoints", ROUTE="trailos-route", DESTINATION="trailos-destination", DEST_ICON="trailos-destination-pin";
    private static final int BG = 0xff101d25, BLUE = 0xff56c9f5, AMBER = 0xffeda958, GRAY = 0xff89969b;
    private final RasterMapView raster;
    private final TextView status, attribution;
    private MapView nativeView;
    private MapLibreMap map;
    private Style currentStyle;
    private boolean sdkInitialized, nativeRunning, closed, vector = true, engineFailed;
    private boolean enabled, active, network, following = true, headingUp = true, night = true;
    private boolean cached, showTrail, styleRequested, styleLoaded, styleFailed, frameRendered;
    private boolean renderedFully, lastMarkerFresh;
    private int styleGeneration, frames;
    private int hudInset;
    private String failure = "", engineError = "";
    private String requestedUrl = "";
    private double zoom = 15.0, bearing = 0;
    private boolean validCourse, courseAcquired;
    private final VehicleHeading vehicleHeading=new VehicleHeading();
    private boolean arrowReady, lastMarkerArrow; private int tintedLayers;
    private int mapSkin=Appearance.TERRAIN; private boolean matchingSkin=true;
    private Location fix;
    private RouteModel route;
    private RouteModel.P savedPlace;
    private boolean savedPlacePending;
    private boolean previewPending, destinationLoaded, destinationLayerReady;
    private final NavigationZoom navigationZoom=new NavigationZoom();
    private final DisplayMotion motion=new DisplayMotion();
    private boolean smoothGps=true, forceLocal;
    private java.io.File localFile;
    private long localSize;
    private String offlineSummary="Imported offline map files: 0";
    private int downloadedRegions;
    private final Runnable markerFrame=new Runnable(){public void run(){
        if(closed||!nativeRunning||usingRaster()||!smoothGps)return;
        updateMarkerPosition();
        if(motion.running(SystemClock.elapsedRealtime()))postDelayed(this,50);
    }};
    public void setSmoothGps(boolean value){
        smoothGps=value;resetMotion();updateMarker();if(following)moveToFix(true);
    }
    public boolean smoothGps(){return smoothGps;}
    private void resetMotion(){
        removeCallbacks(markerFrame);motion.reset();
        if(fix!=null)motion.accept(new RouteModel.P(fix.getLongitude(),fix.getLatitude()),fix.getElapsedRealtimeNanos()/1000000,SystemClock.elapsedRealtime(),fix.getAccuracy(),false,false,0);
    }
    public String styleUrl(){return night?NIGHT:DAY;}
    public LatLng offlineCenter(){
        if(map!=null&&map.getCameraPosition()!=null)return map.getCameraPosition().target;
        return fix==null?null:new LatLng(fix.getLatitude(),fix.getLongitude());
    }
    private boolean localWanted(){return localFile!=null&&localFile.isFile()&&(forceLocal||!network);}
    private String desiredStyleKey(){return (localWanted()?"local:"+localFile.getAbsolutePath()+":"+night:styleUrl())+":"+mapSkin+":"+matchingSkin;}
    public void setMapTheme(int skin,boolean match){mapSkin=Appearance.theme(skin);matchingSkin=match;if(map!=null&&nativeRunning&&!usingRaster())applyStyle();}
    public void setLocalMap(java.io.File f,boolean force,int count,long bytes){
        localFile=f;forceLocal=force;downloadedRegions=count;localSize=bytes;
        offlineSummary="Imported offline map files: "+count+" | Selected: "+(f!=null)+" | Prefer local: "+force+" | Storage MB: "+String.format(Locale.US,"%.1f",bytes/1000000.0);
        updateConnectivity();
        if(map!=null&&nativeRunning&&!usingRaster()&&!desiredStyleKey().equals(requestedUrl))applyStyle();
        updateUi();
    }
    private void updateAttribution(){
        attribution.setText((route==null?"":"© openrouteservice / HeiGIT · ")+(localWanted()?"© OpenStreetMap contributors · Shortbread":"© OpenFreeMap · © OpenMapTiles · © OpenStreetMap"));
    }
    public boolean internetAvailable(){return network;}

    private List<TripStore.Point> trip = Collections.emptyList();

    public LiveMapView(Context context) {
        super(context);
        setBackgroundColor(BG);
        raster = new RasterMapView(context);
        raster.setVisibility(GONE);
        addView(raster, new LayoutParams(-1,-1));

        status = new TextView(context);
        status.setTextSize(12);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setTextColor(Color.WHITE);
        status.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        status.setPadding(dp(10),dp(6),dp(10),dp(6));
        status.setBackground(rounded(MainActivity.CARD,dp(7)));status.setTextColor(MainActivity.TEXT);
        status.setGravity(Gravity.CENTER);
        status.setElevation(dp(3));
        LayoutParams sp = new LayoutParams(-2,-2,Gravity.TOP | Gravity.START);
        sp.setMargins(dp(8),dp(8),dp(8),dp(8));
        addView(status,sp);

        attribution = new TextView(context);
        attribution.setText("© OpenFreeMap · © OpenMapTiles · © OpenStreetMap");
        attribution.setTextSize(10);
        attribution.setTextColor(0xfff1f1e9);
        attribution.setPadding(dp(5),dp(4),dp(5),dp(4));
        attribution.setBackground(rounded(0xe51b2930,dp(4)));
        attribution.setElevation(dp(3));
        attribution.setContentDescription("Map data attribution and copyright");
        attribution.setOnClickListener(v -> {
            try { context.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright"))); }
            catch(Exception ignored) {}
        });
        LayoutParams ap = new LayoutParams(-2,-2,Gravity.BOTTOM | Gravity.END);
        ap.setMargins(dp(4),dp(4),dp(4),dp(4));
        addView(attribution,ap);
        updateUi();
    }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        status.setMaxWidth(Math.max(dp(100),w-dp(h<dp(248)?120:68)));
        attribution.setMaxWidth(Math.max(dp(120),w-dp(48)));
    }
    public void setHudInset(int topPx){
        int top=Math.max(0,topPx);if(top==hudInset)return;hudInset=top;
        if(map!=null)try{map.setPadding(0,hudInset,0,0);}catch(RuntimeException ignored){}
    }
    private int dp(float x){return Math.round(getResources().getDisplayMetrics().density*x);}
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private boolean usingRaster(){return !vector || engineFailed;}
    public boolean isUsingVector(){return !usingRaster();}
    public void setVectorEngine(boolean useVector){
        if (closed) return;
        if (vector == useVector && !(useVector && engineFailed)) return;
        vector=useVector;
        if(useVector && engineFailed) {
            engineFailed=false; engineError=""; destroyNative();
        }
        following=true;
        sync();
    }
    public void setHeadingUp(boolean value) {
        headingUp=value;
        if(!value){bearing=0;courseAcquired=false;}
        updateCourse();
        if(map!=null && !usingRaster() && nativeRunning) {
            if(following && fix!=null) moveToFix(false);
            else {
                CameraPosition current=map.getCameraPosition();
                if(current!=null) map.easeCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(current).bearing(headingUp?bearing:0).tilt(0).build()),300);
            }
        }
        updateUi();
    }
    public void setNight(boolean n){
        if(night==n) return;
        night=n;
        raster.setNight(n);
        if(map!=null && nativeRunning && !usingRaster()) applyStyle();
        updateUi();
    }
    public void setNetworkAvailable(boolean available){
        if(network==available)return;
        network=available;
        raster.setNetworkAvailable(available);
        updateConnectivity();
        if(map!=null && nativeRunning && !usingRaster() && (!desiredStyleKey().equals(requestedUrl)||(available&&(styleFailed||!styleRequested)))) applyStyle();
        updateUi();
    }
    public void setActive(boolean value) {
        if(closed || active==value) return;
        active=value;
        sync();
    }
    public void setEnabledMap(boolean value) {
        if(closed || enabled==value) return;
        enabled=value;
        if(!enabled){fix=null;vehicleHeading.reset();resetMotion();cached=false;following=true;validCourse=false;courseAcquired=false;bearing=0;}
        raster.setEnabledMap(value);
        sync();
    }
    public boolean isEnabledMap(){return enabled;}
    public void clearFix(){
        fix=null;vehicleHeading.reset();resetMotion();cached=false;following=true;validCourse=false;courseAcquired=false;bearing=0;
        raster.clearFix();
        sync();
    }
    public void setTrail(boolean show,List<TripStore.Point> points){
        showTrail=show;
        // Copy to protect the renderer from mutation while callbacks update the style.
        trip=points==null?Collections.emptyList():new ArrayList<>(points);
        raster.setTrail(show,trip);
        if(nativeRunning && !usingRaster()) updateTrack();
    }
    public void updateFix(Location l,boolean isCached){
        if(closed || !enabled || l==null)return;
        fix=new Location(l);cached=isCached;
        boolean precise=!cached&&fix.hasAccuracy()&&fix.getAccuracy()<=25&&!LocationManager.NETWORK_PROVIDER.equals(fix.getProvider())
            &&SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()<10_000_000_000L;
        boolean speedReliable=precise&&fix.hasSpeed()&&fix.hasSpeedAccuracy()&&fix.getSpeedAccuracyMetersPerSecond()<=2;
        boolean changed;
        if(!smoothGps||!active||!nativeRunning){resetMotion();changed=true;}
        else changed=motion.accept(new RouteModel.P(fix.getLongitude(),fix.getLatitude()),fix.getElapsedRealtimeNanos()/1000000,
            SystemClock.elapsedRealtime(),fix.getAccuracy(),precise,speedReliable,speedReliable?fix.getSpeed():0);
        raster.updateFix(fix,cached);
        vehicleHeading.accept(fix.getElapsedRealtimeNanos()/1000000,VehicleHeading.eligible(precise,fix.hasSpeed()&&fix.hasSpeedAccuracy(),fix.hasSpeed()?fix.getSpeed():0,
            fix.hasBearing()&&fix.hasBearingAccuracy(),fix.hasBearing()?fix.getBearing():0,fix.hasSpeedAccuracy()?fix.getSpeedAccuracyMetersPerSecond():Double.NaN,
            fix.hasBearingAccuracy()?fix.getBearingAccuracyDegrees():Double.NaN),fix.hasBearing()?fix.getBearing():0);
        updateCourse();
        boolean wasRunning=nativeRunning;
        sync();
        if(wasRunning && nativeRunning && map!=null && !usingRaster()){
            updateMarker();
            if(changed){
                removeCallbacks(markerFrame);
                if(smoothGps&&motion.running(SystemClock.elapsedRealtime()))postDelayed(markerFrame,50);
                if(following)moveToFix(true);
            }
        }
        updateUi();
    }
    private boolean isFresh(){
        return fix!=null && !cached && SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()<30_000_000_000L;
    }
    private void updateCourse(){
        validCourse=headingUp && fix!=null && !cached
            && SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()<=10_000_000_000L
            && fix.hasAccuracy() && fix.getAccuracy()<=25 && !LocationManager.NETWORK_PROVIDER.equals(fix.getProvider())
            && fix.hasSpeed() && fix.getSpeed()>=2f && fix.hasSpeedAccuracy() && fix.getSpeedAccuracyMetersPerSecond()<=2f
            && fix.hasBearing() && fix.hasBearingAccuracy() && fix.getBearingAccuracyDegrees()<=30f;
        if(validCourse){
            double next=(fix.getBearing()+360.0)%360.0;
            if(!courseAcquired){bearing=next;courseAcquired=true;}
            else {double delta=((next-bearing+540)%360)-180;bearing=(bearing+0.45*delta+360)%360;}
        }
        if(!headingUp){bearing=0;validCourse=false;courseAcquired=false;}
    }
    public void refreshMarkerAge(){
        if(closed)return;
        if(nativeRunning && !usingRaster() && (isFresh()!=lastMarkerFresh||(arrowReady&&vehicleHeading.visible(SystemClock.elapsedRealtime()))!=lastMarkerArrow))updateMarker();
        if(fix!=null && (cached || SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()>10_000_000_000L))validCourse=false;
        updateUi();
        if(usingRaster()) raster.invalidate();
    }

    private void sync() {
        if(closed)return;
        boolean rasterMode=usingRaster();
        raster.setEnabledMap(enabled);
        raster.setActive(rasterMode && active && enabled);
        raster.setVisibility(rasterMode?VISIBLE:GONE);
        if(rasterMode) {
            stopNative();
        } else if (enabled && active && fix!=null) {
            ensureNative();
            if(!engineFailed) startNative();
            else {raster.setVisibility(VISIBLE);raster.setActive(active&&enabled);}
        } else {
            stopNative();
        }
        if(nativeView!=null) nativeView.setVisibility(!usingRaster() && enabled && fix!=null?VISIBLE:GONE);
        updateUi();
    }
    private void updateConnectivity(){
        if(sdkInitialized)try{MapLibre.setConnected(network && active && enabled && fix!=null && !usingRaster() && !localWanted());}catch(RuntimeException ignored){}
    }
    private void ensureNative(){
        if(nativeView!=null||engineFailed||closed)return;
        try{
            MapLibre.getInstance(getContext().getApplicationContext());
            sdkInitialized=true;
            updateConnectivity();
            MapLibreMapOptions options=MapLibreMapOptions.createFromAttributes(getContext()).textureMode(true)
                .camera(new CameraPosition.Builder().target(new LatLng(fix.getLatitude(),fix.getLongitude())).zoom(zoom).bearing(headingUp?bearing:0).tilt(0).build())
                .logoEnabled(false).attributionEnabled(true).compassEnabled(false);
            MapView view=new MapView(getContext(),options);
            nativeView=view;
            addView(view,0,new LayoutParams(-1,-1));
            view.onCreate(null);
            view.addOnDidFailLoadingMapListener(error -> {
                if(closed || nativeView!=view || !vector || !enabled)return;
                styleFailed=true; styleRequested=false; failure="Map/style load failed";
                updateUi();
            });
            view.addOnDidFinishRenderingMapListener(fully -> {
                if(closed||nativeView!=view)return;
                frameRendered=true;renderedFully=fully;
                frames++;
                // Update the small status badge only when rendering state changes.
                if(frames==1 || fully)updateUi();
            });
            view.getMapAsync(ready -> {
                if(closed || nativeView!=view)return;
                map=ready;
                try{
                    map.setMinZoomPreference(3);
                    map.setMaxZoomPreference(19);
                    map.setPrefetchZoomDelta(0);try{map.setPadding(0,hudInset,0,0);}catch(RuntimeException ignored){}
                    map.getUiSettings().setTiltGesturesEnabled(false);
                    map.getUiSettings().setRotateGesturesEnabled(false);
                    map.addOnCameraMoveStartedListener(reason -> {
                        if(reason==MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE){following=false;previewPending=false;navigationZoom.manualOverride();updateUi();}
                    });
                    map.addOnCameraIdleListener(()->{
                        if(map!=ready || closed)return;
                        CameraPosition pos=ready.getCameraPosition();
                        if(pos!=null)zoom=pos.zoom;
                    });
                    if(nativeRunning){applyStyle();moveToFix(false);}
                }catch(RuntimeException | LinkageError e){fallback(e);}
            });
        }catch(RuntimeException | LinkageError e){fallback(e);}
    }
    private void startNative(){
        if(nativeView==null || nativeRunning || engineFailed)return;
        try{
            nativeView.setVisibility(VISIBLE);
            updateConnectivity();
            nativeView.onStart();
            nativeView.onResume();
            nativeRunning=true;
            if(map!=null){
                if(!styleRequested || !requestedUrl.equals(desiredStyleKey()))applyStyle();
                else if(styleLoaded){updateMarker();updateTrack();updateRoute();if(previewPending)previewRoute();if(savedPlacePending)showSavedPlace();}
                if(following)moveToFix(false);
            }
        }catch(RuntimeException | LinkageError e){fallback(e);}
    }
    private void stopNative(){
        if(nativeRunning && nativeView!=null){
            nativeRunning=false;removeCallbacks(markerFrame);resetMotion();
            try{nativeView.onPause();}catch(RuntimeException ignored){}
            try{nativeView.onStop();}catch(RuntimeException ignored){}
        }
        updateConnectivity();
    }
    private void destroyNative(){
        stopNative();
        if(nativeView!=null){
            MapView old=nativeView;nativeView=null;map=null;currentStyle=null;destinationLoaded=false;destinationLayerReady=false;arrowReady=false;lastMarkerArrow=false;tintedLayers=0;
            styleGeneration++;styleRequested=false;styleLoaded=false;styleFailed=false;requestedUrl="";
            try{old.onDestroy();}catch(RuntimeException ignored){}
            removeView(old);
        }
    }
    private void fallback(Throwable error){
        engineError=error.getClass().getSimpleName();
        engineFailed=true;
        destroyNative();
        raster.setVisibility(VISIBLE);raster.setEnabledMap(enabled);raster.setActive(enabled&&active);raster.setNetworkAvailable(network);
        updateUi();
    }
    private void applyStyle(){
        if(map==null || !nativeRunning || closed || usingRaster())return;
        String url=desiredStyleKey();
        final boolean local=localWanted();
        updateAttribution();
        currentStyle=null;destinationLoaded=false;destinationLayerReady=false;arrowReady=false;lastMarkerArrow=false;tintedLayers=0;
        styleRequested=true;styleLoaded=false;styleFailed=false;frameRendered=false;renderedFully=false;frames=0;failure="";
        requestedUrl=url;
        int generation=++styleGeneration;
        updateUi();
        try{
            Style.Builder builder=new Style.Builder();
            if(local)builder.fromJson(OfflineStyle.json(localFile,night,mapSkin,matchingSkin));else builder.fromUri(styleUrl());
            map.setStyle(builder,style -> {
                if(closed || generation!=styleGeneration || map==null || usingRaster())return;
                currentStyle=style;
                if(!local&&matchingSkin)tintOnlineStyle(style);
                try{
                    style.addSource(new GeoJsonSource(TRACK,empty()));
                    style.addLayer(new LineLayer("trailos-track-line",TRACK).withProperties(lineColor(MainActivity.AMBER),lineWidth(4f),lineCap(LINE_CAP_ROUND),lineJoin(LINE_JOIN_ROUND)));
                    style.addSource(new GeoJsonSource(WAYPOINTS,empty()));
                    style.addLayer(new CircleLayer("trailos-waypoints-circle",WAYPOINTS).withProperties(circleRadius(6f),circleColor(MainActivity.AMBER),circleStrokeColor(BG),circleStrokeWidth(2f)));
                    style.addSource(new GeoJsonSource(ROUTE,empty()));
                    style.addLayer(new LineLayer("trailos-route-outline",ROUTE).withProperties(lineColor(BG),lineWidth(9f),lineCap(LINE_CAP_ROUND),lineJoin(LINE_JOIN_ROUND)));
                    style.addLayer(new LineLayer("trailos-route-line",ROUTE).withProperties(lineColor(MainActivity.palette.route),lineWidth(6f),lineCap(LINE_CAP_ROUND),lineJoin(LINE_JOIN_ROUND)));
                    try{
                        style.addSource(new GeoJsonSource(DESTINATION,empty()));
                        style.addImage(DEST_ICON, destinationBitmap());
                        style.addLayer(new SymbolLayer("trailos-destination-marker",DESTINATION).withProperties(iconImage(DEST_ICON),iconAnchor(ICON_ANCHOR_BOTTOM),iconAllowOverlap(true),iconIgnorePlacement(true)));
                        destinationLayerReady=true;
                    }catch(RuntimeException | LinkageError e){destinationLayerReady=false;}
                    style.addSource(new GeoJsonSource("trailos-saved-place",empty()));
                    style.addLayer(new CircleLayer("trailos-saved-place-dot","trailos-saved-place").withProperties(circleRadius(9f),circleColor(MainActivity.AMBER),circleStrokeColor(BG),circleStrokeWidth(3f)));
                    style.addSource(new GeoJsonSource(FIX,empty()));
                    style.addLayer(new CircleLayer("trailos-vehicle-circle",FIX).withProperties(circleRadius(8f),circleColor(BLUE),circleStrokeColor(Color.WHITE),circleStrokeWidth(2f)));
                    try{
                        style.addImage("trailos-course-icon",vehicleBitmap());
                        style.addLayer(new SymbolLayer("trailos-course-arrow",FIX).withProperties(iconImage("trailos-course-icon"),iconAnchor(ICON_ANCHOR_CENTER),iconAllowOverlap(true),iconIgnorePlacement(true),iconRotationAlignment("map"),visibility(NONE)));
                        arrowReady=true;
                    }catch(RuntimeException | LinkageError e){arrowReady=false;}
                    styleLoaded=true;styleRequested=true;styleFailed=false;updateSavedPlace();
                    updateMarker();updateTrack();updateRoute();if(previewPending)previewRoute();if(savedPlacePending)showSavedPlace();updateUi();
                }catch(RuntimeException e){styleFailed=true;failure="Overlay setup: "+e.getClass().getSimpleName();updateUi();}
            });
        }catch(RuntimeException e){styleFailed=true;styleRequested=false;failure="Style request: "+e.getClass().getSimpleName();updateUi();}
    }
    private void tintOnlineStyle(Style style){
        MapPalette colors=MapPalette.of(mapSkin,night,true);
        // Exact known area layer IDs only. Unknown provider styles remain valid and unmodified.
        try{for(Layer layer:style.getLayers()){
            try{
                if(layer instanceof BackgroundLayer&&"background".equals(layer.getId())){
                    layer.setProperties(backgroundColor(Color.parseColor(colors.bg)));tintedLayers++;
                }else if(layer instanceof FillLayer){
                    String pigment=colors.onlineFill(layer.getId());
                    if(pigment!=null){layer.setProperties(fillColor(Color.parseColor(pigment)));tintedLayers++;}
                }
            }catch(RuntimeException ignored){}
        }}catch(RuntimeException | LinkageError ignored){}
    }
    private Bitmap vehicleBitmap(){
        Bitmap b=Bitmap.createBitmap(46,46,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Path arrow=new Path();arrow.moveTo(23,4);arrow.lineTo(38,39);arrow.lineTo(23,31);arrow.lineTo(8,39);arrow.close();
        p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);p.setColor(BG);c.drawPath(arrow,p);
        p.setStrokeWidth(4);p.setColor(Color.WHITE);c.drawPath(arrow,p);p.setStyle(Paint.Style.FILL);p.setColor(MainActivity.AMBER);c.drawPath(arrow,p);
        return b;
    }
    // An original amber pin with a high contrast finish flag; bottom anchor is the route endpoint.
    private Bitmap destinationBitmap(){
        Bitmap b=Bitmap.createBitmap(40,52,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Path pin=new Path();pin.moveTo(20,50);pin.cubicTo(11,37,3,27,3,19);
        pin.cubicTo(3,-3,37,-3,37,19);pin.cubicTo(37,28,29,39,20,50);pin.close();
        p.setColor(BG);p.setStyle(Paint.Style.FILL);c.drawPath(pin,p);p.setColor(MainActivity.AMBER);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);c.drawPath(pin,p);
        p.setStyle(Paint.Style.FILL);p.setColor(MainActivity.AMBER);
        c.drawRect(12,10,15,32,p);Path flag=new Path();flag.moveTo(15,10);flag.lineTo(29,10);flag.lineTo(25,16);flag.lineTo(29,22);flag.lineTo(15,22);flag.close();c.drawPath(flag,p);
        return b;
    }
    private static FeatureCollection empty(){return FeatureCollection.fromFeatures(new Feature[0]);}
    private void updateMarker(){
        if(currentStyle==null || !styleLoaded || usingRaster())return;
        try{
            updateMarkerPosition();
            boolean fresh=isFresh();
            CircleLayer layer=currentStyle.getLayerAs("trailos-vehicle-circle");
            boolean arrow=arrowReady&&vehicleHeading.visible(SystemClock.elapsedRealtime())&&fresh;
            SymbolLayer indicator=arrowReady?currentStyle.getLayerAs("trailos-course-arrow"):null;
            if(indicator==null)arrow=false;
            if(indicator!=null)try{indicator.setProperties(iconRotate((float)vehicleHeading.angle()),visibility(arrow?org.maplibre.android.style.layers.Property.VISIBLE:NONE));}catch(RuntimeException e){arrow=false;try{indicator.setProperties(visibility(NONE));}catch(RuntimeException ignored){}}
            if(layer!=null)layer.setProperties(circleColor(fresh?BLUE:GRAY),visibility(arrow?NONE:org.maplibre.android.style.layers.Property.VISIBLE));
            lastMarkerArrow=arrow;lastMarkerFresh=fresh;
        }catch(RuntimeException ignored){}
    }
    private void updateMarkerPosition(){
        if(currentStyle==null||!styleLoaded||usingRaster())return;
        try{
            GeoJsonSource source=currentStyle.getSourceAs(FIX);
            RouteModel.P shown=smoothGps?motion.sample(SystemClock.elapsedRealtime()):null;
            if(source!=null)source.setGeoJson(fix==null?empty():FeatureCollection.fromFeatures(new Feature[]{Feature.fromGeometry(
                Point.fromLngLat(shown==null?fix.getLongitude():shown.lon,shown==null?fix.getLatitude():shown.lat))}));
        }catch(RuntimeException ignored){}
    }
    private void updateTrack(){
        if(currentStyle==null || !styleLoaded || usingRaster())return;
        try{
            GeoJsonSource lines=currentStyle.getSourceAs(TRACK);
            GeoJsonSource waypoints=currentStyle.getSourceAs(WAYPOINTS);
            if(lines==null || waypoints==null)return;
            List<Feature> segments=new ArrayList<>(),markers=new ArrayList<>();
            List<Point> segment=new ArrayList<>();
            if(showTrail)for(TripStore.Point t:trip){
                Point p=Point.fromLngLat(t.lon,t.lat);
                if(t.waypoint){markers.add(Feature.fromGeometry(p));continue;}
                if(t.start && !segment.isEmpty()){
                    if(segment.size()>1)segments.add(Feature.fromGeometry(LineString.fromLngLats(segment)));
                    segment=new ArrayList<>();
                }
                segment.add(p);
            }
            if(segment.size()>1)segments.add(Feature.fromGeometry(LineString.fromLngLats(segment)));
            lines.setGeoJson(FeatureCollection.fromFeatures(segments));
            waypoints.setGeoJson(FeatureCollection.fromFeatures(markers));
        }catch(RuntimeException ignored){}
    }
    public boolean isRouteMapReady(){return !usingRaster()&&map!=null&&nativeRunning&&styleLoaded&&!styleFailed;}
    public void setRoute(RouteModel value){route=value;savedPlace=null;savedPlacePending=false;updateSavedPlace();previewPending=false;destinationLoaded=false;if(value==null)navigationZoom.end();updateAttribution();updateRoute();}
    private void updateRoute(){
        if(currentStyle==null||!styleLoaded||usingRaster())return;
        try{
            GeoJsonSource source=currentStyle.getSourceAs(ROUTE);
            destinationLoaded=false;
            if(source==null)return;
            GeoJsonSource dest=destinationLayerReady?currentStyle.getSourceAs(DESTINATION):null;
            if(route==null){source.setGeoJson(empty());if(dest!=null)dest.setGeoJson(empty());return;}
            List<Point> points=new ArrayList<>();
            for(RouteModel.P p:route.points)points.add(Point.fromLngLat(p.lon,p.lat));
            source.setGeoJson(FeatureCollection.fromFeatures(new Feature[]{Feature.fromGeometry(LineString.fromLngLats(points))}));
            if(dest!=null){
                RouteModel.P endpoint=route.points.get(route.points.size()-1);
                dest.setGeoJson(FeatureCollection.fromFeatures(new Feature[]{Feature.fromGeometry(Point.fromLngLat(endpoint.lon,endpoint.lat))}));
                destinationLoaded=true;
            }
        }catch(RuntimeException ignored){}
    }
    public void previewSavedPlace(RouteModel.P p){savedPlace=p;savedPlacePending=true;following=false;previewPending=false;navigationZoom.manualOverride();showSavedPlace();}
    private void updateSavedPlace(){
        if(currentStyle==null||!styleLoaded)return;
        try{GeoJsonSource src=currentStyle.getSourceAs("trailos-saved-place");
            if(src!=null)src.setGeoJson(savedPlace==null?empty():FeatureCollection.fromFeatures(new Feature[]{Feature.fromGeometry(Point.fromLngLat(savedPlace.lon,savedPlace.lat))}));
        }catch(RuntimeException ignored){}
    }
    private void showSavedPlace(){
        if(savedPlace==null||!isRouteMapReady())return;
        savedPlacePending=false;following=false;updateSavedPlace();
        try{map.easeCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder().target(new LatLng(savedPlace.lat,savedPlace.lon)).zoom(15).bearing(0).tilt(0).build()),500);}catch(RuntimeException ignored){}
        updateUi();
    }
    public void previewRoute(){
        if(route==null||usingRaster())return;
        following=false;
        if(!isRouteMapReady()){previewPending=true;return;}
        previewPending=false;
        try{
            LatLngBounds.Builder b=new LatLngBounds.Builder();
            for(RouteModel.P p:route.points)b.include(new LatLng(p.lat,p.lon));
            map.easeCamera(CameraUpdateFactory.newLatLngBounds(b.build(),dp(50)),400);
        }catch(RuntimeException ignored){}
        updateUi();
    }
    public void setAdaptiveZoom(boolean value){navigationZoom.enable(value);updateUi();}
    public void beginNavigationCamera(double speed,boolean speedReliable,double meters){
        navigationZoom.begin(speed,speedReliable,meters,SystemClock.elapsedRealtime());
        recenter();
    }
    public void updateNavigationCamera(double speed,boolean speedReliable,double meters){
        boolean change=navigationZoom.update(speed,speedReliable,meters,SystemClock.elapsedRealtime(),following);
        if(change&&isRouteMapReady()&&fix!=null)moveToFix(true);
        updateUi();
    }
    public void pauseNavigationCamera(){navigationZoom.pause();updateUi();}
    public void endNavigationCamera(){navigationZoom.end();updateUi();}
    public String navigationCameraStatus(){
        return "Adaptive zoom: "+navigationZoom.enabled()+" | Applying: "+navigationZoom.applies(following)+" | Manual override: "+navigationZoom.manual()
             +" | Target zoom: "+(navigationZoom.session()?String.format(Locale.US,"%.2f",navigationZoom.target()):"—")
             +" | Destination feature loaded: "+destinationLoaded;
    }
    private void moveToFix(boolean smooth){
        if(map==null || fix==null || !nativeRunning || usingRaster() || !following)return;
        try{
            CameraPosition current=map.getCameraPosition();
            double targetZoom=navigationZoom.applies(following)?navigationZoom.target():(current==null?zoom:current.zoom);
            RouteModel.P target=smoothGps?motion.target():null;
            CameraPosition position=new CameraPosition.Builder().target(new LatLng(target==null?fix.getLatitude():target.lat,target==null?fix.getLongitude():target.lon))
                .zoom(targetZoom).bearing(headingUp?bearing:0).tilt(0).build();
            if(smooth)map.easeCamera(CameraUpdateFactory.newCameraPosition(position),smoothGps?(int)Math.max(700,motion.duration()):current!=null&&Math.abs(current.zoom-targetZoom)>0.6?850:500);
            else map.moveCamera(CameraUpdateFactory.newCameraPosition(position));
        }catch(RuntimeException ignored){}
    }
    public void zoomBy(int d){
        navigationZoom.manualOverride();
        if(usingRaster()){raster.zoomBy(d);return;}
        zoom=Math.max(3,Math.min(19,zoom+d));
        if(map!=null && nativeRunning){
            try{zoom=Math.max(3,Math.min(19,map.getCameraPosition().zoom+d));map.easeCamera(CameraUpdateFactory.zoomTo(zoom),250);}catch(RuntimeException ignored){}
        }
        updateUi();
    }
    public void recenter(){
        previewPending=false;savedPlacePending=false;savedPlace=null;updateSavedPlace();following=true;navigationZoom.recenter();raster.recenter();
        if(map!=null && nativeRunning && !usingRaster()){
            if(styleFailed && (network||localWanted()))applyStyle();
            moveToFix(true);
        }
        updateUi();
    }
    private void updateUi(){
        if(status==null || closed)return;
        boolean rasterMode=usingRaster();
        attribution.setVisibility(!rasterMode && enabled && fix!=null?VISIBLE:GONE);
        String msg;
        if(rasterMode){
            msg=engineFailed?"Vector initialization unavailable · Raster fallback":"Raster fallback · North up";
        }else if(!enabled){msg="Live map is off · Enable in Settings";}
        else if(fix==null){msg="Waiting for Android location";}
        else if(styleFailed){msg=localWanted()?"Offline map unavailable · Check imported file":network?"Vector map unavailable · Recenter to retry":"Offline · Map style unavailable";}
        else if(!frameRendered || !styleLoaded){msg=localWanted()?"Loading local map…":network?"Loading vector map…":"Offline · Loading cached map…";}
        else {
            msg=(localWanted()?"Local map · "+(network?"Online":"Offline")+"  | ":network?"":"Offline · Cache only  | ")+(following?(headingUp?(validCourse?"Heading up":courseAcquired?"Heading held":"Waiting for course"):"North up"):"Browsing · Recenter");
            if(navigationZoom.session()&&navigationZoom.enabled()&&navigationZoom.manual()&&following)msg+=" · Manual zoom";
            if(!isFresh())msg+=" · Last known";
        }
        if(!msg.contentEquals(status.getText()))status.setText(msg);
        status.setVisibility(VISIBLE);
    }
    public String tileStatus(){
        if(usingRaster())return "Raster renderer (north-up)"+(engineFailed?" | Vector initialization failed: "+engineError:"")+"\n"+raster.tileStatus();
        return "MapLibre Native 11.8.0 / OpenFreeMap\n"
            +"Renderer initialized: "+(nativeView!=null)+" | Ready: "+(map!=null)+" | Active: "+nativeRunning
            +"\nStyle: "+(localWanted()?(night?"Local Night":"Local Day"):(night?"Dark":"Liberty"))+" | Loaded: "+styleLoaded+" | Rendered: "+frameRendered+" | Complete frame: "+renderedFully
            +"\nNetwork validated: "+network+" | Following: "+following+" | Orientation: "+(headingUp?"Heading up":"North up")
            +"\nCourse valid: "+validCourse+" | Held course: "+courseAcquired+" | Zoom: "+String.format(Locale.US,"%.1f",zoom)
            +(failure.isEmpty()?"":"\n"+failure)+"\nMap palette: "+(matchingSkin?Appearance.THEMES[mapSkin]:"Provider default")+" | Online area layers recolored: "+tintedLayers+" | Marker: "+(lastMarkerArrow?"Course arrow":"Position dot")
            +"\nDisplay smoothing: "+smoothGps+" | Animated fixes: "+motion.animated+" | Drift holds: "+motion.held+" | Suspect fixes held: "+motion.rejectedCount
            +"\n"+offlineSummary+" | Local style selected: "+localWanted();
    }
    public void onLowMemory(){if(nativeView!=null)try{nativeView.onLowMemory();}catch(RuntimeException ignored){}}
    public void shutdown(){if(closed)return;closed=true;destroyNative();raster.shutdown();}
}
