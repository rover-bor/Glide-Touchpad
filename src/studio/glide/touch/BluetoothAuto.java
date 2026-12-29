package studio.glide.touch;

import android.app.KeyguardManager;
import android.bluetooth.*;
import android.content.Intent;
import android.os.Build;
import java.util.*;
import static android.Manifest.permission.BLUETOOTH_CONNECT;

/** Foreground retries only. The receiver's optional RFCOMM link is separate from HID. */
final class BluetoothAuto implements Runnable {
 final Main a;
 boolean paused;
 BluetoothDevice attempt;
 int delay;
 BluetoothAuto(Main owner){a=owner;}
 String key(){return a.receive?"btAutoPad":"btAutoHost";}
 boolean permitted(){
  return a.bt!=null&&(Build.VERSION.SDK_INT<31||a.checkSelfPermission(BLUETOOTH_CONNECT)==0)
      &&(a.receive||a.allowed());
 }
 String selected(){
  String id=a.prefs.getString(key(),"");
  return BluetoothAdapter.checkBluetoothAddress(id)?id:null;
 }
 String name(String id){
  if(!permitted())return "需要附近设备权限";
  return a.name(a.bt.getRemoteDevice(id));
 }
 List<String> devices(){
  List<String> ids=new ArrayList<>();
  for(BluetoothDevice d:a.bt.getBondedDevices())ids.add(d.getAddress());
  String previous=a.prefs.getString(a.receive?"source":"lastDevice","");
  ids.sort(Comparator.comparing((String id)->!id.equals(selected()))
    .thenComparing(id->!id.equals(previous)).thenComparing(this::name,String.CASE_INSENSITIVE_ORDER));
  return ids;
 }
 void choose(String id){
  a.prefs.edit().putString(key(),id==null?"":id).apply();
  a.refreshAuto();
  a.resumeTarget=null;
  if(attempt!=null&&a.hid!=null&&!attempt.getAddress().equals(id))a.hid.disconnect(attempt);
  if(id!=null&&(a.receive?Main.Link.active:a.host!=null&&!a.host.getAddress().equals(id)))
   a.note("已保存，下次连接时生效");
  start();
 }
 void pause(){
  paused=true;attempt=null;a.timer.removeCallbacks(this);
 }
 void start(){
  paused=false;delay=1500;
  schedule(600);
 }
 void schedule(int ms){
  a.timer.removeCallbacks(this);
  if(a.visible&&!paused&&a.mode==Main.BT&&selected()!=null)a.timer.postDelayed(this,ms);
 }
 void failed(BluetoothDevice d){
  if(d.equals(attempt)){attempt=null;schedule(delay);}
  else a.note("连接失败，请检查对方是否支持蓝牙鼠标，或重新配对");
 }
 public void run(){
  String id=selected();
  if(paused||!a.visible||a.mode!=Main.BT||id==null||a.isFinishing()||a.isDestroyed()||!permitted()||!a.bt.isEnabled())return;
  if(!a.dialogs.isEmpty()||a.autoDialog!=null||a.pairing||a.menuRequested||
      a.getSystemService(KeyguardManager.class).isDeviceLocked()){schedule(2000);return;}
  BluetoothDevice device=a.bt.getRemoteDevice(id);
  if(!a.bt.getBondedDevices().contains(device)){
   choose(null);a.note("设备已取消配对，已关闭蓝牙自动连接");return;
  }
  if(a.receive){
   if(!Main.Link.active)a.startForegroundService(new Intent(a,Main.Link.class).putExtra("address",id));
   schedule(7000);
  }else if(a.ready&&!a.boot&&a.host==null&&a.pending==null){
   attempt=device;delay=Math.min(15000,delay*2);a.connect(device);
  }
 }
}
