package com.trailos.dashboard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Foreground, parked-only diagnostic. No pairing, ECU commands or connection attempts. */
public final class BluetoothTestActivity extends Activity {
 private static final int BG=0xff0b1012, KEY=0xff222e32, TEXT=0xfff4f2eb, MUTED=0xffb0bcb9;
 private final Handler main = new Handler(Looper.getMainLooper());
 private BluetoothAdapter adapter;
 private BluetoothLeScanner scanner;
 private ScanCallback bleCallback;
 private BroadcastReceiver classicReceiver;
 private boolean classicStarted=false, receiverActive=false, visible=false;
 private boolean bleRunning=false, classicRunning=false;
 private String bleResult="Not run", classicResult="Not run";
 private final Set<BluetoothDevice> bleSeen=new HashSet<>(), classicSeen=new HashSet<>();
 private int bleNamed=0, bleConnectable=0, pairedCount=-1, pairedSpp=0, pairedUuidKnown=0;
 private boolean bleUartAdvertised=false;
 private TextView report;
 private Button bleButton, classicButton, permissionButton, stopButton;
 private static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
 private static final UUID CX_UART=UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb");
 private final Runnable bleTimeout=()->endBle("Completed 12-second scan");
 private final Runnable classicTimeout=()->endClassic("Completed 18-second scan");
 private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);return v;}
 private Button button(LinearLayout parent,String name,Runnable action){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(TEXT);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(KEY));b.setOnClickListener(v->action.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(4),dp(4),dp(4),dp(4));parent.addView(b,p);return b;}
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setPadding(dp(16),dp(10),dp(16),dp(8));
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
  TextView title=label("Bluetooth / OBD-II test",24,TEXT,true);top.addView(title,new LinearLayout.LayoutParams(0,-2,2));
  button(top,"Copy report",()->copy());button(top,"Done",()->finish());root.addView(top);
  TextView note=label("Parked only · Scans stop when you leave. No pairing, connection attempts or ECU communication.",14,MUTED,false);root.addView(note);
  LinearLayout actions=row();root.addView(actions);permissionButton=button(actions,"Allow Bluetooth",()->requestAccess());button(actions,"System Bluetooth",()->openSystemBluetooth());button(actions,"Refresh",()->refresh());
  LinearLayout tests=row();root.addView(tests);bleButton=button(tests,"Scan BLE (12s)",()->startBle());classicButton=button(tests,"Scan Classic (18s)",()->startClassic());stopButton=button(tests,"Stop scans",()->stopAll("Stopped by user"));
  ScrollView scroll=new ScrollView(this);report=label("",16,TEXT,false);report.setTypeface(Typeface.MONOSPACE);report.setPadding(dp(12),dp(8),dp(12),dp(8));scroll.addView(report);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  setContentView(root);refresh();
 }
 @Override protected void onResume(){super.onResume();visible=true;refresh();}
 @Override protected void onPause(){visible=false;stopAll("Stopped when leaving screen");super.onPause();}
 @Override protected void onDestroy(){stopAll("Stopped");super.onDestroy();}
 private boolean has(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
 private boolean connectAllowed(){return Build.VERSION.SDK_INT<31||has(Manifest.permission.BLUETOOTH_CONNECT);}
 private boolean scanAllowed(){return Build.VERSION.SDK_INT>=31?has(Manifest.permission.BLUETOOTH_SCAN):has(Manifest.permission.ACCESS_FINE_LOCATION);}
 private void requestAccess(){
  if(Build.VERSION.SDK_INT>=31){ArrayList<String> p=new ArrayList<>();if(!has(Manifest.permission.BLUETOOTH_SCAN))p.add(Manifest.permission.BLUETOOTH_SCAN);if(!has(Manifest.permission.BLUETOOTH_CONNECT))p.add(Manifest.permission.BLUETOOTH_CONNECT);if(!p.isEmpty())requestPermissions(p.toArray(new String[0]),64);}
  else if(!scanAllowed())requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION},64);
  refresh();
 }
 @Override public void onRequestPermissionsResult(int req,String[] p,int[] results){super.onRequestPermissionsResult(req,p,results);refresh();}
 private void openSystemBluetooth(){stopAll("Stopped before system settings");try{startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}catch(Exception e){Toast.makeText(this,"System Bluetooth settings unavailable",Toast.LENGTH_LONG).show();}}
 private void obtainAdapter(){try{BluetoothManager manager=getSystemService(BluetoothManager.class);adapter=manager==null?null:manager.getAdapter();}catch(Exception e){adapter=null;}}
 private boolean ready(){return visible&&adapter!=null&&connectAllowed()&&scanAllowed()&&enabled();}
 private boolean enabled(){try{return adapter!=null&&adapter.isEnabled();}catch(Exception e){return false;}}
 private void updatePaired(){pairedCount=-1;pairedSpp=0;pairedUuidKnown=0;if(adapter==null||!connectAllowed())return;try{Set<BluetoothDevice> ds=adapter.getBondedDevices();if(ds==null)return;pairedCount=ds.size();for(BluetoothDevice d:ds){ParcelUuid[] us=d.getUuids();if(us==null||us.length==0)continue;pairedUuidKnown++;for(ParcelUuid u:us)if(SPP.equals(u.getUuid())){pairedSpp++;break;}}}catch(Exception e){pairedCount=-1;}}
 private void refresh(){if(!bleRunning&&!classicRunning){obtainAdapter();updatePaired();}render();}
 private String yn(boolean b){return b?"YES":"NO";}
 private String makeReport(){
  PackageManager pm=getPackageManager();
  StringBuilder b=new StringBuilder("TRAILOS BLUETOOTH TEST 1.0.0\n");
  b.append("Android API: ").append(Build.VERSION.SDK_INT).append('\n');
  b.append("Classic hardware feature: ").append(yn(pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))).append('\n');
  b.append("BLE hardware feature: ").append(yn(pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE))).append('\n');
  b.append("Android Bluetooth adapter exposed: ").append(yn(adapter!=null)).append('\n');
  b.append("Bluetooth enabled: ").append(connectAllowed()?yn(enabled()):"Unknown (permission required)").append('\n');
  b.append("Connect access: ").append(yn(connectAllowed())).append(" | Scan access: ").append(yn(scanAllowed())).append('\n');
  boolean scannerExposed=false;try{scannerExposed=adapter!=null&&enabled()&&adapter.getBluetoothLeScanner()!=null;}catch(Exception ignored){}
  b.append("BLE scanner exposed: ").append(yn(scannerExposed)).append('\n');
  b.append("Paired devices visible: ").append(pairedCount<0?"Unavailable":String.valueOf(pairedCount)).append('\n');
  b.append("Paired devices with cached service UUIDs: ").append(pairedUuidKnown).append(" | SPP UUID (1101): ").append(pairedSpp).append('\n');
  b.append("\nBLE scan: ").append(bleResult).append('\n');
  b.append("Unique BLE devices: ").append(bleSeen.size()).append(" | Connectable: ").append(bleConnectable).append(" | Named: ").append(bleNamed).append('\n');
  b.append("CX-style UART service FFF0 advertised: ").append(yn(bleUartAdvertised)).append('\n');
  b.append("Classic scan: ").append(classicResult).append('\n');
  b.append("Unique Classic discoveries: ").append(classicSeen.size()).append('\n');
  b.append("\nAssessment: ");
  if(adapter==null)b.append("Standard Android Bluetooth adapter not available. OEM Bluetooth may be separate.");
  else if(!connectAllowed()||!scanAllowed())b.append("Grant required permissions before evaluating.");
  else if(!enabled())b.append("Enable Bluetooth in system settings and refresh.");
  else if(!bleSeen.isEmpty()&&!classicSeen.isEmpty())b.append("Both discovery paths produced results. Either transport may be viable.");
  else if(!bleSeen.isEmpty())b.append("BLE discovery confirmed. CX is a candidate; GATT connection not yet verified.");
  else if(!classicSeen.isEmpty()||pairedSpp>0)b.append("Classic discovery/service evidence present. LX is a candidate; RFCOMM connection not yet verified.");
  else b.append("No positive peripheral discovery yet. Empty scans can mean no nearby discoverable device; not proof of incompatibility.");
  b.append("\nNo GATT/RFCOMM connections attempted. No vehicle data read. Counts only; no names, addresses or raw scan records in copied report.");
  return b.toString();
 }
 private void render(){if(report==null)return;report.setText(makeReport());boolean busy=bleRunning||classicRunning;permissionButton.setEnabled(!busy&&(!connectAllowed()||!scanAllowed()));bleButton.setEnabled(!busy&&adapter!=null);classicButton.setEnabled(!busy&&adapter!=null);stopButton.setEnabled(busy);}
 private void copy(){ClipboardManager cb=getSystemService(ClipboardManager.class);if(cb!=null){cb.setPrimaryClip(ClipData.newPlainText("TrailOS Bluetooth test",makeReport()));Toast.makeText(this,"Report copied",Toast.LENGTH_SHORT).show();}}
 private void startBle(){
  if(bleRunning||classicRunning)return;refresh();
  if(!ready()){bleResult="Not started: adapter, Bluetooth state or permissions unavailable";render();return;}
  bleSeen.clear();bleNamed=0;bleConnectable=0;bleUartAdvertised=false;
  try{
   scanner=adapter.getBluetoothLeScanner();if(scanner==null){bleResult="Not started: no exposed BLE scanner";render();return;}
   final Set<BluetoothDevice> named=new HashSet<>(), connectable=new HashSet<>();
   bleCallback=new ScanCallback(){
    @Override public void onScanResult(int type,ScanResult r){main.post(()->accept(r));}
    @Override public void onBatchScanResults(List<ScanResult> rs){main.post(()->{for(ScanResult r:rs)accept(r);});}
    private void accept(ScanResult r){if(!visible||!bleRunning||bleCallback!=this||r==null||r.getDevice()==null)return;BluetoothDevice d=r.getDevice();if(bleSeen.size()<256||bleSeen.contains(d)){bleSeen.add(d);if(r.isConnectable())connectable.add(d);ScanRecord sr=r.getScanRecord();if(sr!=null){if(sr.getDeviceName()!=null)named.add(d);List<ParcelUuid> ids=sr.getServiceUuids();if(ids!=null)for(ParcelUuid u:ids)if(CX_UART.equals(u.getUuid()))bleUartAdvertised=true;}bleNamed=named.size();bleConnectable=connectable.size();render();}}
    @Override public void onScanFailed(int code){main.post(()->{if(bleCallback==this)endBle("BLE callback error: "+code);});}
   };
   bleRunning=true;bleResult="Scanning (12 seconds)";
   scanner.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),bleCallback);
   main.postDelayed(bleTimeout,12000);render();
  }catch(Exception e){endBle("BLE start failed: "+e.getClass().getSimpleName());}
 }
 private void endBle(String reason){main.removeCallbacks(bleTimeout);ScanCallback cb=bleCallback;BluetoothLeScanner sc=scanner;bleCallback=null;scanner=null;boolean was=bleRunning;bleRunning=false;try{if(sc!=null&&cb!=null)sc.stopScan(cb);}catch(Exception e){reason+="; stop: "+e.getClass().getSimpleName();}if(was||reason.contains("failed"))bleResult=reason;render();}
 private void startClassic(){
  if(bleRunning||classicRunning)return;refresh();
  if(!ready()){classicResult="Not started: adapter, Bluetooth state or permissions unavailable";render();return;}
  classicSeen.clear();
  try{
   if(adapter.isDiscovering()){classicResult="Not started: another discovery is in progress";render();return;}
   classicReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
    if(!visible||!classicRunning||classicReceiver!=this)return;
    String action=i.getAction();if(BluetoothDevice.ACTION_FOUND.equals(action)){BluetoothDevice d=Build.VERSION.SDK_INT>=33?i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE,BluetoothDevice.class):i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d!=null&&classicSeen.size()<256)classicSeen.add(d);render();}
    else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action))endClassic("Android reported discovery finished");
   }};
   IntentFilter f=new IntentFilter(BluetoothDevice.ACTION_FOUND);f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
   if(Build.VERSION.SDK_INT>=33)registerReceiver(classicReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(classicReceiver,f);
   receiverActive=true;classicRunning=true;classicResult="Scanning (up to 18 seconds)";
   classicStarted=adapter.startDiscovery();
   if(!classicStarted){endClassic("Android rejected startDiscovery()");return;}
   main.postDelayed(classicTimeout,18000);render();
  }catch(Exception e){endClassic("Classic start failed: "+e.getClass().getSimpleName());}
 }
 private void endClassic(String reason){main.removeCallbacks(classicTimeout);boolean was=classicRunning;classicRunning=false;
  if(receiverActive){try{unregisterReceiver(classicReceiver);}catch(Exception ignored){}receiverActive=false;}classicReceiver=null;
  try{if(classicStarted&&adapter!=null&&adapter.isDiscovering())adapter.cancelDiscovery();}catch(Exception e){reason+="; stop: "+e.getClass().getSimpleName();}classicStarted=false;
  if(was||reason.contains("failed"))classicResult=reason;render();}
 private void stopAll(String reason){if(bleRunning)endBle(reason);if(classicRunning||receiverActive)endClassic(reason);render();}
}
