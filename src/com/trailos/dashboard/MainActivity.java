package com.trailos.dashboard;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.*;
import android.location.*;
import android.content.res.XmlResourceParser;
import org.xmlpull.v1.XmlPullParser;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
 // Instance starts with its persisted palette before any views are constructed.
 static Appearance.Palette palette=Appearance.palette(Appearance.TERRAIN,0);
 static int BG=palette.bg,CARD=palette.card,EDGE=palette.edge,KEY=palette.key,TEXT=palette.text,MUTED=palette.muted,AMBER=palette.accent;
 private int skin=Appearance.TERRAIN,roadLayout=Appearance.MAP_FIRST,accentColor=0;
 private boolean autoExpand,roadArtwork=true,roadTelemetry,matchMapSkin=true;
 private int mediaTitleMax=-1;
 private Boolean manualExpansion;
 private boolean expandedMap,layoutReady;
 private int appliedMode=-1,appliedRoadLayout=-1;
 private HudControl expandControl;
 private LinearLayout mapTools;
 private final HudControl[] hudControls=new HudControl[4];
 private Boolean shortTools;
 private FrameLayout mapFrame;
 private LinearLayout mediaMeta,mediaInfo,mediaControls,mediaHeadingRow;
 private View mediaArtGap;
 private int screenWidthDp(){return getResources().getConfiguration().screenWidthDp;}
 private int screenHeightDp(){return getResources().getConfiguration().screenHeightDp;}
 private void loadAppearance(){
  SharedPreferences p=getPreferences(0);skin=Appearance.theme(p.getInt("skin080",Appearance.TERRAIN));roadLayout=Appearance.layout(p.getInt("roadLayout080",Appearance.MAP_FIRST));
  accentColor=p.getInt("accent080",0);autoExpand=p.getBoolean("autoExpand080",false);roadArtwork=p.getBoolean("roadArtwork080",true);roadTelemetry=p.getBoolean("roadTelemetry080",false);matchMapSkin=p.getBoolean("matchMapSkin090",true);
  palette=Appearance.palette(skin,accentColor);BG=palette.bg;CARD=palette.card;KEY=palette.key;EDGE=palette.edge;TEXT=palette.text;MUTED=palette.muted;AMBER=palette.accent;
 }
 private Handler handler; private TextView network,track,artist,source,access,feedback,artPlaceholder;
 private ImageView art; private ProgressBar progress; private TextView elapsed,duration;
 private MediaController selected; private java.util.List<MediaController> sessions=Collections.emptyList();
 private String lastCommand="None",sessionError=""; private Bitmap lastArt; private boolean audioActive=false, permission=false;
 private NavigationController nav; private LiveMapView liveMap; private TextView gpsStatus, heading, themeButton, clock, systemButton;
 private LinearLayout dock,mapPane,mediaPane,trailPane; private Dialog preferencesDialog;
 private FrameLayout coverView; private View paneGap;
 private final TextView[] modeButtons=new TextView[3];
 private TextView speedValue,courseValue,altValue,tripValue,tripStats,recordButton,tripState,recIndicator;
 private TripStore trip; private int mode=0;
 private Dialog appDrawer;
 private final StartupMetrics startupMetrics=new StartupMetrics();
 private long controlsOpenedAt=-10000; private int duplicateHomeCount;
 private SettingsBackup settingsBackup; private boolean restoringSettings;
 private boolean networkKnown=false, online=false, screenOff=false, wakePending=false, startupPending=false, receiverRegistered=false;
 private long networkSince=0, screenOffAt=0, createdAt=0, resumeUntil=0;
 private int resumeCount=0, wakeCount=0, reconnectCount=0;
 private String netTransport="None", resumeResult="Not requested";
 private final BroadcastReceiver displayEvents=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
  if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){screenOff=true;startupMetrics.suspend();screenOffAt=SystemClock.elapsedRealtime();resumeUntil=0;if(trip!=null)trip.stop();stopGps();if(liveMap!=null)liveMap.setActive(false);if(nav!=null)nav.pause();}
  else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())&&screenOff){screenOff=false;wakeCount++;wakePending=true;if(foreground){handleWake();liveMap.setActive(mapVisible());startGps();}}
 }};
 

 private boolean nightMap=true, immersive=true;
 private final String[][] shortcuts={
  {"Google Maps","com.google.android.apps.maps","com.google.android.maps.MapsActivity"},
  {"Spotify","com.spotify.music","com.spotify.music.MainActivity"},
  {"Phone","com.szchoiceway.btsuite","com.szchoiceway.btsuite.BTMainActivity"},
  {"CarPlay","com.zjinnova.zlink","com.zjinnova.android.zlink.features.launcher.CarPlayActivity"},
  {"Waze","com.waze",""},
  {"Radio","com.szchoiceway.radio","com.szchoiceway.radio.MainActivity"},
  {"Audio","com.choiceway.dsp","com.choiceway.dsp.MainActivity"},
  {"Vehicle","com.szchoiceway.canbus2","com.szchoiceway.canbus2.activity.ConsoleActivity"},
  {"Hamilton settings","com.szchoiceway.settings","com.szchoiceway.settings.MainActivity"}
 };
 private LocationManager lm; private Location gpsFix; private boolean gpsRunning=false, userMap=false, foreground=false, cachedFix=false;
 private final String[] providers={LocationManager.GPS_PROVIDER,"fused",LocationManager.NETWORK_PROVIDER,LocationManager.PASSIVE_PROVIDER};
 private final Map<String,String> providerState=new LinkedHashMap<>();
 private final Map<String,Location> providerFixes=new LinkedHashMap<>();
 private int satellites=-1, usedSatellites=-1; private boolean gnssRegistered=false;
 private final GnssStatus.Callback gnssCallback=new GnssStatus.Callback(){
  @Override public void onSatelliteStatusChanged(GnssStatus g){if(!foreground||!userMap)return;satellites=g.getSatelliteCount();usedSatellites=0;for(int i=0;i<satellites;i++)if(g.usedInFix(i))usedSatellites++;}
 };
 private final LocationListener gpsListener=new LocationListener(){
  public void onLocationChanged(Location l){if(!foreground||screenOff||!userMap)return;considerFix(l,false);if(trip!=null&&trip.recording&&!cachedFix&&trip.accept(gpsFix)){liveMap.setTrail(mode==1,trip.all);}updateGps();}
  public void onProviderEnabled(String p){if(foreground&&userMap){stopGps();startGps();}updateGps();}
  public void onProviderDisabled(String p){if(foreground&&userMap){stopGps();startGps();}updateGps();}
  public void onStatusChanged(String p,int status,Bundle extras){}
 };
 private Control center; private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,1500);}};
 @Override public void onCreate(Bundle state){super.onCreate(state);loadAppearance();getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);handler=new Handler(Looper.getMainLooper());nightMap=getPreferences(0).getBoolean("nightMap",true);immersive=getPreferences(0).getBoolean("immersive",true);trip=new TripStore(this);createdAt=SystemClock.elapsedRealtime();startupMetrics.begin(createdAt,state==null?(isHomeIntent(getIntent())?"Home start":"Activity start"):"Activity recreation");settingsBackup=new SettingsBackup(this);startupPending=state==null&&isHomeIntent(getIntent());build();setMode(state==null?initialMode():Math.max(0,Math.min(2,state.getInt("dashboardMode",initialMode()))));applySystemBars();userMap=getPreferences(0).getBoolean("liveMap",false);liveMap.setEnabledMap(userMap);updateGps();try{IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_SCREEN_ON);registerReceiver(displayEvents,f);receiverRegistered=true;}catch(Exception ignored){}}
 @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(!restoringSettings)out.putInt("dashboardMode",mode);}
 @Override protected void onResume(){super.onResume();foreground=true;resumeCount++;applySystemBars();if(startupPending){startupPending=false;armResume("Home start");}if(wakePending)handleWake();handler.removeCallbacks(tick);tick.run();liveMap.setActive(mapVisible());startGps();}
 @Override protected void onPause(){foreground=false;startupMetrics.suspend();resumeUntil=0;if(trip!=null)trip.stop();handler.removeCallbacks(tick);stopGps();if(nav!=null)nav.pause();liveMap.setActive(false);super.onPause();}
 @Override public void onLowMemory(){super.onLowMemory();if(liveMap!=null)liveMap.onLowMemory();}
 @Override protected void onDestroy(){if(receiverRegistered)try{unregisterReceiver(displayEvents);}catch(Exception ignored){}if(settingsBackup!=null)settingsBackup.close();stopGps();if(nav!=null)nav.shutdown();liveMap.shutdown();super.onDestroy();}
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)applySystemBars();else if(nav!=null)nav.focusLost();}
 boolean mapVisible(){return foreground&&!screenOff&&mode!=2&&(nav==null||!nav.dialogShowing())&&(preferencesDialog==null||!preferencesDialog.isShowing())&&(appDrawer==null||!appDrawer.isShowing());}
 boolean isHomeIntent(Intent i){return i!=null&&i.hasCategory(Intent.CATEGORY_HOME);}
 int initialMode(){int m=getPreferences(0).getBoolean("rememberMode",true)?getPreferences(0).getInt("lastMode",0):getPreferences(0).getInt("startupMode",0);return m>=0&&m<=2?m:0;}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(isHomeIntent(i)){if(foreground&&SystemClock.elapsedRealtime()-controlsOpenedAt<700&&((appDrawer!=null&&appDrawer.isShowing())||(preferencesDialog!=null&&preferencesDialog.isShowing())||(nav!=null&&nav.dialogShowing()))){duplicateHomeCount++;return;}if(appDrawer!=null)appDrawer.dismiss();prefClose();if(nav!=null)nav.closeDialog();}}
 void noteControlsOpened(){controlsOpenedAt=SystemClock.elapsedRealtime();resumeUntil=0;}
 void handleWake(){wakePending=false;startupMetrics.begin(SystemClock.elapsedRealtime(),"Observed display wake");if(SystemClock.elapsedRealtime()-screenOffAt>=30000){setMode(initialMode());armResume("Observed display wake");}}
 void armResume(String reason){if(getPreferences(0).getBoolean("resumeSpotify",false)){resumeUntil=SystemClock.elapsedRealtime()+90000;resumeResult=reason+": waiting for native Spotify session";}else{resumeUntil=0;resumeResult="Automatic resume off";}}
 void maybeResumeSpotify(){
  if(resumeUntil==0)return;
  if(SystemClock.elapsedRealtime()>resumeUntil){resumeUntil=0;resumeResult="No eligible paused Spotify session within 90s";return;}
  if(!foreground||screenOff||!hasWindowFocus()||!online||!permission)return;
  if(audioActive){resumeUntil=0;resumeResult="Audio already active; no action";return;}
  try{AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);if(am==null||am.getMode()!=AudioManager.MODE_NORMAL){resumeUntil=0;resumeResult="Audio busy; resume skipped";return;}
   for(MediaController c:sessions)if(isPlaying(c.getPlaybackState())){resumeUntil=0;resumeResult="Session already playing or buffering; no action";return;}
   for(MediaController c:sessions){if(!"com.spotify.music".equals(c.getPackageName()))continue;PlaybackState p=c.getPlaybackState();if(p!=null&&p.getState()==PlaybackState.STATE_PAUSED&&(p.getActions()&PlaybackState.ACTION_PLAY)!=0){resumeUntil=0;c.getTransportControls().play();startupMetrics.playRequested(SystemClock.elapsedRealtime());resumeResult="Play requested on paused native Spotify session; verify playback";return;}}
  }catch(Exception e){resumeUntil=0;resumeResult="Resume unavailable: "+e.getClass().getSimpleName();}
 }
 void applySystemBars(){
  if(systemButton!=null)systemButton.setText(immersive?"System bars":"Full screen");
  try{
   if(Build.VERSION.SDK_INT>=30){
    WindowInsetsController c=getWindow().getInsetsController();
    if(c!=null){
     c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
     if(immersive)c.hide(WindowInsets.Type.systemBars());else c.show(WindowInsets.Type.systemBars());
    }
   }else getWindow().getDecorView().setSystemUiVisibility(immersive?(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY):0);
  }catch(Exception e){if(systemButton!=null)systemButton.setText("System bars unavailable");}
 }
 void toggleSystemBars(){immersive=!immersive;getPreferences(0).edit().putBoolean("immersive",immersive).apply();applySystemBars();}
 void updateClock(){
  if(clock==null)return;
  Date now=new Date();
  String time=android.text.format.DateFormat.getTimeFormat(this).format(now);
  String date=android.text.format.DateFormat.format("EEE, MMM d",now).toString();
  clock.setText(screenWidthDp()>=1100?time+"  ·  "+date:time);
 }
 int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
 TextView text(String s,float sz,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sz);t.setTextColor(color);t.setIncludeFontPadding(false);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 TextView one(String s,float sz,int color,boolean bold){TextView t=text(s,sz,color,bold);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);return t;}
 GradientDrawable shape(int fill,int stroke,int radius){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
 void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,l.getOrientation()==LinearLayout.HORIZONTAL?new LinearLayout.LayoutParams(dp(n),1):new LinearLayout.LayoutParams(1,dp(n)));}
 void spacer(LinearLayout l){l.addView(new View(this),l.getOrientation()==LinearLayout.HORIZONTAL?new LinearLayout.LayoutParams(0,1,1):new LinearLayout.LayoutParams(1,0,1));}
 void click(View v,String label,Runnable r){v.setContentDescription(label);v.setFocusable(true);v.setClickable(true);v.setOnClickListener(new View.OnClickListener(){public void onClick(View vv){r.run();}});}
 void label(LinearLayout l,String s){TextView t=one(s,15,AMBER,true);t.setLetterSpacing(.06f);l.addView(t);}
 LinearLayout card(LinearLayout parent,float weight){LinearLayout p=col();p.setPadding(dp(18),dp(15),dp(18),dp(15));p.setBackground(shape(CARD,EDGE,15));parent.addView(p,new LinearLayout.LayoutParams(0,-1,weight));return p;}
 boolean installed(String pkg){try{getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
 boolean launchable(String pkg,String cls){try{android.content.pm.ActivityInfo a=getPackageManager().getActivityInfo(new ComponentName(pkg,cls),0);return a.enabled&&a.exported&&a.applicationInfo.enabled;}catch(Exception e){return false;}}
 Runnable target(final String pkg,final String cls,final String label){return new Runnable(){public void run(){launch(pkg,cls,label);}};}
 void launch(String pkg,String cls,String label){resumeUntil=0;try{Intent i=cls==null?getPackageManager().getLaunchIntentForPackage(pkg):new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(new ComponentName(pkg,cls));if(i==null)throw new Exception();startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Exception e){if(!pkg.equals("com.zjinnova.zlink")&&cls!=null){try{Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null){startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return;}}catch(Exception ignored){}}warn(label+" could not open.");}}
 void openActiveMediaApp(){resumeUntil=0;String pkg=selected==null?"com.spotify.music":selected.getPackageName();launch(pkg,null,labelFor(pkg));}
 void warn(String s){if(feedback!=null)feedback.setText(s);Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void home(){
  try{Intent h=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage("com.android.launcher3").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   if(h.resolveActivity(getPackageManager())!=null){startActivity(h);return;}
   Intent nativeHome=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   ComponentName resolved=nativeHome.resolveActivity(getPackageManager());
   if(resolved!=null&&!getPackageName().equals(resolved.getPackageName())){startActivity(nativeHome);return;}
  }catch(Exception ignored){}
  warn("Hamilton Home unavailable. Choose the original launcher in Home settings.");openHomeSettings();
 }
 ComponentName homeAlias(){return new ComponentName(this,"com.trailos.dashboard.OptionalHome");}
 void openHomeSettings(){try{startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));}catch(Exception e){warn("Home selection unavailable on this radio.");}}
 void offerHome(){
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Optional home app")
   .setMessage("Parked testing only. Enable TrailOS as a selectable Android Home app, then choose it yourself in Android settings. The original Hamilton launcher remains installed. To restore it, open TrailOS settings and choose Restore stock Home. Hardware Home and startup may behave differently on this radio.")
   .setNegativeButton("Cancel",null).setPositiveButton("Open Home settings",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
    try{getPackageManager().setComponentEnabledSetting(homeAlias(),PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);openHomeSettings();}catch(Exception e){warn("Home option unavailable.");}
   }}).show();
 }
 void restoreHome(){
  resumeUntil=0;try{getPackageManager().setComponentEnabledSetting(homeAlias(),PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);openHomeSettings();}
  catch(Exception e){warn("Choose Hamilton or Quickstep in system Home settings.");openHomeSettings();}
 }
 Drawable icon(String pkg){try{return getPackageManager().getApplicationIcon(pkg);}catch(Exception e){return null;}}
 void tile(LinearLayout parent,String title,String sub,String pkg,boolean prominent,boolean enabled,Runnable r,boolean horizontal){
  LinearLayout b=row();b.setGravity(Gravity.CENTER_VERTICAL);b.setPadding(dp(12),dp(7),dp(12),dp(7));b.setBackground(shape(prominent?CARD:KEY,prominent?AMBER:EDGE,10));
  Drawable d=pkg==null?null:icon(pkg);
  if(d!=null){ImageView iv=new ImageView(this);iv.setImageDrawable(d);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);b.addView(iv,new LinearLayout.LayoutParams(dp(28),dp(28)));gap(b,7);}
  else if(pkg==null&&(title.equals("Navigate")||title.equals("Apps")||title.equals("Settings"))){b.addView(new DockIcon(this,title,prominent?AMBER:TEXT),new LinearLayout.LayoutParams(dp(26),dp(26)));gap(b,9);}
  LinearLayout ll=col();ll.setGravity(Gravity.CENTER_VERTICAL);b.addView(ll,new LinearLayout.LayoutParams(0,-2,1));ll.addView(one(title,16,prominent?AMBER:TEXT,true));
  if(!sub.isEmpty()){gap(ll,3);ll.addView(one(sub,13,MUTED,false));}
  if(enabled)click(b,title,r);else b.setAlpha(.52f);
  parent.addView(b,horizontal?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
 }
 void action(LinearLayout parent,String title,Runnable r){TextView v=one(title,15,TEXT,true);v.setGravity(Gravity.CENTER);v.setBackground(shape(KEY,EDGE,9));click(v,title,r);parent.addView(v,new LinearLayout.LayoutParams(0,dp(48),1));}
 TextView buttonText(String title,boolean primary,Runnable run){
  TextView b=one(title,16,primary?BG:TEXT,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(10),0,dp(10),0);
  b.setBackground(shape(primary?AMBER:KEY,primary?0:EDGE,10));click(b,title,run);return b;
 }
 void putButton(LinearLayout row,String label,int width,Runnable run){
  TextView v=buttonText(label,false,run);row.addView(v,new LinearLayout.LayoutParams(dp(width),dp(48)));gap(row,6);
 }
 void setNight(boolean n){nightMap=n;getPreferences(0).edit().putBoolean("nightMap",n).apply();liveMap.setNight(n);if(themeButton!=null)themeButton.setText(n?"Day map":"Night map");}
 void openShortcut(int idx){String[] x=shortcuts[idx];launch(x[1],x[2].isEmpty()?null:x[2],x[0]);}
 int quickApp(){return Appearance.quickApp(getPreferences(0).getInt("quickApp080",2));}
 void buildDock(){
  dock.removeAllViews();
  tile(dock,"Navigate","",null,true,true,()->{if(mode==2)setMode(0);nav.navigate();},true);gap(dock,7);
  int idx=quickApp();String[] v=shortcuts[idx];boolean available=installed(v[1]);
  tile(dock,v[0],available?"":"Not installed",v[1],false,available,()->openShortcut(idx),true);gap(dock,7);
  tile(dock,"Apps","",null,false,true,this::showApps,true);gap(dock,7);
  tile(dock,"Settings","",null,false,true,this::showPreferences,true);
 }
 void chooseQuickApp(){
  int[] ids={2,1,3,5,6,7,8};String[] names=new String[ids.length];int current=0;
  for(int i=0;i<ids.length;i++){names[i]=shortcuts[ids[i]][0]+(installed(shortcuts[ids[i]][1])?"":" (not installed)");if(ids[i]==quickApp())current=i;}
  new AlertDialog.Builder(this).setTitle("Quick app in bottom dock").setSingleChoiceItems(names,current,(d,w)->{
   getPreferences(0).edit().putInt("quickApp080",ids[w]).apply();d.dismiss();buildDock();reopenPreferences();
  }).setNegativeButton("Cancel",null).show();
 }
 private boolean appearanceSafe(){
  if(gpsFix!=null&&!cachedFix&&ageSeconds(gpsFix)<=10&&gpsFix.hasSpeed()&&gpsFix.getSpeed()>1.5f){warn("Park before changing dashboard settings.");return false;}return true;
 }
 boolean canRestoreSettings(){if(!appearanceSafe())return false;if(!foreground||screenOff||(nav!=null&&(nav.routeInUse()||nav.offlineBusy()))||(trip!=null&&trip.recording)){warn("Park, end navigation, stop recording, and finish map imports before restoring.");return false;}return true;}
 void reloadAfterRestore(){restoringSettings=true;resumeUntil=0;prefClose();recreate();}
 private boolean canReloadAppearance(){
  if(!appearanceSafe())return false;
  if((nav!=null&&nav.routeInUse())||(trip!=null&&trip.recording)){warn("End the route or stop trip recording before changing skin or accent.");return false;}return true;
 }
 private void reloadAppearance(){
  prefClose();recreate();
 }
 void chooseSkin(){
  if(!canReloadAppearance())return;
  String[] choices={"Terrain · forest green / sand","Focus · slate / ice blue","Heritage · charcoal / copper"};
  new AlertDialog.Builder(this).setTitle("Dashboard skin").setSingleChoiceItems(choices,skin,(d,i)->{
   d.dismiss();if(i==skin||!canReloadAppearance())return;
   SharedPreferences.Editor ed=getPreferences(0).edit().putInt("skin080",i);
   if(accentColor!=0&&!Appearance.acceptable(accentColor,Appearance.palette(i,0)))ed.remove("accent080");ed.apply();reloadAppearance();
  }).setNegativeButton("Cancel",null).show();
 }
 String accentName(){
  if(accentColor==0)return "Skin default";for(int i=1;i<Appearance.ACCENTS.length;i++)if(accentColor==Appearance.ACCENTS[i])return Appearance.ACCENT_NAMES[i];
  return String.format(Locale.US,"#%06X",accentColor&0xffffff);
 }
 void chooseAccent(){
  if(!canReloadAppearance())return;
  String[] names=Arrays.copyOf(Appearance.ACCENT_NAMES,Appearance.ACCENT_NAMES.length+1);names[names.length-1]="Custom hex color…";
  int sel=names.length-1;for(int i=0;i<Appearance.ACCENTS.length;i++)if(accentColor==Appearance.ACCENTS[i])sel=i;
  new AlertDialog.Builder(this).setTitle("Accent color").setSingleChoiceItems(names,sel,(d,i)->{
   d.dismiss();if(i==names.length-1){customAccent();return;}applyAccent(Appearance.ACCENTS[i]);
  }).setNegativeButton("Cancel",null).show();
 }
 void customAccent(){
  EditText input=new EditText(this);input.setSingleLine(true);input.setHint("#E8C58C");
  input.setText(String.format(Locale.US,"#%06X",AMBER&0xffffff));
  LinearLayout box=col();box.setPadding(dp(20),dp(8),dp(20),dp(8));box.addView(input);
  box.addView(text("Choose a light, high-contrast accent for the dark dashboard surfaces.",14,MUTED,false));
  new AlertDialog.Builder(this).setTitle("Custom accent").setView(box).setPositiveButton("Apply",(d,w)->{
   try{applyAccent(Appearance.parseHex(input.getText().toString()));}catch(IllegalArgumentException e){warn(e.getMessage());}
  }).setNegativeButton("Cancel",null).show();
 }
 void applyAccent(int value){
  if(value==accentColor||!canReloadAppearance())return;
  if(value!=0&&!Appearance.acceptable(value,Appearance.palette(skin,0))){warn("This accent is too dark for readable controls. Choose a lighter color.");return;}
  getPreferences(0).edit().putInt("accent080",value).apply();reloadAppearance();
 }
 void chooseRoadLayout(){
  if(!appearanceSafe())return;
  new AlertDialog.Builder(this).setTitle("Road layout").setSingleChoiceItems(Appearance.LAYOUTS,roadLayout,(d,i)->{
   roadLayout=i;manualExpansion=null;getPreferences(0).edit().putInt("roadLayout080",i).apply();d.dismiss();applyMapLayout();reopenPreferences();
  }).setNegativeButton("Cancel",null).show();
 }
 void toggleAutoExpand(){if(!appearanceSafe())return;autoExpand=!autoExpand;manualExpansion=null;getPreferences(0).edit().putBoolean("autoExpand080",autoExpand).apply();applyMapLayout();reopenPreferences();}
 void toggleRoadArtwork(){if(!appearanceSafe())return;roadArtwork=!roadArtwork;getPreferences(0).edit().putBoolean("roadArtwork080",roadArtwork).apply();configureMedia();reopenPreferences();}
 void toggleRoadTelemetry(){if(!appearanceSafe())return;roadTelemetry=!roadTelemetry;getPreferences(0).edit().putBoolean("roadTelemetry080",roadTelemetry).apply();configureMedia();reopenPreferences();}
 void prefButton(LinearLayout parent,String title,Runnable r){TextView v=buttonText(title,false,r);v.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);v.setPadding(dp(15),0,dp(12),0);parent.addView(v,new LinearLayout.LayoutParams(-1,dp(49)));gap(parent,8);}
 void prefSection(LinearLayout parent,String title){TextView v=one(title,16,AMBER,true);v.setLetterSpacing(.05f);parent.addView(v);gap(parent,10);}
 void prefClose(){if(preferencesDialog!=null)preferencesDialog.dismiss();}
 void showPreferences(){
  if(preferencesDialog!=null&&preferencesDialog.isShowing())return;
  resumeUntil=0;final Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar);preferencesDialog=d;
  LinearLayout base=col();base.setPadding(dp(22),dp(16),dp(22),dp(12));base.setBackgroundColor(BG);
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);base.addView(top,new LinearLayout.LayoutParams(-1,dp(48)));
  top.addView(text("TrailOS settings",25,TEXT,true));spacer(top);TextView done=buttonText("Done",true,new Runnable(){public void run(){d.dismiss();}});top.addView(done,new LinearLayout.LayoutParams(dp(110),dp(48)));gap(base,12);
  LinearLayout columns=row();base.addView(columns,new LinearLayout.LayoutParams(-1,0,1));
  ScrollView leftScroll=new ScrollView(this);columns.addView(leftScroll,new LinearLayout.LayoutParams(0,-1,1));LinearLayout left=col();left.setPadding(0,0,dp(10),0);leftScroll.addView(left);
  ScrollView rightScroll=new ScrollView(this);columns.addView(rightScroll,new LinearLayout.LayoutParams(0,-1,1));LinearLayout right=col();right.setPadding(dp(10),0,0,0);rightScroll.addView(right);
  prefSection(left,"APPEARANCE & LAYOUT");
  prefButton(left,"Skin: "+Appearance.THEMES[skin],this::chooseSkin);
  prefButton(left,"Accent: "+accentName(),this::chooseAccent);
  prefButton(left,"Match map to skin: "+onOff(matchMapSkin),()->{if(!appearanceSafe())return;matchMapSkin=!matchMapSkin;getPreferences(0).edit().putBoolean("matchMapSkin090",matchMapSkin).apply();liveMap.setMapTheme(skin,matchMapSkin);reopenPreferences();});
  prefButton(left,"Road layout: "+Appearance.LAYOUTS[roadLayout],this::chooseRoadLayout);
  prefButton(left,"Expand map during navigation: "+onOff(autoExpand),this::toggleAutoExpand);
  prefButton(left,"Road album artwork: "+onOff(roadArtwork),this::toggleRoadArtwork);
  prefButton(left,"Road GPS metrics: "+onOff(roadTelemetry),this::toggleRoadTelemetry);
  prefButton(left,"Quick app: "+shortcuts[quickApp()][0],this::chooseQuickApp);
  prefSection(left,"STARTUP & DISPLAY");
  prefButton(left,"Startup dashboard: "+modeName(getPreferences(0).getInt("startupMode",0)),()->chooseStartupMode());
  prefButton(left,"Remember last mode: "+onOff(getPreferences(0).getBoolean("rememberMode",true)),()->{getPreferences(0).edit().putBoolean("rememberMode",!getPreferences(0).getBoolean("rememberMode",true)).apply();reopenPreferences();});
  prefButton(left,"Resume Spotify: "+onOff(getPreferences(0).getBoolean("resumeSpotify",false)),()->toggleResume());
  prefButton(left,immersive?"Full screen: On":"Full screen: Off",new Runnable(){public void run(){d.dismiss();toggleSystemBars();showPreferences();}});
  prefButton(left,nightMap?"Map theme: Night (tap for day)":"Map theme: Day (tap for night)",new Runnable(){public void run(){setNight(!nightMap);d.dismiss();showPreferences();}});
  prefButton(left,"Map engine: "+(getPreferences(0).getBoolean("vectorMap",true)?"Vector (MapLibre)":"Raster fallback"),()->{boolean n=!getPreferences(0).getBoolean("vectorMap",true);getPreferences(0).edit().putBoolean("vectorMap",n).apply();liveMap.setVectorEngine(n);reopenPreferences();});
  prefButton(left,"Map orientation: "+(getPreferences(0).getBoolean("headingUp",true)?"Heading up":"North up"),()->{boolean n=!getPreferences(0).getBoolean("headingUp",true);getPreferences(0).edit().putBoolean("headingUp",n).apply();liveMap.setHeadingUp(n);reopenPreferences();});
  prefButton(left,userMap?"Disable live map":"Enable live map",new Runnable(){public void run(){d.dismiss();toggleMap();}});
  prefSection(right,"NAVIGATION");
  prefButton(right,"Routing key: "+(nav.configured()?"Configured":"Set up"),()->{d.dismiss();nav.configure();});
  prefButton(right,"Voice directions: "+onOff(nav.voiceEnabled()),()->{d.dismiss();nav.toggleVoice();});
  prefButton(right,"Adaptive navigation zoom: "+onOff(nav.adaptiveZoomEnabled()),()->{d.dismiss();nav.toggleAdaptiveZoom();});
  prefButton(right,"Offline maps (import / manage)",()->{d.dismiss();nav.offlineMenu();});
  prefButton(right,"Smooth GPS display: "+onOff(nav.smoothGpsEnabled()),()->{d.dismiss();nav.toggleSmoothGps();});
  prefButton(right,"Navigation test",()->{d.dismiss();navReport();});
  prefSection(right,"SYSTEM & DIAGNOSTICS");
  prefButton(right,"Home selection: "+homeName(),()->{d.dismiss();offerHome();});
  prefButton(right,"Restore stock Home",()->{d.dismiss();restoreHome();});
  prefButton(right,"Startup & network test",()->{d.dismiss();systemReport();});
  prefButton(right,"Wi-Fi / hotspot settings",()->{d.dismiss();openWifi();});
  prefButton(right,"CAN / vehicle interface test",()->{d.dismiss();vehicleReport();});
  prefButton(right,"Bluetooth / OBD-II test",()->{d.dismiss();startActivity(new Intent(this,BluetoothTestActivity.class));});
  prefButton(right,"Hamilton Home",new Runnable(){public void run(){d.dismiss();home();}});
  prefButton(right,"Waze compatibility test",new Runnable(){public void run(){d.dismiss();wazeReport();}});
  prefButton(right,"Export trip GPX",new Runnable(){public void run(){d.dismiss();exportTrip();}});
  prefButton(right,"Clear saved trip",new Runnable(){public void run(){d.dismiss();clearTrip();}});
  prefButton(right,"Map test",new Runnable(){public void run(){d.dismiss();mapReport();}});
  prefButton(right,"Media test",new Runnable(){public void run(){d.dismiss();showReport();}});
  prefButton(right,"Media permission help",()->{d.dismiss();showAccess();});
  prefSection(right,"SETTINGS BACKUP");
  prefButton(right,"Export settings & favorites",()->{d.dismiss();settingsBackup.exportSettings();});
  prefButton(right,"Restore settings & favorites",()->{d.dismiss();settingsBackup.importSettings();});


  TextView note=text("Parked testing only. Experimental online navigation. No firmware changes.",14,MUTED,false);base.addView(note);
  d.setContentView(base);d.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface dd){if(preferencesDialog==d){preferencesDialog=null;if(foreground){liveMap.setActive(mapVisible());applySystemBars();}}}});noteControlsOpened();d.show();if(d.getWindow()!=null)d.getWindow().setLayout(-1,-1);liveMap.setActive(false);
 }
 String onOff(boolean b){return b?"On":"Off";}
 String modeName(int m){return m==1?"Trail":m==2?"Music":"Road";}
 String homeName(){
  try{if(android.os.Build.VERSION.SDK_INT>=29){android.app.role.RoleManager r=getSystemService(android.app.role.RoleManager.class);if(r!=null&&r.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)&&r.isRoleHeld(android.app.role.RoleManager.ROLE_HOME))return "TrailOS";}
   android.content.pm.ResolveInfo r=getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
   return r==null||r.activityInfo==null?"Not resolved":getPackageName().equals(r.activityInfo.packageName)?"TrailOS":r.activityInfo.packageName.equals("com.android.launcher3")?"Hamilton / Quickstep":r.activityInfo.packageName;
  }catch(Exception e){return "Unknown";}
 }
 void reopenPreferences(){prefClose();showPreferences();}
 void chooseStartupMode(){
  String[] names={"Road","Trail","Music"};
  new AlertDialog.Builder(this).setTitle("Startup dashboard (when remember mode is off)").setSingleChoiceItems(names,getPreferences(0).getInt("startupMode",0),(d,w)->{getPreferences(0).edit().putInt("startupMode",w).putBoolean("rememberMode",false).apply();d.dismiss();reopenPreferences();}).setNegativeButton("Cancel",null).show();
 }
 void toggleResume(){
  if(getPreferences(0).getBoolean("resumeSpotify",false)){resumeUntil=0;getPreferences(0).edit().putBoolean("resumeSpotify",false).apply();reopenPreferences();return;}
  new AlertDialog.Builder(this).setTitle("Optional Spotify resume").setMessage("On a new Home startup or an observed display wake after 30 seconds, TrailOS may send Play to an existing paused native Spotify media session for up to 90 seconds only if internet is validated, media access is enabled, and Android reports no active audio or call mode. It never opens Spotify or sends a global media key automatically. This may not work on all wake cycles. Volume is not changed.").setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{getPreferences(0).edit().putBoolean("resumeSpotify",true).apply();reopenPreferences();}).show();
 }
 void openWifi(){resumeUntil=0;try{startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));}catch(Exception e){warn("Wi-Fi settings unavailable.");}}
 void updateNetwork(){
  boolean validated=false,wifiConnected=false;String transport="None";boolean known=true, available=false;
  try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);Network n=cm==null?null:cm.getActiveNetwork();NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);available=c!=null;
   if(c!=null){validated=c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);transport=c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":c.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)?"Bluetooth":c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobile":c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN":"Other";}
   if(cm!=null)for(Network candidate:cm.getAllNetworks()){NetworkCapabilities cap=cm.getNetworkCapabilities(candidate);if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){wifiConnected=true;break;}}
  }catch(Exception e){known=false;}
  if(known&&foreground&&!screenOff)startupMetrics.network(SystemClock.elapsedRealtime(),wifiConnected,validated);
  if(!networkKnown||online!=validated||!transport.equals(netTransport)){if(networkKnown&&!online&&validated)reconnectCount++;networkSince=SystemClock.elapsedRealtime();}
  networkKnown=known;online=validated;netTransport=transport;
  network.setText(!known?"Network?":validated?transport+" online":available?transport+" · no internet":"Offline");
  network.setTextColor(validated?0xff9cdbb2:AMBER);
  if(liveMap!=null)liveMap.setNetworkAvailable(validated);
 }
 void reportDialog(String title,String report,String extra,Runnable action){
  ScrollView scroll=new ScrollView(this);TextView t=text(report,15,TEXT,false);t.setTextIsSelectable(true);t.setPadding(dp(16),dp(10),dp(16),dp(10));scroll.addView(t);
  AlertDialog.Builder b=new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle(title).setView(scroll).setNegativeButton("Close",null).setPositiveButton("Copy report",(d,w)->{ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null){cb.setPrimaryClip(ClipData.newPlainText(title,report));Toast.makeText(this,"Report copied",Toast.LENGTH_SHORT).show();}});
  if(extra!=null)b.setNeutralButton(extra,(d,w)->action.run());b.show();
 }
 void systemReport(){
  updateNetwork();StringBuilder b=new StringBuilder("TRAILOS SYSTEM TEST 1.0.0\n");
  b.append("Home: ").append(homeName()).append('\n');
  b.append("Home option enabled: ").append(getPackageManager().getComponentEnabledSetting(homeAlias())==PackageManager.COMPONENT_ENABLED_STATE_ENABLED).append('\n');
  b.append("Skin: ").append(Appearance.THEMES[skin]).append(" | Accent: ").append(accentName()).append(" | Road layout: ").append(Appearance.LAYOUTS[roadLayout]).append(" | Auto expand: ").append(autoExpand).append('\n');
  b.append("Current mode: ").append(modeName(mode)).append(" | remember: ").append(getPreferences(0).getBoolean("rememberMode",true)).append('\n');
  b.append("Device uptime min: ").append(SystemClock.elapsedRealtime()/60000).append(" | Activity age sec: ").append((SystemClock.elapsedRealtime()-createdAt)/1000).append('\n');
  b.append("Activity resumes: ").append(resumeCount).append(" | Display wakes observed: ").append(wakeCount).append('\n');
  b.append("Transport: ").append(netTransport).append(" | Internet validated: ").append(online).append('\n');
  b.append("Seconds in current observed network state: ").append((SystemClock.elapsedRealtime()-networkSince)/1000).append(" | Recoveries observed: ").append(reconnectCount).append('\n');
  b.append(startupMetrics.report());
  b.append("Immediate repeated Home intents ignored: ").append(duplicateHomeCount).append('\n');
  b.append("Spotify resume: ").append(onOff(getPreferences(0).getBoolean("resumeSpotify",false))).append(" | ").append(resumeResult).append('\n');
  b.append("Media access: ").append(permission).append('\n');
  b.append("Only observed while process lives. Wake events may differ from ignition. Network validation uses Android state, not a test server. No network names, addresses or credentials collected.");
  reportDialog("Startup & network test",b.toString(),"Wi-Fi settings",()->openWifi());
 }
 void vehicleReport(){reportDialog("CAN / vehicle interface test",VehicleDiagnostics.report(this),"Open Car Info",()->openShortcut(7));}
 boolean maintenanceApp(String pkg,String cls){
  return pkg.equals("com.lfg.szchoiceway.canupgrade")||pkg.equals("com.szchoiceway.eventcenter")||pkg.equals("com.szchoiceway.learn.key")||pkg.equals("com.carsyso.ota")||pkg.equals("com.example.android.systemupdatersample");
 }
 void showApps(){
  if(appDrawer!=null&&appDrawer.isShowing())return;resumeUntil=0;
  final Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar);appDrawer=d;
  LinearLayout root=col();root.setBackgroundColor(BG);root.setPadding(dp(18),dp(12),dp(18),dp(10));
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);top.addView(text("Applications",26,TEXT,true));spacer(top);
  putButton(top,"Hamilton Home",170,()->{d.dismiss();home();});putButton(top,"Android settings",180,()->{d.dismiss();try{startActivity(new Intent(Settings.ACTION_SETTINGS));}catch(Exception e){warn("Android settings unavailable.");}});putButton(top,"Done",95,()->d.dismiss());root.addView(top,new LinearLayout.LayoutParams(-1,dp(48)));gap(root,10);
  ScrollView sc=new ScrollView(this);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));LinearLayout list=col();sc.addView(list);
  PackageManager pm=getPackageManager();List<android.content.pm.ResolveInfo> items=new ArrayList<>(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0));
  Collections.sort(items,(a,b)->a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
  LinearLayout line=null;int count=0;boolean mapsListed=false;Set<String> seen=new HashSet<>();
  for(android.content.pm.ResolveInfo r:items){if(r.activityInfo==null)continue;String pkg=r.activityInfo.packageName, cls=r.activityInfo.name, title=r.loadLabel(pm).toString();if(pkg.equals(getPackageName())||!r.activityInfo.exported||!r.activityInfo.enabled||maintenanceApp(pkg,cls)||!seen.add(pkg+"/"+cls))continue;
   if("com.google.android.apps.maps".equals(pkg))mapsListed=true;
   if(count%4==0){line=row();list.addView(line,new LinearLayout.LayoutParams(-1,dp(72)));gap(list,8);}
   if(count%4!=0)gap(line,8);tile(line,title,"",pkg,false,true,()->{d.dismiss();launch(pkg,cls,title);},true);count++;
  }
  if(!mapsListed&&installed(shortcuts[0][1])){if(count%4==0){line=row();list.addView(line,new LinearLayout.LayoutParams(-1,dp(72)));gap(list,8);}else gap(line,8);tile(line,"Google Maps","",shortcuts[0][1],false,true,()->{d.dismiss();openShortcut(0);},true);count++;}
  if(line!=null&&count%4!=0)for(int j=count%4;j<4;j++){gap(line,8);line.addView(new View(this),new LinearLayout.LayoutParams(0,-1,1));}
  root.addView(text("Visible launcher apps · firmware / key-learning tools remain in Hamilton Home",13,MUTED,false));
  d.setContentView(root);d.setOnDismissListener(x->{if(appDrawer==d)appDrawer=null;if(liveMap!=null)liveMap.setActive(mapVisible());});noteControlsOpened();d.show();if(d.getWindow()!=null)d.getWindow().setLayout(-1,-1);liveMap.setActive(false);
 }
 void build(){
  LinearLayout root=col();root.setPadding(dp(8),dp(5),dp(8),dp(5));root.setBackgroundColor(BG);setContentView(root);
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,new LinearLayout.LayoutParams(-1,dp(46)));
  TextView brand=one("TRAILOS",screenWidthDp()<760?20:24,AMBER,true);brand.setTypeface(Typeface.create(palette.brand,Typeface.BOLD));brand.setLetterSpacing(skin==Appearance.HERITAGE?.04f:.10f);top.addView(brand);gap(top,12);
  int mw=screenWidthDp()>=1100?96:screenWidthDp()>=800?76:64;
  String[] modes={"ROAD","TRAIL","MUSIC"};
  for(int i=0;i<3;i++){final int m=i;modeButtons[i]=buttonText(modes[i],i==0,()->setMode(m));modeButtons[i].setTextSize(screenWidthDp()<800?13:15);modeButtons[i].setPadding(dp(3),0,dp(3),0);top.addView(modeButtons[i],new LinearLayout.LayoutParams(dp(mw),dp(44)));gap(top,4);}
  spacer(top);
  gpsStatus=one("Map off",12,MUTED,true);gpsStatus.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);gpsStatus.setMaxWidth(dp(screenWidthDp()<760?96:150));top.addView(gpsStatus,new LinearLayout.LayoutParams(-2,-1));gap(top,8);
  network=one("Network…",12,MUTED,true);network.setPadding(dp(7),dp(8),dp(7),dp(8));network.setBackground(shape(KEY,EDGE,8));network.setMaxWidth(dp(screenWidthDp()<760?84:116));click(network,"Internet status and Wi-Fi settings",this::systemReport);top.addView(network);gap(top,8);
  clock=one("",16,TEXT,true);top.addView(clock);updateClock();gap(root,6);
  LinearLayout main=row();root.addView(main,new LinearLayout.LayoutParams(-1,0,1));
  mapPane=col();mapPane.setBackground(shape(CARD,EDGE,palette.radius));mapPane.setPadding(dp(2),dp(2),dp(2),dp(2));main.addView(mapPane,new LinearLayout.LayoutParams(0,-1,3.55f));
  mapFrame=new FrameLayout(this);mapFrame.setBackground(shape(KEY,0,palette.radius));mapFrame.setClipToOutline(true);mapPane.addView(mapFrame,new LinearLayout.LayoutParams(-1,0,1));
  liveMap=new LiveMapView(this);liveMap.setMapTheme(skin,matchMapSkin);liveMap.setNight(nightMap);liveMap.setHeadingUp(getPreferences(0).getBoolean("headingUp",true));liveMap.setVectorEngine(getPreferences(0).getBoolean("vectorMap",true));mapFrame.addView(liveMap,new FrameLayout.LayoutParams(-1,-1));
  nav=new NavigationController(this,liveMap,mapFrame);
  // Large floating controls, separated from the turn card and bottom-right attribution.
  mapTools=col();FrameLayout.LayoutParams tlp=new FrameLayout.LayoutParams(dp(48),-2,Gravity.TOP|Gravity.END);tlp.topMargin=dp(8);tlp.rightMargin=dp(8);mapFrame.addView(mapTools,tlp);
  int[] tools={HudControl.CENTER,HudControl.PLUS,HudControl.MINUS,HudControl.EXPAND};
  String[] captions={"Recenter on vehicle","Zoom in","Zoom out","Expand map"};
  Runnable[] actions={()->liveMap.recenter(),()->liveMap.zoomBy(1),()->liveMap.zoomBy(-1),this::toggleExpand};
  for(int i=0;i<tools.length;i++){HudControl b=new HudControl(this,tools[i],captions[i],actions[i]);hudControls[i]=b;if(tools[i]==HudControl.EXPAND)expandControl=b;}
  layoutHudTools(false);
  mapFrame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{if(nav!=null&&r-l>0&&b-t>0){float density=getResources().getDisplayMetrics().density;float h=(b-t)/density;layoutHudTools(h<248);nav.resizeOverlay((r-l)/density,h);}});
  paneGap=new View(this);main.addView(paneGap,new LinearLayout.LayoutParams(dp(6),1));
  mediaPane=card(main,1f);mediaPane.setPadding(dp(10),dp(10),dp(10),dp(9));mediaPane.setBackground(shape(CARD,EDGE,palette.radius));
  LinearLayout titleRow=row();titleRow.setGravity(Gravity.CENTER_VERTICAL);mediaPane.addView(titleRow,new LinearLayout.LayoutParams(-1,dp(22)));
  label(titleRow,"NOW PLAYING");spacer(titleRow);access=one("Media access off",11,MUTED,false);titleRow.addView(access);gap(mediaPane,5);
  mediaMeta=col();mediaMeta.setGravity(Gravity.CENTER_HORIZONTAL);mediaPane.addView(mediaMeta,new LinearLayout.LayoutParams(-1,0,1));
  FrameLayout cover=new FrameLayout(this);coverView=cover;cover.setBackground(shape(KEY,EDGE,palette.radius));cover.setClipToOutline(true);mediaMeta.addView(cover,new LinearLayout.LayoutParams(dp(84),dp(84)));
  artPlaceholder=text("♪",40,MUTED,true);artPlaceholder.setGravity(Gravity.CENTER);cover.addView(artPlaceholder,new FrameLayout.LayoutParams(-1,-1));art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(art,new FrameLayout.LayoutParams(-1,-1));art.setVisibility(View.GONE);click(cover,"Open current media app or Spotify",this::openActiveMediaApp);cover.setTooltipText("Open media app");
  mediaArtGap=new View(this);mediaMeta.addView(mediaArtGap,new LinearLayout.LayoutParams(1,dp(6)));
  mediaInfo=col();mediaInfo.setGravity(Gravity.TOP);mediaMeta.addView(mediaInfo,new LinearLayout.LayoutParams(-1,0,1));
  track=text("No active music",21,TEXT,true);track.setMaxLines(3);track.setEllipsize(TextUtils.TruncateAt.END);track.setAutoSizeTextTypeUniformWithConfiguration(13,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);mediaInfo.addView(track,new LinearLayout.LayoutParams(-1,-2));
  gap(mediaInfo,3);artist=text("",16,MUTED,false);artist.setMaxLines(2);artist.setEllipsize(TextUtils.TruncateAt.END);mediaInfo.addView(artist,new LinearLayout.LayoutParams(-1,-2));
  source=one("Android audio status",12,AMBER,false);mediaInfo.addView(source);
  mediaMeta.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->fitArtwork(r-l,b-t));
  gap(mediaPane,5);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(AMBER));progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(EDGE));mediaPane.addView(progress,new LinearLayout.LayoutParams(-1,dp(6)));
  gap(mediaPane,3);LinearLayout times=row();mediaPane.addView(times,new LinearLayout.LayoutParams(-1,dp(18)));elapsed=one("—",12,MUTED,false);duration=one("—",12,MUTED,false);times.addView(elapsed);spacer(times);times.addView(duration);
  gap(mediaPane,5);mediaControls=row();mediaPane.addView(mediaControls,new LinearLayout.LayoutParams(-1,dp(48)));
  Control prev=new Control(0);mediaControls.addView(prev,new LinearLayout.LayoutParams(0,-1,1));gap(mediaControls,4);center=new Control(1);mediaControls.addView(center,new LinearLayout.LayoutParams(0,-1,1.25f));gap(mediaControls,4);Control next=new Control(2);mediaControls.addView(next,new LinearLayout.LayoutParams(0,-1,1));
  mediaHeadingRow=col();mediaPane.addView(mediaHeadingRow,new LinearLayout.LayoutParams(-1,-2));gap(mediaHeadingRow,7);
  View line=new View(this);line.setBackgroundColor(EDGE);mediaHeadingRow.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));gap(mediaHeadingRow,6);
  heading=text("Altitude —  ·  Course —",13,MUTED,false);heading.setMaxLines(2);mediaHeadingRow.addView(heading);
  buildTrailPane(main);
  gap(root,6);dock=row();root.addView(dock,new LinearLayout.LayoutParams(-1,dp(48)));buildDock();gap(root,3);
  LinearLayout footer=row();footer.setGravity(Gravity.CENTER_VERTICAL);root.addView(footer,new LinearLayout.LayoutParams(-1,dp(15)));feedback=one("Parked testing only",11,MUTED,false);footer.addView(feedback,new LinearLayout.LayoutParams(0,-2,1));recIndicator=one("",11,AMBER,true);footer.addView(recIndicator);gap(footer,10);footer.addView(one("v1.0.0 · "+Appearance.THEMES[skin],11,MUTED,false));
  layoutReady=true;
 }
 void setMode(int m){
  if(m!=mode)manualExpansion=null;
  mode=m;getPreferences(0).edit().putInt("lastMode",m).apply();
  for(int i=0;i<3;i++)if(modeButtons[i]!=null){modeButtons[i].setBackground(shape(i==m?AMBER:KEY,i==m?0:EDGE,palette.radius));modeButtons[i].setTextColor(i==m?BG:TEXT);}
  configureMedia();applyMapLayout();liveMap.setTrail(m==1,trip.all);liveMap.setActive(mapVisible());updateTripPanel();
 }
 void layoutHudTools(boolean compact){
  if(shortTools!=null&&shortTools==compact)return;shortTools=compact;
  for(HudControl b:hudControls)if(b!=null&&b.getParent() instanceof ViewGroup)((ViewGroup)b.getParent()).removeView(b);
  mapTools.removeAllViews();FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)mapTools.getLayoutParams();p.width=dp(compact?101:48);mapTools.setLayoutParams(p);
  if(compact){
   for(int r=0;r<2;r++){LinearLayout row=row();mapTools.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));row.addView(hudControls[r*2],new LinearLayout.LayoutParams(dp(48),dp(48)));gap(row,5);row.addView(hudControls[r*2+1],new LinearLayout.LayoutParams(dp(48),dp(48)));if(r==0)gap(mapTools,5);}
  }else for(int i=0;i<4;i++){mapTools.addView(hudControls[i],new LinearLayout.LayoutParams(dp(48),dp(48)));if(i<3)gap(mapTools,5);}
 }
 void toggleExpand(){
  if(mode==2)return;manualExpansion=!expandedMap;applyMapLayout();
 }
 void onNavigationPresentationChanged(){if(layoutReady)applyMapLayout();}
 void applyMapLayout(){
  if(!layoutReady||mapPane==null||mediaPane==null||trailPane==null)return;
  boolean expanded=Appearance.expanded(mode,roadLayout,autoExpand,nav!=null&&nav.guiding(),manualExpansion);
  if(appliedMode==mode&&appliedRoadLayout==roadLayout&&expandedMap==expanded)return;
  expandedMap=expanded;appliedMode=mode;appliedRoadLayout=roadLayout;
  LinearLayout.LayoutParams mp=(LinearLayout.LayoutParams)mapPane.getLayoutParams();mp.weight=Appearance.fitWeight(mode,roadLayout,screenWidthDp()-24);mapPane.setLayoutParams(mp);
  mapPane.setVisibility(mode==2?View.GONE:View.VISIBLE);
  paneGap.setVisibility(mode==2||expanded?View.GONE:View.VISIBLE);
  mediaPane.setVisibility(mode==2||(mode==0&&!expanded)?View.VISIBLE:View.GONE);
  trailPane.setVisibility(mode==1&&!expanded?View.VISIBLE:View.GONE);
  if(expandControl!=null)expandControl.expanded(expanded);
 }
 void configureMedia(){
  if(mediaMeta==null)return;boolean music=mode==2;
  mediaMeta.setOrientation(music?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);mediaMeta.setGravity(music?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);
  mediaInfo.setLayoutParams(music?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
  mediaArtGap.setLayoutParams(music?new LinearLayout.LayoutParams(dp(16),1):new LinearLayout.LayoutParams(1,dp(10)));
  mediaInfo.setGravity(music?Gravity.CENTER_VERTICAL:Gravity.TOP);
  track.setMaxLines(3);mediaTitleMax=-1;track.setAutoSizeTextTypeUniformWithConfiguration(music?20:14,music?36:21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  artist.setTextSize(music?23:16);source.setTextSize(music?15:12);source.setVisibility(music?View.VISIBLE:View.GONE);access.setVisibility(music?View.VISIBLE:View.GONE);
  mediaHeadingRow.setVisibility(music||roadTelemetry?View.VISIBLE:View.GONE);
  LinearLayout.LayoutParams cp=(LinearLayout.LayoutParams)mediaControls.getLayoutParams();cp.height=dp(music?64:48);mediaControls.setLayoutParams(cp);
  fitArtwork(mediaMeta.getWidth(),mediaMeta.getHeight());
 }
 void fitArtwork(int w,int h){
  if(coverView==null||w<=0||h<=0)return;boolean music=mode==2;
  float density=getResources().getDisplayMetrics().density;int wd=Math.round(w/density),hd=Math.round(h/density);
  int titleMax=music?36:MediaLayout.roadTitle(wd);
  if(mediaTitleMax!=titleMax){mediaTitleMax=titleMax;track.setAutoSizeTextTypeUniformWithConfiguration(music?20:14,titleMax,1,android.util.TypedValue.COMPLEX_UNIT_SP);}
  int side=dp(MediaLayout.artwork(wd,hd,music,roadArtwork));
  boolean show=side>0;coverView.setVisibility(show?View.VISIBLE:View.GONE);mediaArtGap.setVisibility(show?View.VISIBLE:View.GONE);
  if(!show)return;
  LinearLayout.LayoutParams cp=(LinearLayout.LayoutParams)coverView.getLayoutParams();if(cp.width!=side||cp.height!=side){cp.width=side;cp.height=side;coverView.setLayoutParams(cp);}
 }
 TextView metric(LinearLayout row,String label){
  LinearLayout c=col();c.setPadding(dp(10),dp(8),dp(10),dp(8));c.setBackground(shape(KEY,EDGE,10));row.addView(c,new LinearLayout.LayoutParams(0,-1,1));
  c.addView(one(label,12,MUTED,true));spacer(c);TextView v=one("—",24,TEXT,true);c.addView(v);return v;
 }
 void buildTrailPane(LinearLayout main){
  trailPane=card(main,1f);trailPane.setPadding(dp(10),dp(10),dp(10),dp(8));trailPane.setBackground(shape(CARD,EDGE,palette.radius));
  label(trailPane,"TRIP TELEMETRY");gap(trailPane,6);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(false);trailPane.addView(sc,new LinearLayout.LayoutParams(-1,0,1));LinearLayout telemetry=col();sc.addView(telemetry,new ScrollView.LayoutParams(-1,-2));
  LinearLayout first=row();telemetry.addView(first,new LinearLayout.LayoutParams(-1,dp(59)));speedValue=metric(first,"SPEED");gap(first,6);courseValue=metric(first,"COURSE");
  gap(telemetry,6);LinearLayout second=row();telemetry.addView(second,new LinearLayout.LayoutParams(-1,dp(59)));altValue=metric(second,"ELEVATION");gap(second,6);tripValue=metric(second,"TRIP");
  gap(telemetry,7);tripStats=text("",13,MUTED,false);tripStats.setMaxLines(3);telemetry.addView(tripStats);gap(telemetry,6);
  tripState=text("",13,AMBER,true);tripState.setMaxLines(3);telemetry.addView(tripState,new LinearLayout.LayoutParams(-1,-2));gap(telemetry,6);
  TextView ex=buttonText("Export GPX",false,this::exportTrip);telemetry.addView(ex,new LinearLayout.LayoutParams(-1,dp(48)));gap(telemetry,4);
  gap(trailPane,6);LinearLayout buttons=row();trailPane.addView(buttons,new LinearLayout.LayoutParams(-1,dp(48)));recordButton=buttonText("Record",true,this::toggleTrip);buttons.addView(recordButton,new LinearLayout.LayoutParams(0,-1,1));gap(buttons,6);
  TextView wp=buttonText("Waypoint",false,this::saveWaypoint);wp.setTextSize(14);wp.setPadding(dp(3),0,dp(3),0);buttons.addView(wp,new LinearLayout.LayoutParams(0,-1,1));
  trailPane.setVisibility(View.GONE);
 }
 void updateTripPanel(){
  if(tripState==null||trip==null)return;boolean good=userMap&&!cachedFix&&TripStore.good(gpsFix);
  Location l=gpsFix;boolean speed=good&&l.hasSpeed()&&l.hasSpeedAccuracy()&&l.getSpeedAccuracyMetersPerSecond()<=2;
  speedValue.setText(speed?Math.round(l.getSpeed()*2.23694)+" mph":"—");
  courseValue.setText(speed&&l.getSpeed()>=2&&l.hasBearing()&&l.hasBearingAccuracy()&&l.getBearingAccuracyDegrees()<=30?(Math.round(l.getBearing())%360)+"°":"—");
  altValue.setText(good&&l.hasAltitude()?"~"+Math.round(l.getAltitude()*3.28084)+" ft":"—");
  tripValue.setText(String.format(Locale.US,"%.2f mi",trip.meters/1609.344));
  tripStats.setText((trip.altSamples>=2?"Ascent ~"+Math.round(trip.ascent*3.28084)+" ft · Descent ~"+Math.round(trip.descent*3.28084)+" ft":"Ascent — · Descent —")+"\n"+trip.count()+" points · "+trip.waypoints()+" waypoints");
  if(recIndicator!=null)recIndicator.setText(trip.recording?"REC · local trip":"");
  String status=!trip.error.isEmpty()?trip.error:trip.recording?(good?"Recording locally":"Recording armed · waiting for accurate GPS"):(trip.all.isEmpty()?"Ready · records while TrailOS is visible":"Trip saved · recording stopped");
  tripState.setText(status);recordButton.setText(trip.recording?"Stop":trip.all.isEmpty()?"Record":"Resume");
  recordButton.setBackground(shape(trip.recording?0xfff1c9a1:AMBER,0,10));
 }
 void toggleTrip(){
  if(trip.recording){trip.stop();updateTripPanel();return;}
  if(!userMap||checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){warn("Enable precise live location in Settings first.");return;}
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Record a local trip").setMessage("TrailOS saves accurate location samples and optional elevation in its private storage. Recording stops when leaving TrailOS; resume to add another segment to the saved trip. No trip upload. GPX export exposes the saved locations to the destination you choose. Clear the previous trip in Settings to start fresh.")
    .setNegativeButton("Cancel",null).setPositiveButton("Start / resume",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){if(trip.start()){if(!cachedFix)trip.accept(gpsFix);liveMap.setTrail(mode==1,trip.all);}updateTripPanel();}}).show();
 }
 void saveWaypoint(){
  if(!userMap||cachedFix||!TripStore.good(gpsFix)){warn("An accurate live fix is required to save a waypoint.");return;}
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Save waypoint locally?").setMessage("Saves your current position in the trip file. It will be included in GPX export.").setNegativeButton("Cancel",null).setPositiveButton("Save",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){if(userMap&&!cachedFix&&trip.waypoint(gpsFix)){liveMap.setTrail(mode==1,trip.all);updateTripPanel();}else warn("Waypoint unavailable — check location or storage.");}}).show();
 }
 void clearTrip(){
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Clear saved trip?").setMessage("Permanently removes locally recorded points and waypoints from TrailOS. Export first if you want a copy.").setNegativeButton("Cancel",null).setPositiveButton("Clear",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){if(!trip.clear())warn(trip.error);liveMap.setTrail(mode==1,trip.all);updateTripPanel();}}).show();
 }
 void exportTrip(){
  if(trip.all.isEmpty()){warn("No trip or waypoints to export.");return;}trip.stop();updateTripPanel();
  try{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/gpx+xml").putExtra(Intent.EXTRA_TITLE,"TrailOS-trip.gpx");startActivityForResult(i,81);}catch(Exception e){warn("Document picker unavailable.");}
 }
 @Override protected void onActivityResult(int req,int result,Intent data){
  super.onActivityResult(req,result,data);if(settingsBackup!=null&&settingsBackup.onResult(req,result,data))return;if(req==OfflineMaps.REQUEST&&nav!=null){nav.importResult(result,data);return;}if(req==81&&result==RESULT_OK&&data!=null&&data.getData()!=null){
   try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new java.io.IOException();trip.export(out);warn("GPX exported.");}catch(Exception e){warn("GPX export failed.");}
  }
 }
 void wazeReport(){
  final String report=WazeDiagnostics.report(this);ScrollView scroll=new ScrollView(this);TextView box=text(report,15,TEXT,false);box.setTextIsSelectable(true);box.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(box);
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Waze compatibility test").setView(scroll).setNegativeButton("Close",null).setPositiveButton("Copy report",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null){cb.setPrimaryClip(ClipData.newPlainText("TrailOS Waze test",report));Toast.makeText(MainActivity.this,"Report copied",Toast.LENGTH_SHORT).show();}}})
   .setNeutralButton(installed("com.waze")?"Open Waze":"Install Waze",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){if(installed("com.waze"))openShortcut(4);else try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id=com.waze")));}catch(Exception e){warn("Open Play Store and search for Waze.");}}}).show();
 }
 void toggleMap(){
  if(userMap){if(nav!=null)nav.clear();trip.stop();userMap=false;getPreferences(0).edit().putBoolean("liveMap",false).apply();stopGps();gpsFix=null;cachedFix=false;providerFixes.clear();liveMap.setEnabledMap(false);updateGps();return;}
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Enable live vector map").setMessage("TrailOS uses Android's available location providers (GPS, fused and network) while this dashboard is visible. To draw a live map, MapLibre requests visible map resources from OpenFreeMap, or from the OpenStreetMap tile service when raster fallback is selected. Requested map tile coordinates indicate the area being viewed. Location history is recorded locally only if you explicitly start or save a trip in Trail Mode. Map resources may be cached. You can import Shortbread vector MBTiles files for local maps; select a saved map before losing internet. Favorites and recent destinations are stored privately on this device. Online navigation is optional; requests disclose origin, destination and search query to OpenRouteService after setup. Google Maps remains a separate shortcut. Enable only while parked.")
   .setNegativeButton("Cancel",null).setPositiveButton("Enable map",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
     userMap=true;getPreferences(0).edit().putBoolean("liveMap",true).apply();liveMap.setEnabledMap(true);
     if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},36);}else startGps();updateGps();
   }}).show();
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] grant){super.onRequestPermissionsResult(r,p,grant);if(r==36){if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){userMap=false;getPreferences(0).edit().putBoolean("liveMap",false).apply();liveMap.setEnabledMap(false);warn("Precise location permission was not granted.");}else if(userMap)startGps();updateGps();}}
 boolean mapManagementForeground(){return foreground&&!screenOff&&!isFinishing();}
 Location preciseOfflineFix(){
  if(!userMap||cachedFix||gpsFix==null||ageSeconds(gpsFix)>10||!gpsFix.hasAccuracy()||gpsFix.getAccuracy()>25||LocationManager.NETWORK_PROVIDER.equals(gpsFix.getProvider())||"passive".equals(gpsFix.getProvider()))return null;
  return new Location(gpsFix);
 }
 long ageSeconds(Location l){return Math.max(0,(SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos())/1000000000L);}
 boolean validFix(Location l){return l!=null&&Double.isFinite(l.getLatitude())&&Double.isFinite(l.getLongitude())&&Math.abs(l.getLatitude())<=90&&Math.abs(l.getLongitude())<=180&&l.getElapsedRealtimeNanos()>0&&l.hasAccuracy()&&Float.isFinite(l.getAccuracy())&&l.getAccuracy()>0;}
 void considerFix(Location l,boolean cached){
  if(!validFix(l)||ageSeconds(l)>600)return;
  String p=l.getProvider()==null?"unknown":l.getProvider();Location per=providerFixes.get(p);
  if(per==null||l.getElapsedRealtimeNanos()>=per.getElapsedRealtimeNanos())providerFixes.put(p,new Location(l));
  if(gpsFix!=null){
   long delta=(l.getElapsedRealtimeNanos()-gpsFix.getElapsedRealtimeNanos())/1000000L;
   // Prefer recent accurate fixes; replace stale fixes with newer estimates, not older cache.
   if(delta < -15000)return;
   if(calledOlderOrWorse(l,delta,cached))return;
  }
  gpsFix=new Location(l);cachedFix=cached;liveMap.updateFix(gpsFix,cachedFix);
 }
 boolean calledOlderOrWorse(Location l,long delta,boolean cached){
  if(cached&&!cachedFix&&ageSeconds(gpsFix)<=30)return true;
  if(delta<0&&l.getAccuracy()>=gpsFix.getAccuracy())return true;
  if(delta<15000&&ageSeconds(gpsFix)<=30&&l.getAccuracy()>Math.max(15,gpsFix.getAccuracy()*2))return true;
  return false;
 }
 void startGps(){
  if(!foreground||screenOff||!userMap||gpsRunning||checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
  lm=(LocationManager)getSystemService(LOCATION_SERVICE);if(lm==null)return;
  if(gpsFix!=null&&ageSeconds(gpsFix)>600){gpsFix=null;cachedFix=false;liveMap.clearFix();}
  providerState.clear();providerFixes.clear();satellites=-1;usedSatellites=-1;
  for(String p:providers){
   try{
    if(!lm.getAllProviders().contains(p)){providerState.put(p,"Not present");continue;}
    if(!lm.isProviderEnabled(p)){providerState.put(p,"Disabled");continue;}
    try{considerFix(lm.getLastKnownLocation(p),true);}catch(Exception ignored){}
    lm.requestLocationUpdates(p,1000,0,gpsListener,Looper.getMainLooper());
    gpsRunning=true;providerState.put(p,"Listening");
   }catch(Exception e){providerState.put(p,e.getClass().getSimpleName());}
  }
  try{gnssRegistered=lm.registerGnssStatusCallback(gnssCallback,handler);}catch(Exception ignored){}
  updateGps();
 }
 void stopGps(){
  if(lm!=null){try{lm.removeUpdates(gpsListener);}catch(Exception ignored){}if(gnssRegistered)try{lm.unregisterGnssStatusCallback(gnssCallback);}catch(Exception ignored){}}
  gpsRunning=false;gnssRegistered=false;
 }
 void updateGps(){
  if(nav!=null){liveMap.setActive(mapVisible());nav.tick(gpsFix,cachedFix,userMap&&gpsRunning,foreground&&!screenOff,mapVisible(),online);applyMapLayout();}

  if(gpsStatus==null)return;updateTripPanel();
  if(!userMap){gpsStatus.setText("Map off");heading.setText("Speed —  ·  Course —\nAltitude —");return;}
  if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){gpsStatus.setText("Precise location required");heading.setText("Speed —  ·  Course —\nAltitude —");return;}
  if(gpsFix==null){gpsStatus.setText(gpsRunning?"Waiting for location":"Location providers unavailable");heading.setText("Speed —  ·  Course —\nAltitude —");return;}
  long age=ageSeconds(gpsFix);boolean stale=cachedFix||age>30;
  String provider=LocationManager.GPS_PROVIDER.equals(gpsFix.getProvider())?"GPS":"fused".equals(gpsFix.getProvider())?"Fused":"Network".equalsIgnoreCase(gpsFix.getProvider())?"Network":"Android";
  gpsStatus.setText((stale?"Last "+age+"s":provider)+" · ±"+Math.round(gpsFix.getAccuracy()*3.28084)+" ft");
  boolean precise=!stale&&age<=10&&gpsFix.getAccuracy()<=25&&!LocationManager.NETWORK_PROVIDER.equals(gpsFix.getProvider());
  String alt=precise&&gpsFix.hasAltitude()?"~"+Math.round(gpsFix.getAltitude()*3.28084)+" ft":"—";
  boolean moving=precise&&gpsFix.hasSpeed()&&gpsFix.hasSpeedAccuracy()&&gpsFix.getSpeedAccuracyMetersPerSecond()<=2;
  String speed=moving?Math.round(gpsFix.getSpeed()*2.23694)+" mph":"—";
  String course=moving&&gpsFix.getSpeed()>=2&&gpsFix.hasBearing()&&gpsFix.hasBearingAccuracy()&&gpsFix.getBearingAccuracyDegrees()<=30?Math.round(gpsFix.getBearing())+"°":"—";
  heading.setText("Speed "+speed+"  ·  Course "+course+"\nAltitude "+alt);
  liveMap.refreshMarkerAge();
 }
 void navReport(){
  final String report="TRAILOS NAVIGATION TEST 1.0.0\n"+nav.report();
  TextView v=text(report,16,TEXT,false);v.setPadding(dp(16),dp(12),dp(16),dp(12));v.setTextIsSelectable(true);
  new AlertDialog.Builder(this).setTitle("Navigation test").setView(v).setNegativeButton("Close",null).setPositiveButton("Copy report",(d,w)->{
   ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null)cb.setPrimaryClip(ClipData.newPlainText("TrailOS navigation test",report));
  }).show();
 }
 void mapReport(){
  StringBuilder s=new StringBuilder("TRAILOS MAP TEST 1.0.0\n");
  s.append("Skin: ").append(Appearance.THEMES[skin]).append(" | Road layout: ").append(Appearance.LAYOUTS[roadLayout]).append(" | Expanded map: ").append(expandedMap).append('\n');
  s.append("Dashboard mode: ").append(mode==0?"Road":mode==1?"Trail":"Music").append('\n');
  s.append("Map viewport px: ").append(mapFrame.getWidth()).append(" × ").append(mapFrame.getHeight()).append(" | Screen dp: ").append(screenWidthDp()).append(" × ").append(screenHeightDp()).append(" | Player visible: ").append(mediaPane.getVisibility()==View.VISIBLE).append('\n');
  s.append("Map enabled: ").append(userMap).append('\n');
  s.append("Precise permission: ").append(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED).append('\n');
  s.append("Location updates requested: ").append(gpsRunning).append('\n');
  for(String p:providers){s.append(p).append(": ").append(providerState.containsKey(p)?providerState.get(p):"Not requested");Location f=providerFixes.get(p);if(f!=null)s.append(" | age ").append(ageSeconds(f)).append("s | accuracy ").append(Math.round(f.getAccuracy()*3.28084)).append(" ft");s.append('\n');}
  s.append("GNSS satellites reported: ").append(satellites<0?"Unavailable":satellites).append(" | used: ").append(usedSatellites<0?"Unavailable":usedSatellites).append('\n');
  s.append("Selected location: ").append(gpsFix==null?"None":gpsFix.getProvider()).append('\n');
  if(gpsFix!=null){s.append("Cached: ").append(cachedFix).append(" | age sec: ").append(ageSeconds(gpsFix)).append('\n');s.append("Accuracy ft: ").append(Math.round(gpsFix.getAccuracy()*3.28084)).append('\n');}
  s.append("Map tiles: ").append(liveMap.tileStatus()).append('\n');
  if(nav!=null)s.append(nav.report()).append('\n');
  s.append("System PiP: ").append(getPackageManager().hasSystemFeature("android.software.picture_in_picture")).append('\n');
  String[] libs=getPackageManager().getSystemSharedLibraryNames();
  if(libs!=null)for(String l:libs)if(l.toLowerCase(Locale.ROOT).contains("window"))s.append("Window library: ").append(l).append('\n');
  s.append("\nInstalled Maps manifest (public resource read):\n");
  try(XmlResourceParser parser=getPackageManager().getResourcesForApplication("com.google.android.apps.maps").getAssets().openXmlResourceParser("AndroidManifest.xml")){
   final String ns="http://schemas.android.com/apk/res/android";boolean found=false;while(parser.next()!=XmlPullParser.END_DOCUMENT){if(parser.getEventType()!=XmlPullParser.START_TAG)continue;String tag=parser.getName();String name=parser.getAttributeValue(ns,"name");
    if("application".equals(tag)||("activity".equals(tag)&&name!=null&&name.endsWith("MapsActivity"))){found=true;s.append(tag).append(": ").append(name==null?"(application)":name).append('\n');s.append("  allowUntrustedActivityEmbedding: ").append(parser.getAttributeValue(ns,"allowUntrustedActivityEmbedding")).append('\n');s.append("  knownActivityEmbeddingCerts declared: ").append(parser.getAttributeValue(ns,"knownActivityEmbeddingCerts")!=null).append('\n');}
   }if(!found)s.append("Relevant entries not found\n");
  }catch(Exception e){s.append("Manifest lookup unavailable: ").append(e.getClass().getSimpleName()).append('\n');}
  s.append("Missing flags do not rule out privileged OEM embedding. No coordinates included. Map data © OpenStreetMap contributors. Vector provider: OpenFreeMap / OpenMapTiles.");
  final String report=s.toString();ScrollView scroll=new ScrollView(this);TextView box=text(report,15,TEXT,false);box.setTextIsSelectable(true);box.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(box);
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Map test results").setView(scroll).setNegativeButton("Close",null).setPositiveButton("Copy report",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null){cb.setPrimaryClip(ClipData.newPlainText("TrailOS map test",report));Toast.makeText(MainActivity.this,"Report copied",Toast.LENGTH_SHORT).show();}}}).setNeutralButton("Map attribution",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright")));}catch(Exception e){warn("No browser available.");}}}).show();
 }
 class Control extends View{
  final int type; boolean playing=false; Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  Control(int t){super(MainActivity.this);type=t;setBackground(shape(t==1?AMBER:KEY,t==1?0:EDGE,11));click(this,t==0?"Previous track":t==1?"Play or pause":"Next track",new Runnable(){public void run(){send(type);}});}
  void update(boolean active){if(playing!=active){playing=active;invalidate();}}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,s=dp(13);p.setColor(type==1?BG:TEXT);p.setStyle(Paint.Style.FILL);
   if(type==1&&playing){c.drawRoundRect(x-s*.65f,y-s,x-s*.15f,y+s,dp(1),dp(1),p);c.drawRoundRect(x+s*.15f,y-s,x+s*.65f,y+s,dp(1),dp(1),p);}
   else{float sign=type==0?-1:1;Path path=new Path();path.moveTo(x-sign*s*.65f,y-s);path.lineTo(x+sign*s*.8f,y);path.lineTo(x-sign*s*.65f,y+s);path.close();c.drawPath(path,p);if(type!=1){float bx=x+sign*s*1.03f;c.drawRect(bx-dp(1.5f),y-s,bx+dp(1.5f),y+s,p);}}
  }
 }
 ComponentName listener(){return new ComponentName(this,MediaAccessService.class);}
 void showAccess(){
  resumeUntil=0;boolean granted=false;
  try{NotificationManager nm=getSystemService(NotificationManager.class);granted=nm!=null&&nm.isNotificationListenerAccessGranted(listener());}catch(Exception ignored){}
  String msg="Media access: "+(granted?"Granted":"Not granted")+"\n\nOpen Notification access and select TrailOS / TrailOS v1 media access. Turn on Allow notification access. This is NOT the regular Notifications permission.\n\nIf the switch is grayed out on Android 13, tap the restricted switch to trigger the warning, dismiss it, then open App info and look for ⋮ > Allow restricted settings. Return to Notification access and enable it. Some Hamilton firmware hides this menu.\n\nGrant only if you trust the installed APK. TrailOS uses this broad permission to read media sessions locally; it does not read notification contents or send metadata.";
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Media permission help").setMessage(msg).setNegativeButton("Close",null).setNeutralButton("App info",(d,w)->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){warn("App info unavailable.");}}).setPositiveButton("Notification access",(d,w)->{try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){warn("Notification access settings unavailable.");}}).show();
 }
 String labelFor(String pkg){if(pkg.equals("com.zjinnova.zlink"))return "ZLink / CarPlay";try{return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)));}catch(Exception e){return pkg;}}
 boolean isPlaying(PlaybackState p){return p!=null&&(p.getState()==PlaybackState.STATE_PLAYING||p.getState()==PlaybackState.STATE_BUFFERING||p.getState()==PlaybackState.STATE_CONNECTING);}
 int priority(MediaController c){PlaybackState p=c.getPlaybackState();if(isPlaying(p))return c.getPackageName().equals("com.zjinnova.zlink")?110:100;if(!audioActive&&p!=null&&p.getState()==PlaybackState.STATE_PAUSED)return c.getPackageName().equals("com.zjinnova.zlink")?20:10;return -1;}
 void refresh(){
  updateClock();
  updateNetwork();
  try{AudioManager m=(AudioManager)getSystemService(AUDIO_SERVICE);audioActive=m!=null&&m.isMusicActive();}catch(Exception e){audioActive=false;}
  sessions=Collections.emptyList();selected=null;sessionError="";permission=false;
  try{NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);permission=nm!=null&&nm.isNotificationListenerAccessGranted(listener());if(permission){MediaSessionManager mm=(MediaSessionManager)getSystemService(MEDIA_SESSION_SERVICE);sessions=mm.getActiveSessions(listener());int best=-1;for(MediaController c:sessions){int rank=priority(c);if(rank>best){selected=c;best=rank;}}}}catch(Exception e){sessionError=e.getClass().getSimpleName();selected=null;}
  access.setText(permission?"Media access on":"Media access off");
  if(foreground&&!screenOff){boolean playing=false;for(MediaController c:sessions)try{PlaybackState p=c.getPlaybackState();if("com.spotify.music".equals(c.getPackageName())&&p!=null&&p.getState()==PlaybackState.STATE_PLAYING)playing=true;}catch(Exception ignored){}startupMetrics.spotify(SystemClock.elapsedRealtime(),playing);}
  MediaMetadata md=null;PlaybackState ps=null;
  if(selected!=null){try{md=selected.getMetadata();ps=selected.getPlaybackState();source.setText(labelFor(selected.getPackageName())+" · media session");}catch(Exception ignored){selected=null;}}
  if(selected==null){source.setText(permission?"No matching active session":"Android audio status");}
  String song=null,singer=null;
  if(md!=null){song=md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);if(TextUtils.isEmpty(song))song=md.getString(MediaMetadata.METADATA_KEY_TITLE);singer=md.getString(MediaMetadata.METADATA_KEY_ARTIST);if(TextUtils.isEmpty(singer))singer=md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);if(TextUtils.isEmpty(singer))singer=md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);}
  track.setText(!TextUtils.isEmpty(song)?song:audioActive?"Audio playing":"No active music");
  artist.setText(!TextUtils.isEmpty(singer)?singer:permission?(selected==null?"Start music in your audio app":"Track details unavailable"):"Settings → Media permission help");
  Bitmap bitmap=null;if(md!=null){bitmap=md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);if(bitmap==null)bitmap=md.getBitmap(MediaMetadata.METADATA_KEY_ART);if(bitmap==null)bitmap=md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);}
  if(bitmap!=lastArt){lastArt=bitmap;art.setImageBitmap(bitmap);}art.setVisibility(bitmap==null?View.GONE:View.VISIBLE);artPlaceholder.setVisibility(bitmap==null?View.VISIBLE:View.GONE);
  long len=md==null?0:md.getLong(MediaMetadata.METADATA_KEY_DURATION), pos=ps==null?-1:ps.getPosition();
  if(pos>=0&&ps!=null&&ps.getState()==PlaybackState.STATE_PLAYING&&ps.getLastPositionUpdateTime()>0){pos+=(long)(Math.max(0,SystemClock.elapsedRealtime()-ps.getLastPositionUpdateTime())*ps.getPlaybackSpeed());}
  if(len>0&&pos>=0){long v=Math.max(0,Math.min(len,pos));progress.setProgress((int)(v*1000d/len));elapsed.setText(format(v));duration.setText(format(len));progress.setVisibility(View.VISIBLE);}else{progress.setProgress(0);progress.setVisibility(View.INVISIBLE);elapsed.setText("—");duration.setText("—");}
  center.update(ps!=null?isPlaying(ps):audioActive);updateGps();maybeResumeSpotify();
 }
 String format(long ms){long sec=ms/1000;return (sec/60)+":"+String.format(Locale.ROOT,"%02d",sec%60);}
 void send(int type){
  resumeUntil=0;refresh();int key=type==0?KeyEvent.KEYCODE_MEDIA_PREVIOUS:type==2?KeyEvent.KEYCODE_MEDIA_NEXT:KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
  String command=type==0?"Previous":type==2?"Next":"Play/Pause";
  try{
   if(selected!=null){
    MediaController c=selected;PlaybackState state=c.getPlaybackState();long actions=state==null?0:state.getActions();MediaController.TransportControls t=c.getTransportControls();
    boolean direct=true;
    if(type==0&&(actions&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0)t.skipToPrevious();
    else if(type==2&&(actions&PlaybackState.ACTION_SKIP_TO_NEXT)!=0)t.skipToNext();
    else if(type==1&&isPlaying(state)&&(actions&PlaybackState.ACTION_PAUSE)!=0)t.pause();
    else if(type==1&&!isPlaying(state)&&(actions&PlaybackState.ACTION_PLAY)!=0)t.play();
    else{direct=false;c.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key));c.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP,key));}
    lastCommand=command+" via "+c.getPackageName()+(direct?" transport":" session key");
   }else{
    AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);if(a==null)throw new IllegalStateException();a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key));a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,key));lastCommand=command+" via global Android media key";
   }
   feedback.setText(lastCommand+" (sent; verify response)");
  }catch(Exception e){lastCommand=command+" failed: "+e.getClass().getSimpleName();warn(lastCommand);}
 }
 void showReport(){
  refresh();StringBuilder s=new StringBuilder("TRAILOS MEDIA TEST 1.0.0\n");
  s.append("Notification access: ").append(permission?"Granted":"Not granted").append('\n');
  s.append("Listener connected: ").append(MediaAccessService.connected).append('\n');
  s.append("Android reports audio active: ").append(audioActive).append('\n');
  s.append("Active sessions visible: ").append(sessions.size()).append('\n');
  if(!sessionError.isEmpty())s.append("Session query error: ").append(sessionError).append('\n');
  s.append("Selected package: ").append(selected==null?"None":selected.getPackageName()).append('\n');
  s.append("Last command sent: ").append(lastCommand).append("\n\n");
  for(MediaController c:sessions){try{PlaybackState p=c.getPlaybackState();MediaMetadata md=c.getMetadata();s.append(c.getPackageName()).append('\n').append("State: ").append(p==null?"Unknown":""+p.getState()).append(" | actions: ").append(p==null?"0":Long.toHexString(p.getActions())).append('\n');
   s.append("Title present: ").append(md!=null&&(!TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_TITLE))||!TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)))).append(" | artist present: ").append(md!=null&&(!TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_ARTIST))||!TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)))).append('\n');
   s.append("Artwork present: ").append(md!=null&&(md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)!=null||md.getBitmap(MediaMetadata.METADATA_KEY_ART)!=null||md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)!=null)).append("\n\n");
  }catch(Exception ignored){s.append("Session unavailable\n");}}
  final String report=s.toString();ScrollView scroll=new ScrollView(this);TextView box=text(report,15,TEXT,false);box.setTypeface(Typeface.MONOSPACE);box.setTextIsSelectable(true);box.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(box);
  new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Media test results").setView(scroll).setNegativeButton("Close",null).setPositiveButton("Copy report",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null){cb.setPrimaryClip(ClipData.newPlainText("TrailOS media test",report));Toast.makeText(MainActivity.this,"Report copied",Toast.LENGTH_SHORT).show();}}}).show();
 }
}
