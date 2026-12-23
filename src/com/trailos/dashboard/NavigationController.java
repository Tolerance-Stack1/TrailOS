package com.trailos.dashboard;

import android.app.*;
import android.content.*;
import android.location.Location;
import android.location.LocationManager;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Foreground-only online route preview and experimental guidance. */
final class NavigationController {
    private final MainActivity a;
    private final LiveMapView map;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LinearLayout panel;
    private int overlayHeightPx;
    private final TextView title, detail, action, stop, turnDistance, remainingValue, timeValue, etaValue, offlineBadge;
    private final LinearLayout metrics;
    private final ManeuverIcon maneuverIcon;
    private final android.content.SharedPreferences prefs;
    private RouteModel route;
    private RouteService.Destination destination;
    private Location lastFix;
    private boolean online, visible, foreground, fresh, closed, active, arrived, busy, rerouting, rerouteBlocked;
    private String status="Idle";
    private Dialog dialog;
    private int generation, offCount, maneuver=-1, spokenStep=-1, spokenBand;
    private long lastFixNanos, offSince, lastReroute, lastVoice;
    private double progress=0;
    private TextToSpeech tts;
    private boolean ttsReady, speaking;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private int searches, routes, reroutes, failures;
    private static final String KEY="orsKey";
    private final PlaceStore places;
    private final OfflineMaps offlineMaps;
    NavigationController(MainActivity a,LiveMapView map,FrameLayout parent){
        this.a=a;this.map=map; prefs=a.getPreferences(0);
        places=new PlaceStore(prefs.getString("navFavorites","[]"),prefs.getString("navRecent","[]"));
        offlineMaps=new OfflineMaps(a,map);map.setSmoothGps(prefs.getBoolean("smoothGps",true));
        map.setAdaptiveZoom(adaptiveZoomEnabled());
        panel=a.col();panel.setPadding(a.dp(8),a.dp(5),a.dp(8),a.dp(5));
        panel.setBackground(a.shape(MainActivity.CARD,MainActivity.EDGE,MainActivity.palette.radius));panel.setElevation(a.dp(5));
        LinearLayout upper=a.row();upper.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(upper,new LinearLayout.LayoutParams(-1,a.dp(64)));
        maneuverIcon=new ManeuverIcon(a);maneuverIcon.setBackground(a.shape(MainActivity.CARD,MainActivity.EDGE,8));
        upper.addView(maneuverIcon,new LinearLayout.LayoutParams(a.dp(48),a.dp(48)));a.gap(upper,8);
        LinearLayout labels=a.col();labels.setGravity(Gravity.CENTER_VERTICAL);
        upper.addView(labels,new LinearLayout.LayoutParams(0,-1,1));
        turnDistance=a.one("—",26,MainActivity.AMBER,true);labels.addView(turnDistance);
        title=a.text("",21,MainActivity.TEXT,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // Keep text within the upper row at all display densities; full text remains the accessibility label.
        title.setAutoSizeTextTypeUniformWithConfiguration(14,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        labels.addView(title,new LinearLayout.LayoutParams(-1,0,1));
        a.gap(upper,5);
        stop=a.buttonText("End",false,this::clear);stop.setPadding(a.dp(2),0,a.dp(2),0);stop.setTextSize(14);upper.addView(stop,new LinearLayout.LayoutParams(a.dp(53),a.dp(48)));
        LinearLayout lower=a.row();lower.setGravity(Gravity.CENTER_VERTICAL);panel.addView(lower,new LinearLayout.LayoutParams(-1,a.dp(44)));
        metrics=a.row();metrics.setGravity(Gravity.CENTER_VERTICAL);
        lower.addView(metrics,new LinearLayout.LayoutParams(0,-1,1));
        remainingValue=metric("REMAINING");timeValue=metric("TIME");etaValue=metric("ETA");
        detail=a.text("",13,MainActivity.MUTED,false);detail.setGravity(Gravity.CENTER_VERTICAL);detail.setMaxLines(2);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        lower.addView(detail,new LinearLayout.LayoutParams(0,-1,1));
        action=a.buttonText("Start",true,this::onAction);action.setPadding(a.dp(3),0,a.dp(3),0);action.setTextSize(15);lower.addView(action,new LinearLayout.LayoutParams(a.dp(65),a.dp(44)));
        offlineBadge=a.one("Offline · existing route only",11,MainActivity.AMBER,true);offlineBadge.setGravity(Gravity.CENTER_VERTICAL);offlineBadge.setVisibility(View.GONE);
        panel.addView(offlineBadge,new LinearLayout.LayoutParams(-1,a.dp(18)));
        panel.setVisibility(View.GONE);
        FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(a.dp(330),-2,Gravity.TOP|Gravity.START);pp.leftMargin=a.dp(8);pp.topMargin=a.dp(41);parent.addView(panel,pp);
        audio=(AudioManager)a.getSystemService(Context.AUDIO_SERVICE);
        render();
    }
    private TextView metric(String caption){
        LinearLayout group=a.col();group.setGravity(Gravity.CENTER_VERTICAL);group.setPadding(a.dp(3),0,a.dp(2),0);
        metrics.addView(group,new LinearLayout.LayoutParams(0,-1,1));
        TextView label=a.one(caption,10,MainActivity.MUTED,true);group.addView(label);
        TextView value=a.one("—",20,MainActivity.TEXT,true);value.setAutoSizeTextTypeUniformWithConfiguration(10,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        group.addView(value,new LinearLayout.LayoutParams(-1,0,1));return value;
    }
    boolean guiding(){return active&&!arrived;}
    boolean offlineBusy(){return offlineMaps.busy();}
    void closeDialog(){if(dialogShowing())dialog.dismiss();}
    boolean routeInUse(){return active||route!=null||busy;}
    void resizeOverlay(float widthDp,float heightDp){
        int width=Appearance.overlayWidth(Math.round(widthDp),heightDp<248);
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)panel.getLayoutParams();
        int pixels=a.dp(width);if(lp.width!=pixels){lp.width=pixels;panel.setLayoutParams(lp);}
        overlayHeightPx=a.dp(Math.round(heightDp));
        adjustHudInset();
    }
    private void adjustHudInset(){
        // Move the followed position below the floating card on a short viewport.
        // The route geometry, GPS filtering and ETA calculation are unchanged.
        int inset=panel.getVisibility()==View.VISIBLE&&overlayHeightPx>0?Math.min(a.dp(offlineBadge.getVisibility()==View.VISIBLE?124:106),overlayHeightPx/3):0;
        map.setHudInset(inset);
    }
    boolean adaptiveZoomEnabled(){return prefs.getBoolean("navAdaptiveZoom",true);}
    void toggleAdaptiveZoom(){
        boolean enabled=!adaptiveZoomEnabled();prefs.edit().putBoolean("navAdaptiveZoom",enabled).apply();
        map.setAdaptiveZoom(enabled);
        a.warn(enabled?"Adaptive navigation zoom on. Recenter to follow.":"Adaptive navigation zoom off.");
    }
    private boolean reliableSpeed(){
        return fresh&&lastFix!=null&&lastFix.hasSpeed()&&lastFix.hasSpeedAccuracy()
             &&Float.isFinite(lastFix.getSpeed())&&lastFix.getSpeed()>=0
             &&Float.isFinite(lastFix.getSpeedAccuracyMetersPerSecond())&&lastFix.getSpeedAccuracyMetersPerSecond()<=2;
    }
    private double currentSpeed(){return reliableSpeed()?lastFix.getSpeed():0;}
    boolean voiceEnabled(){return prefs.getBoolean("navVoice",false);}
    String key(){return prefs.getString(KEY,"");}
    boolean configured(){return !key().isEmpty();}
    boolean dialogShowing(){return dialog!=null&&dialog.isShowing();}
    private static RouteModel.P point(Location l){return new RouteModel.P(l.getLongitude(),l.getLatitude());}
    private boolean moving(){return fresh&&lastFix!=null&&lastFix.hasSpeed()&&lastFix.getSpeed()>1.5f;}
    private boolean canType(){return foreground&&!moving();}
    void configure(){
        if(!canType()){a.warn("Park before editing navigation settings.");return;}
        EditText edit=new EditText(a);edit.setSingleLine(true);edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        edit.setHint("OpenRouteService API key");
        LinearLayout box=a.col();box.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(8));
        TextView help=a.text("Create a personal API key at account.heigit.org. Search and route requests send your query, origin and destination to the routing provider over HTTPS. The key is saved only in this app's private preferences; it is not included in reports. "+(configured()?"A key is currently saved.":"No key saved yet."),16,MainActivity.TEXT,false);
        box.addView(help);a.gap(box,8);box.addView(edit);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Online navigation setup").setView(box)
            .setNegativeButton("Cancel",null).setNeutralButton("Remove key",(x,y)->{clear();prefs.edit().remove(KEY).apply();a.warn("Navigation key removed.");})
            .setPositiveButton("Save",(x,y)->{
                String k=edit.getText().toString().trim();
                if(k.length()<8||k.length()>512||!k.matches("[A-Za-z0-9_+/=.-]+")){a.warn("Key format not accepted; existing key unchanged.");return;}
                clear();prefs.edit().putString(KEY,k).apply();a.warn("Navigation key saved. Tap Navigate.");
            }).create();
        open(d);
    }
    void toggleVoice(){
        if(voiceEnabled()){prefs.edit().putBoolean("navVoice",false).apply();stopVoice();a.warn("Voice guidance muted.");}
        else {prefs.edit().putBoolean("navVoice",true).apply();initTts();a.warn("Voice guidance enabled if a TTS voice is available.");}
    }
    void offlineMenu(){if(!canType()){a.warn("Park before managing offline maps.");return;}offlineMaps.show();}
    void importResult(int result,Intent data){offlineMaps.onResult(result,data);}
    boolean smoothGpsEnabled(){return prefs.getBoolean("smoothGps",true);}
    void toggleSmoothGps(){boolean value=!smoothGpsEnabled();prefs.edit().putBoolean("smoothGps",value).apply();map.setSmoothGps(value);a.warn("Smooth GPS display "+(value?"on":"off")+".");}
    private void persistPlaces(){prefs.edit().putString("navFavorites",PlaceStore.encode(places.favorites)).putString("navRecent",PlaceStore.encode(places.recent)).apply();}
    void navigate(){
        if(!canType()){a.warn("Park before searching or editing destinations.");return;}
        if(!map.isUsingVector()){a.warn("Navigation requires the vector map.");return;}
        final Dialog d=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        LinearLayout root=a.col();root.setPadding(a.dp(22),a.dp(12),a.dp(22),a.dp(12));root.setBackgroundColor(MainActivity.BG);
        LinearLayout header=a.row();header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(a.text("Navigate",26,MainActivity.TEXT,true));a.spacer(header);
        header.addView(a.buttonText("Done",false,d::dismiss),new LinearLayout.LayoutParams(a.dp(110),a.dp(48)));
        root.addView(header,new LinearLayout.LayoutParams(-1,a.dp(48)));a.gap(root,10);
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout cards=a.col();scroll.addView(cards);
        cards.addView(menuCard(d,"Search destination","Address, business or place",0,true,this::beginSearch),new LinearLayout.LayoutParams(-1,a.dp(64)));a.gap(cards,8);
        LinearLayout row=menuRow(cards);
        addCard(row,d,"Home",quickSubtitle("Home"),1,()->quickPlace("Home"));a.gap(row,8);
        addCard(row,d,"Work",quickSubtitle("Work"),2,()->quickPlace("Work"));
        row=menuRow(cards);
        addCard(row,d,"Favorites",places.favorites.size()+" saved",3,()->placeList(true));a.gap(row,8);
        addCard(row,d,"Recent destinations",places.recent.size()+" recent",4,()->placeList(false));
        row=menuRow(cards);
        addCard(row,d,"Save location","Current GPS position",5,()->saveCurrent("Saved location","Favorite"));a.gap(row,8);
        addCard(row,d,"Offline maps","Import and manage",6,this::offlineMenu);
        if(destination!=null){a.gap(cards,2);cards.addView(menuCard(d,"Save destination","Add the current destination to favorites",5,false,()->{if(destination!=null)editPlace(null,destination);}),new LinearLayout.LayoutParams(-1,a.dp(68)));}
        d.setContentView(root);open(d);if(d.getWindow()!=null)d.getWindow().setLayout(-1,-1);
    }
    private LinearLayout menuRow(LinearLayout cards){
        LinearLayout row=a.row();cards.addView(row,new LinearLayout.LayoutParams(-1,a.dp(72)));a.gap(cards,8);return row;
    }
    private void addCard(LinearLayout row,Dialog d,String label,String sub,int icon,Runnable action){
        row.addView(menuCard(d,label,sub,icon,false,action),new LinearLayout.LayoutParams(0,-1,1));
    }
    private View menuCard(Dialog d,String label,String sub,int glyph,boolean primary,Runnable action){
        LinearLayout card=a.row();card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(a.dp(14),0,a.dp(12),0);
        int ink=primary?MainActivity.BG:MainActivity.TEXT;
        card.setBackground(a.shape(primary?MainActivity.AMBER:MainActivity.CARD,primary?MainActivity.AMBER:MainActivity.EDGE,MainActivity.palette.radius));
        card.addView(new NavMenuIcon(a,glyph,primary?ink:MainActivity.AMBER),new LinearLayout.LayoutParams(a.dp(32),a.dp(32)));a.gap(card,14);
        LinearLayout captions=a.col();captions.setGravity(Gravity.CENTER_VERTICAL);card.addView(captions,new LinearLayout.LayoutParams(0,-1,1));
        TextView text=a.one(label,20,ink,true);text.setAutoSizeTextTypeUniformWithConfiguration(14,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);captions.addView(text,new LinearLayout.LayoutParams(-1,a.dp(27)));
        TextView secondary=a.one(sub,14,primary?ink:MainActivity.MUTED,false);captions.addView(secondary,new LinearLayout.LayoutParams(-1,a.dp(20)));
        a.click(card,label+". "+sub,()->{d.dismiss();if(canType())action.run();else a.warn("Park before using navigation settings.");});return card;
    }
    private String quickSubtitle(String key){
        List<PlaceStore.Place> list=places.quickCandidates(key);
        return list.isEmpty()?"Set "+key:list.size()==1?list.get(0).name.equalsIgnoreCase(key)?"Navigate to "+key:list.get(0).name:"Choose saved "+key;
    }
    private void quickPlace(String key){
        List<PlaceStore.Place> list=places.quickCandidates(key);
        if(list.size()==1){routeTo(named(list.get(0)));return;}
        if(list.size()>1){String[] labels=new String[list.size()];for(int i=0;i<labels.length;i++)labels[i]=list.get(i).label();
            open(new AlertDialog.Builder(a).setTitle("Choose "+key).setItems(labels,(x,i)->routeTo(named(list.get(i)))).setNegativeButton("Back",(x,y)->navigate()).create());return;}
        open(new AlertDialog.Builder(a).setTitle("Set "+key).setMessage("Save your current GPS location as "+key+", or edit a favorite to use the "+key+" category. You can also search for a destination and save it.")
            .setPositiveButton("Save here",(x,y)->saveCurrent(key,key)).setNeutralButton("Favorites",(x,y)->placeList(true)).setNegativeButton("Search",(x,y)->beginSearch()).create());
    }
    private void saveCurrent(String name,String category){
        if(!canType()||!fresh||lastFix==null){a.warn("Park and wait for a precise GPS fix.");return;}
        editPlace(null,new RouteService.Destination(name,point(lastFix)),name,category);
    }
    private void beginSearch(){
        if(!configured()){configure();return;}
        if(!online){a.warn("Connect to internet for destination search.");return;}
        if(!fresh){a.warn("Wait for a fresh, accurate GPS fix.");return;}
        confirmNew(this::searchDialog);
    }
    private void confirmNew(Runnable next){
        if(!canType())return;
        if(active||route!=null||busy){
            open(new AlertDialog.Builder(a).setTitle("Replace current route?").setNegativeButton("Keep route",null).setPositiveButton("Continue",(x,y)->{clear();next.run();}).create());
        }else next.run();
    }
    private void routeTo(RouteService.Destination d){
        if(!canType()||!fresh||!online){a.warn("Park, connect to internet, and wait for a fresh GPS fix to calculate a route.");return;}
        if(!configured()){configure();return;}
        confirmNew(()->requestRoute(d,false));
    }
    private RouteService.Destination named(PlaceStore.Place p){return new RouteService.Destination(p.name,p.destination.p);}
    private void placeList(boolean favorite){
        if(!canType())return;
        List<PlaceStore.Place> list=new ArrayList<>(favorite?places.favorites:places.recent);
        if(favorite)list.sort(Comparator.comparingInt((PlaceStore.Place p)->"Home".equalsIgnoreCase(p.category)?0:"Work".equalsIgnoreCase(p.category)?1:2).thenComparing(p->p.name,String.CASE_INSENSITIVE_ORDER));
        if(list.isEmpty()){a.warn(favorite?"No favorites yet. Save your current location or a route destination.":"No recent destinations yet.");return;}
        String[] labels=new String[list.size()];for(int i=0;i<labels.length;i++)labels[i]=list.get(i).label();
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(favorite?"Favorites":"Recent destinations").setItems(labels,(x,i)->placeActions(list.get(i),favorite)).setNegativeButton("Back",(x,y)->navigate());
        if(!favorite)b.setNeutralButton("Clear history",(x,y)->open(new AlertDialog.Builder(a).setTitle("Clear recent destinations?").setNegativeButton("Cancel",null).setPositiveButton("Clear",(z,w)->{places.recent.clear();persistPlaces();a.warn("Recent destinations cleared.");}).create()));
        open(b.create());
    }
    private void placeActions(PlaceStore.Place p,boolean favorite){
        String[] options=favorite?new String[]{"Navigate","Show on map","Edit name / category","Delete favorite"}:new String[]{"Navigate","Show on map","Save as favorite"};
        open(new AlertDialog.Builder(a).setTitle(p.name).setItems(options,(x,i)->{
            if(i==0)routeTo(named(p));
            else if(i==1){map.previewSavedPlace(p.destination.p);a.warn("Saved location · Recenter to return to vehicle.");}
            else if(i==2)editPlace(favorite?p:null,p.destination);
            else open(new AlertDialog.Builder(a).setTitle("Delete favorite?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{places.remove(p.id);persistPlaces();a.warn("Favorite removed.");}).create());
        }).setNegativeButton("Back",(x,y)->placeList(favorite)).create());
    }
    private void editPlace(PlaceStore.Place old,RouteService.Destination dest){editPlace(old,dest,PlaceStore.clean(dest.label,80),"Favorite");}
    private void editPlace(PlaceStore.Place old,RouteService.Destination dest,String defaultName,String defaultCategory){
        if(!canType())return;
        LinearLayout box=a.col();box.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(8));
        EditText name=new EditText(a),category=new EditText(a);name.setSingleLine(true);category.setSingleLine(true);
        name.setHint("Name (e.g. Home)");category.setHint("Category (Home, Work, Camp, Trail...)");
        name.setText(old==null?defaultName:old.name);category.setText(old==null?defaultCategory:old.category);box.addView(name);box.addView(category);
        open(new AlertDialog.Builder(a).setTitle(old==null?"Save favorite locally":"Edit favorite").setView(box).setNegativeButton("Cancel",null).setPositiveButton("Save",(x,y)->{
            if(!canType())return;
            try{String n=name.getText().toString(),c=category.getText().toString();
                if(!places.save(old==null?null:old.id,n,c,dest)){a.warn("Favorite storage is full.");return;}
                persistPlaces();a.warn("Favorite saved.");
            }catch(IllegalArgumentException e){a.warn("Enter a name and category.");}
        }).create());
    }
    private void open(Dialog d){
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
        dialog=d;
        d.setOnDismissListener(x->{if(dialog==d)dialog=null;map.setActive(a.mapVisible());});
        a.noteControlsOpened();d.show();map.setActive(false);stopVoice();
    }
    private void searchDialog(){
        if(!canType())return;
        EditText edit=new EditText(a);edit.setSingleLine(true);edit.setHint("Address, business or place");
        edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        LinearLayout box=a.col();box.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(8));box.addView(edit);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Find destination · parked only").setView(box)
            .setNegativeButton("Cancel",null).setPositiveButton("Search",(x,y)->{
                String q=edit.getText().toString().trim();
                if(q.length()<3||q.length()>200){a.warn("Enter 3–200 characters.");return;}
                search(q);
            }).create();
        open(d);
    }
    private void search(String q){
        if(!canType()||!online||!fresh||!configured()){a.warn("Search needs internet and a current position while parked.");return;}
        final int id=++generation;final String k=key();final RouteModel.P bias=point(lastFix);
        searches++;busy=true;status="Searching online…";render();
        worker.execute(()->{
            try{
                List<RouteService.Destination> list=RouteService.search(k,q,bias);
                main.post(()->{
                    if(!accept(id))return;
                    busy=false;
                    if(list.isEmpty()){status="No destinations found";render();return;}
                    status="Choose destination";render();
                    if(!canType()){status="Search paused; park and search again";render();return;}
                    String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=list.get(i).label;
                    AlertDialog d=new AlertDialog.Builder(a).setTitle("Select destination").setItems(names,(x,y)->{
                        if(!canType()||!fresh){a.warn("Park and wait for GPS.");return;}
                        requestRoute(list.get(y),false);
                    }).setNegativeButton("Cancel",(x,y)->clear()).create();open(d);
                });
            }catch(Exception e){main.post(()->fail(id,e,false));}
        });
    }
    private boolean accept(int id){return !closed&&foreground&&id==generation;}
    private void fail(int id,Exception e,boolean retry){
        if(!accept(id))return;busy=false;rerouting=false;failures++;
        rerouteBlocked=retry;status=e instanceof RouteService.Failure?e.getMessage():"Online request failed. Check internet or retry.";
        // Never expose URLs, key, response body, or coordinates.
        render();
    }
    private void requestRoute(RouteService.Destination next,boolean retry){
        if(!fresh||!online||!configured()||!map.isUsingVector()){status="Routing needs GPS, vector map and internet";render();return;}
        final int id=++generation;final RouteModel.P origin=point(lastFix);final String k=key();
        destination=next;busy=true;rerouting=retry;rerouteBlocked=false;routes++;
        if(retry){reroutes++;lastReroute=SystemClock.elapsedRealtime();}
        status=retry?"Rerouting…":"Calculating route…";render();
        worker.execute(()->{
            try{
                RouteModel r=RouteService.route(k,origin,next.p);
                main.post(()->{
                    if(!accept(id))return;
                    busy=false;rerouting=false;route=r;progress=0;offCount=0;offSince=0;lastFixNanos=0;
                    maneuver=-1;spokenStep=-1;spokenBand=0;arrived=false;
                    map.setRoute(r);
                    if(retry){active=true;status="Route updated";}
                    else{active=false;places.remember(next);persistPlaces();map.endNavigationCamera();map.previewRoute();status="Route preview";}
                    render();
                });
            }catch(Exception e){main.post(()->fail(id,e,retry));}
        });
    }
    private void onAction(){
        if(busy)return;
        if(active&&rerouteBlocked){
            if(fresh&&online&&destination!=null)requestRoute(destination,true);
            else a.warn("Fresh GPS and internet required.");
            return;
        }
        if(route==null||arrived||active)return;
        if(!fresh||!map.isUsingVector()){a.warn("Wait for a precise GPS fix and vector map.");return;}
        if(RouteModel.distance(point(lastFix),route.points.get(0))>100){
            if(!online){a.warn("Vehicle has moved from route start; reconnect to recalculate.");return;}
            requestRoute(destination,false);return;
        }
        active=true;arrived=false;progress=0;offCount=0;offSince=0;lastFixNanos=0;
        lastReroute=0;spokenStep=-1;spokenBand=0;
        maneuver=route.nextStep(progress);
        map.beginNavigationCamera(currentSpeed(),reliableSpeed(),route.toStep(maneuver,progress));
        status="Guidance started";if(voiceEnabled())initTts();render();
    }
    void tick(Location fix,boolean cached,boolean gpsEnabled,boolean fg,boolean mapVisible,boolean net){
        if(closed)return;
        foreground=fg;visible=mapVisible&&!dialogShowing();online=net;
        lastFix=fix;
        long now=SystemClock.elapsedRealtimeNanos();
        fresh=gpsEnabled&&fix!=null&&!cached&&fix.hasAccuracy()&&fix.getAccuracy()>0&&fix.getAccuracy()<=25
            &&now>=fix.getElapsedRealtimeNanos()&&now-fix.getElapsedRealtimeNanos()<=10_000_000_000L
            &&!LocationManager.NETWORK_PROVIDER.equals(fix.getProvider())&&!"passive".equals(fix.getProvider());
        if(speaking&&(!fg||!visible||!a.hasWindowFocus()||!audioNormal()))stopVoice();
        if(!active||route==null||busy){if(busy)map.pauseNavigationCamera();render();return;}
        if(!visible||!fg||!a.hasWindowFocus()||!map.isUsingVector()||!map.isRouteMapReady()){
            status="Guidance paused · show vector map";offCount=0;offSince=0;map.pauseNavigationCamera();stopVoice();render();return;
        }
        if(!fresh){status="Guidance paused · waiting for accurate GPS";offCount=0;offSince=0;map.pauseNavigationCamera();stopVoice();render();return;}
        if(fix.getElapsedRealtimeNanos()<=lastFixNanos){render();return;}
        double dt=lastFixNanos==0?0:Math.min(15,(fix.getElapsedRealtimeNanos()-lastFixNanos)/1e9);
        lastFixNanos=fix.getElapsedRealtimeNanos();
        RouteModel.P p=point(fix);
        double speed=fix.hasSpeed()?Math.max(0,Math.min(70,fix.getSpeed())):0;
        double expected=progress+speed*dt;
        RouteModel.Match match=route.match(p,progress-80,progress+Math.max(120,dt*70+50),expected);
        double threshold=Math.max(45,fix.getAccuracy()*2.5);
        if(match.offset>threshold){
            map.pauseNavigationCamera();stopVoice();
            long t=SystemClock.elapsedRealtime();
            if(offCount==0)offSince=t;
            offCount++;
            status=offCount>=3?"Off route · waiting to recalculate":"Checking route position";
            if(offCount>=3&&t-offSince>=5000){
                if(!online)status="Off route · reconnect for routing";
                else if(rerouteBlocked)status="Reroute failed · tap Retry";
                else if((lastReroute==0||t-lastReroute>=45000)&&destination!=null){requestRoute(destination,true);return;}
            }
            render();return;
        }
        offCount=0;offSince=0;rerouteBlocked=false;
        progress=Math.max(progress,match.along);
        if(route.arrived(p,progress)){
            active=false;arrived=true;map.endNavigationCamera();status="Destination reached (estimated)";
            if(voiceEnabled())speak("You have arrived near your destination");
            render();return;
        }
        maneuver=route.nextStep(progress);
        status=online?"Navigating":"Navigating · no new online routes";
        double remaining=route.toStep(maneuver,progress);
        // Only use accepted route progress and quality-gated measured speed for camera decisions.
        map.updateNavigationCamera(currentSpeed(),reliableSpeed(),remaining);
        int band=remaining<=25?3:remaining<=110?2:remaining<=450?1:0;
        if(voiceEnabled()&&(maneuver!=spokenStep||band>spokenBand)&&SystemClock.elapsedRealtime()-lastVoice>6500){
            String line=route.steps.get(maneuver).instruction;
            if(speak((remaining>25?"In "+distance(remaining)+", ":"")+line)){
                spokenStep=maneuver;spokenBand=band;lastVoice=SystemClock.elapsedRealtime();
            }
        }
        render();
    }
    private boolean audioNormal(){return audio!=null&&audio.getMode()==AudioManager.MODE_NORMAL;}
    private void initTts(){
        if(tts!=null||closed)return;
        try{
            tts=new TextToSpeech(a,result->main.post(()->{
                if(closed||tts==null)return;
                if(result!=TextToSpeech.SUCCESS)return;
                ttsReady=tts.setLanguage(Locale.US)>=TextToSpeech.LANG_AVAILABLE;
                tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    public void onStart(String id){}
                    public void onDone(String id){main.post(()->finishVoice(id));}
                    public void onError(String id){main.post(()->finishVoice(id));}
                });
            }));
        }catch(Exception ignored){}
    }
    private String utterance="";
    private boolean speak(String words){
        if(!visible||!foreground||!a.hasWindowFocus()||!audioNormal()||!voiceEnabled()||speaking)return false;
        if(tts==null)initTts();
        if(!ttsReady)return false;
        try{
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener(change->{if(change<0)main.post(this::stopVoice);},main).build();
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){focus=null;return false;}
            utterance="trailos-"+SystemClock.elapsedRealtimeNanos();speaking=true;
            if(tts.speak(words,TextToSpeech.QUEUE_FLUSH,null,utterance)!=TextToSpeech.SUCCESS){stopVoice();return false;}
            String id=utterance;main.postDelayed(()->{if(id.equals(utterance))stopVoice();},18000);
            return true;
        }catch(Exception ignored){stopVoice();return false;}
    }
    private void finishVoice(String id){if(id.equals(utterance))releaseVoice();}
    private void releaseVoice(){
        speaking=false;utterance="";
        if(focus!=null&&audio!=null)try{audio.abandonAudioFocusRequest(focus);}catch(Exception ignored){}
        focus=null;
    }
    private void stopVoice(){if(speaking&&tts!=null)try{tts.stop();}catch(Exception ignored){}releaseVoice();}
    private static String distance(double meters){
        if(meters<160.934)return Math.round(meters*3.28084/10)*10+" ft";
        return String.format(Locale.US,"%.1f mi",meters/1609.344);
    }
    private static String eta(double seconds){
        return android.text.format.DateFormat.format("h:mm a",new Date(System.currentTimeMillis()+(long)(seconds*1000))).toString();
    }
    private void metrics(boolean show) {
        metrics.setVisibility(show?View.VISIBLE:View.GONE);detail.setVisibility(show?View.GONE:View.VISIBLE);
        if(!show||route==null)return;
        double t=route.remainingSeconds(progress);
        remainingValue.setText(distance(route.remainingMeters(progress)));
        timeValue.setText(Math.max(1,Math.round(t/60))+" min");
        etaValue.setText(eta(t));
        etaValue.setContentDescription("Estimated arrival "+eta(t)+(active&&!online?", offline estimated route":""));
    }
    private void showManeuver(int type,String distanceText,String instruction){
        boolean icon=ManeuverIcon.supported(type);
        maneuverIcon.setVisibility(icon?View.VISIBLE:View.GONE);maneuverIcon.setType(type);
        turnDistance.setText(distanceText);turnDistance.setVisibility(distanceText.isEmpty()?View.GONE:View.VISIBLE);
        title.setText(instruction);title.setContentDescription(instruction);
    }
    private void action(String text,boolean show){
        action.setText(text);action.setContentDescription(text);action.setVisibility(show?View.VISIBLE:View.GONE);
    }
    private void stop(String text){stop.setText(text);stop.setContentDescription(text);}
    private void render(){
        if(closed)return;
        boolean show=route!=null||busy||!"Idle".equals(status);
        panel.setVisibility(show?View.VISIBLE:View.GONE);offlineBadge.setVisibility(show&&route!=null&&!online&&!arrived?View.VISIBLE:View.GONE);adjustHudInset();a.onNavigationPresentationChanged();
        if(!show)return;
        action("Start",false);stop("Clear");
        if(busy){
            showManeuver(-1,"",status);metrics(false);detail.setText(destination==null?"OpenRouteService":destination.label);
            stop(active?"End":"Clear");
        }else if(arrived){
            showManeuver(10,"",status);metrics(false);detail.setText(destination==null?"":destination.label);
        }else if(active&&route!=null){
            boolean good=status.startsWith("Navigating")&&maneuver>=0;
            if(good){
                RouteModel.Step next=route.steps.get(maneuver);
                showManeuver(next.type,distance(route.toStep(maneuver,progress)),next.instruction);
                metrics(true);
            }else{
                showManeuver(-1,"",status);metrics(false);detail.setText("No turn guidance · verify position");
            }
            if(rerouteBlocked)action("Retry",true);
            stop("End");
        }else if(route!=null){
            showManeuver(10,"","Route to "+(destination==null?"destination":destination.label));
            metrics(true);action("Start",true);
        }else{
            showManeuver(-1,"",status);metrics(false);detail.setText("OpenRouteService · online only");
        }
    }
    void clear(){
        generation++;route=null;destination=null;active=false;arrived=false;busy=false;rerouting=false;rerouteBlocked=false;
        progress=0;offCount=0;status="Idle";stopVoice();map.setRoute(null);map.recenter();render();
    }
    void focusLost(){map.pauseNavigationCamera();stopVoice();}
    void pause(){
        foreground=false;visible=false;map.pauseNavigationCamera();stopVoice();
        if(dialogShowing())dialog.dismiss();
        if(busy){generation++;busy=false;rerouting=false;rerouteBlocked=active;status=active?"Guidance paused · route request interrupted":"Request interrupted";}
        if(active)status="Guidance paused · show vector map";
        render();
    }
    void shutdown(){pause();offlineMaps.close();closed=true;generation++;worker.shutdownNow();if(tts!=null)try{tts.shutdown();}catch(Exception ignored){}}
    String report(){
        return "Navigation: "+(active?"Active":route!=null?"Route loaded":"Idle")+" | Route requests: "+routes+" | Searches: "+searches+" | Reroutes: "+reroutes+" | Failed: "+failures+"\n"
            +"Routing key configured: "+configured()+" | Voice enabled: "+voiceEnabled()+" | TTS ready: "+ttsReady+" | Fresh fix: "+fresh+"\n"
            +map.navigationCameraStatus()+"\n"
            +"Favorites saved: "+places.favorites.size()+" | Recent destinations: "+places.recent.size()+"\n"+offlineMaps.report()+"\n"+"Online OpenRouteService routing; route retained in memory only; favorites and recent destinations stored privately. No offline routing, live traffic or background guidance. No keys, addresses, routes or coordinates in report.";
    }
}
