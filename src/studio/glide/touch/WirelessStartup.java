package studio.glide.touch;

import android.app.KeyguardManager;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.provider.Settings;

/** An explicitly opted-in receiver may request wireless debugging on a local
 * foreground launch. No boot receiver, remote RPC, general settings editor or
 * background retries. Android still decides whether to trust the network. */
final class WirelessStartup {
 private static final String PERMISSION="android.permission.WRITE_SECURE_SETTINGS";
 private static final String OPT_IN="recoverLocalPad",LAST_BOOT="localPadBoot";
 private static final String WIFI_ADB="adb_wifi_enabled";
 private final Main a;
 private boolean pending;
 WirelessStartup(Main a){this.a=a;}

 boolean enabled(){return a.prefs.getBoolean(OPT_IN,false);}
 boolean granted(){return a.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED;}
 int wireless(){return read(WIFI_ADB);}
 int read(String key){
  try{return Settings.Global.getInt(a.getContentResolver(),key,-1);}
  catch(RuntimeException e){return -1;}
 }
 boolean hasWifi(){
  ConnectivityManager manager=a.getSystemService(ConnectivityManager.class);
  if(manager!=null)try{
   for(Network net:manager.getAllNetworks()){
    NetworkCapabilities caps=manager.getNetworkCapabilities(net);
    if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&
       caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))return true;
   }
  }catch(RuntimeException ignored){}
  return false;
 }

 void arm(){
  pending=enabled()&&a.localMac.receiver()&&a.localMac.enabled()&&a.localMac.paired()&&!a.active();
 }
 void cancel(){pending=false;}
 void focused(){
  if(!pending||!a.hasWindowFocus())return;
  pending=false;
  if(!a.visible||a.isFinishing()||a.isDestroyed()||a.active())return;
  int boot=read(Settings.Global.BOOT_COUNT);
  int last=a.prefs.getInt(LAST_BOOT,-1);
  if(boot>=0&&boot==last)return;
  BootRecovery.Step step=BootRecovery.decide(enabled(),a.localMac.receiver(),a.localMac.enabled(),
   a.localMac.paired(),a.visible&&a.hasWindowFocus(),!a.getSystemService(KeyguardManager.class).isDeviceLocked(),
   granted(),boot,last,read(WIFI_ADB),hasWifi());
  switch(step){
   case WAIT_FOR_WIFI:a.note("请先连接可信 Wi-Fi，再打开 Glide");return;
   case NEED_PERMISSION:a.note("无线调试自动开启权限已失效");return;
   case UNSUPPORTED:a.note("无法确认系统调试状态，请手动开启无线调试");return;
   case ALREADY_ON:a.prefs.edit().putInt(LAST_BOOT,boot).apply();return;
   case REQUEST:break;
   default:return;
  }
  // Consume the attempt before the write. A denied prompt or a later manual
  // shutdown must not cause re-enabling on the next foreground transition.
  if(!a.prefs.edit().putInt(LAST_BOOT,boot).commit())return;
  try{
   if(Settings.Global.putInt(a.getContentResolver(),WIFI_ADB,1)){
    a.note("已请求开启无线调试，请留意系统的网络确认");
    android.util.Log.i("GlideStartup","Wireless debugging requested on local open");
    return;
   }
  }catch(RuntimeException ignored){}
  a.note("系统拒绝开启无线调试，请前往开发者选项");
 }
 void configure(){
  boolean on=enabled();
  GlideDialog ui=new GlideDialog(a,"重启后开启无线调试");
  ui.message("每次平板重启后，首次打开已启用 Mac 远控的 Wi-Fi 接收端时尝试一次。请先连接可信 Wi-Fi。系统仍可能要求确认网络。"+
   "\n\n无线调试会允许已授权的调试设备接入，使用完可在系统中关闭。Glide 不会更改 USB 调试或授权期限。");
  ui.negative("返回",null);
  if(on){
   ui.message("\n关闭此选项只会停止下次自动开启。");
   ui.positive("关闭此选项",(d,i)->{
    cancel();a.prefs.edit().remove(OPT_IN).remove(LAST_BOOT).apply();a.note("已关闭自动开启");
   });
  }else if(!granted()){
   ui.message("\n尚未获得「修改安全系统设置」权限。向导支持手机辅助授权和本机授权，也可继续手动开启。");
   ui.positive("查看设置向导",(d,i)->a.timer.post(()->a.guide.open(SetupGuide.RECOVERY)));
  }else{
   ui.message("\nGlide 已获修改安全系统设置的权限，此选项只控制无线调试。");
   ui.positive("下次重启生效",(d,i)->{
    if(!a.localMac.receiver()||!a.localMac.paired()||!granted())return;
    if(a.linked()){a.note("请先停止直连，再在平板上开启此选项");return;}
    int boot=read(Settings.Global.BOOT_COUNT);
    if(boot<0){a.note("系统不支持读取重启次数");return;}
    a.prefs.edit().putInt(LAST_BOOT,boot).putBoolean(OPT_IN,true).apply();
    a.note("已开启，下次重启后打开 Glide 生效");
   });
  }
  ui.open();
 }
}
