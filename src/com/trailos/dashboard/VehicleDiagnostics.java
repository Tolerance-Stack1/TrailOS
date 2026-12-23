package com.trailos.dashboard;
import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import java.util.*;

/** Manifest and feature inventory only. No service binding, provider calls, or CAN traffic. */
final class VehicleDiagnostics {
 static final String[] PACKAGES={"com.szchoiceway.canbus2","com.szchoiceway.eventcenter","com.android.atslcarconsole","com.szchoiceway.learn.key","com.szchoiceway.settings","com.android.car","com.android.car.updatable"};
 static String permission(PackageManager pm,String p,String self){
  if(p==null||p.isEmpty())return "none declared";
  String out=p+" ["+(pm.checkPermission(p,self)==PackageManager.PERMISSION_GRANTED?"granted":"not granted");
  try{PermissionInfo pi=pm.getPermissionInfo(p,0);int base=pi.protectionLevel&PermissionInfo.PROTECTION_MASK_BASE;
   out+=", "+(base==PermissionInfo.PROTECTION_SIGNATURE?"signature":base==PermissionInfo.PROTECTION_DANGEROUS?"dangerous":base==PermissionInfo.PROTECTION_NORMAL?"normal":"other");
  }catch(Exception ignored){}
  return out+"]";
 }
 static String report(Context ctx){
  PackageManager pm=ctx.getPackageManager();String self=ctx.getPackageName();
  StringBuilder b=new StringBuilder("TRAILOS VEHICLE INTERFACE TEST 1.0.0\nRead-only public metadata; no live ECU queries.\n");
  b.append("Android API: ").append(Build.VERSION.SDK_INT).append('\n');
  b.append("Automotive feature: ").append(pm.hasSystemFeature("android.hardware.type.automotive")).append('\n');
  String[] libs=pm.getSystemSharedLibraryNames();boolean automotive=false;
  if(libs!=null)for(String lib:libs)if(lib.toLowerCase(Locale.ROOT).contains("android.car")||lib.toLowerCase(Locale.ROOT).contains("automotive")){b.append("Car library: ").append(lib).append('\n');automotive=true;}
  if(!automotive)b.append("Car library: none advertised\n");
  int count=0, candidates=0;
  for(String pkg:PACKAGES){
   b.append("\n").append(pkg).append('\n');
   try{
    PackageInfo pi=pm.getPackageInfo(pkg,PackageManager.GET_SERVICES|PackageManager.GET_PROVIDERS|PackageManager.GET_RECEIVERS|PackageManager.GET_ACTIVITIES|PackageManager.GET_PERMISSIONS);
    count++;b.append("Version: ").append(pi.versionName).append(" | system: ").append((pi.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)!=0).append('\n');
    b.append("App enabled: ").append(pi.applicationInfo.enabled).append('\n');
    if(pi.services!=null)for(ServiceInfo s:pi.services){
     b.append("Service: ").append(s.name).append(" | exported: ").append(s.exported).append(" | enabled: ").append(s.enabled).append(" | ").append(permission(pm,s.permission,self)).append('\n');
     if(s.exported&&s.enabled&&pi.applicationInfo.enabled&&(s.permission==null||pm.checkPermission(s.permission,self)==PackageManager.PERMISSION_GRANTED))candidates++;
    }
    if(pi.providers!=null)for(ProviderInfo p:pi.providers){
     b.append("Provider: ").append(p.name).append(" | authority: ").append(p.authority).append(" | exported: ").append(p.exported).append(" | enabled: ").append(p.enabled).append("\n  Read: ").append(permission(pm,p.readPermission,self)).append(" | path restrictions: ").append(p.pathPermissions!=null&&p.pathPermissions.length>0).append('\n');
     if(p.exported&&p.enabled&&pi.applicationInfo.enabled&&(p.readPermission==null||pm.checkPermission(p.readPermission,self)==PackageManager.PERMISSION_GRANTED))candidates++;
    }
    if(pi.receivers!=null)for(ActivityInfo a:pi.receivers)if(a.exported)b.append("Exported receiver: ").append(a.name).append(" | ").append(permission(pm,a.permission,self)).append('\n');
    if(pi.permissions!=null)for(PermissionInfo p:pi.permissions)b.append("Declared permission: ").append(permission(pm,p.name,self)).append('\n');
    if(pi.activities!=null)for(ActivityInfo a:pi.activities)if(a.exported)b.append("Exported activity: ").append(a.name).append('\n');
   }catch(PackageManager.NameNotFoundException e){b.append("Not installed or not visible\n");}catch(Exception e){b.append("Metadata unavailable: ").append(e.getClass().getSimpleName()).append('\n');}
  }
  b.append("\nPackages found: ").append(count).append("\nPotential accessible service/provider declarations: ").append(candidates).append("\nActual vehicle signals read: 0 (not attempted).\n");
  return b.append("Declarations do not establish a readable telemetry protocol. No service binding, provider query, receiver invocation, raw CAN access, permission changes, or ECU commands. No VIN or coordinates collected.").toString();
 }
}
