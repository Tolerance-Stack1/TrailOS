package com.trailos.dashboard;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.content.res.XmlResourceParser;
import android.os.Build;
import org.xmlpull.v1.XmlPullParser;
import java.util.*;

final class WazeDiagnostics {
 static final String PKG="com.waze", NS="http://schemas.android.com/apk/res/android";
 static String val(XmlResourceParser p,String name){String s=p.getAttributeValue(NS,name);return s==null?"not declared":s;}
 static String qualify(String name){if(name==null)return "";if(name.startsWith("."))return PKG+name;if(name.indexOf('.')<0)return PKG+"."+name;return name;}
 static String report(Activity ctx){
  PackageManager pm=ctx.getPackageManager();StringBuilder b=new StringBuilder("TRAILOS WAZE TEST 1.0.0\n");
  b.append("Android API: ").append(Build.VERSION.SDK_INT).append('\n');
  b.append("System PiP: ").append(pm.hasSystemFeature("android.software.picture_in_picture")).append('\n');
  b.append("System freeform: ").append(pm.hasSystemFeature("android.software.freeform_window_management")).append('\n');
  b.append("Currently multi-window: ").append(ctx.isInMultiWindowMode()).append('\n');
  ResolveInfo home=pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
  b.append("Resolved Home: ").append(home==null?"none":home.activityInfo.packageName).append('\n');
  String[] libs=pm.getSystemSharedLibraryNames();if(libs!=null)for(String l:libs)if(l.toLowerCase(Locale.ROOT).contains("window"))b.append("Window library: ").append(l).append('\n');
  try{
   PackageInfo pi=pm.getPackageInfo(PKG,0);b.append("Waze installed: true\nVersion: ").append(pi.versionName).append('\n');
   Intent li=pm.getLaunchIntentForPackage(PKG);b.append("Default launch: ").append(li==null?"unavailable":li.getComponent()).append('\n');
   List<ResolveInfo> activities=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(PKG),0);
   Set<String> names=new HashSet<>();if(li!=null&&li.getComponent()!=null)names.add(li.getComponent().getClassName());
   for(ResolveInfo r:activities){ActivityInfo a=r.activityInfo;names.add(a.name);if(a.targetActivity!=null)names.add(qualify(a.targetActivity));b.append("Launcher: ").append(a.name).append(" | exported: ").append(a.exported).append('\n');}
   b.append("\nPublic manifest declarations:\n");
   try(XmlResourceParser p=pm.getResourcesForApplication(PKG).getAssets().openXmlResourceParser("AndroidManifest.xml")){
    int count=0;
    while(p.next()!=XmlPullParser.END_DOCUMENT){
     if(p.getEventType()!=XmlPullParser.START_TAG)continue;
     String t=p.getName(), name=qualify(p.getAttributeValue(NS,"name"));
     if("application".equals(t)||(("activity".equals(t)||"activity-alias".equals(t))&&names.contains(name))){
      b.append(t).append(" ").append(name).append('\n');
      b.append("  resizeableActivity: ").append(val(p,"resizeableActivity")).append('\n');
      b.append("  supportsPictureInPicture: ").append(val(p,"supportsPictureInPicture")).append('\n');
      b.append("  allowUntrustedActivityEmbedding: ").append(val(p,"allowUntrustedActivityEmbedding")).append('\n');
      b.append("  knownActivityEmbeddingCerts declared: ").append(p.getAttributeValue(NS,"knownActivityEmbeddingCerts")!=null).append('\n');count++;
     }
    }
    if(count==0)b.append("No matching entries read.\n");
   }catch(Exception e){b.append("Manifest read unavailable: ").append(e.getClass().getSimpleName()).append('\n');}
  }catch(PackageManager.NameNotFoundException e){b.append("Waze installed: false or not visible\nInstall Waze from Play Store, then repeat.\n");}
  catch(Exception e){b.append("Package check unavailable: ").append(e.getClass().getSimpleName()).append('\n');}
  b.append("\nThese are declarations, not proof of actual split-screen, PiP or OEM embedding. Test only while parked. No private app data, routes, coordinates or credentials collected.");
  return b.toString();
 }
}
