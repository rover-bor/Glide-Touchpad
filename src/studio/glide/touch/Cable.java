package studio.glide.touch;

import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** AOA 2.0 HID. No change of USB function or accessory mode is necessary. */
final class Cable {
 final Main a;
 final UsbManager usb;
 final String permission;
 static final int ID=0x174;
 volatile boolean closed,connected;
 boolean registered;
 final Frames frames=new Frames();
 UsbDevice target;
 Cable(Main main){
  a=main;usb=a.getSystemService(UsbManager.class);
  permission=a.getPackageName()+".USB."+UUID.randomUUID();
 }
 final BroadcastReceiver events=new BroadcastReceiver(){
  public void onReceive(Context c,Intent i){
   if(closed||target==null)return;
   UsbDevice d=i.getParcelableExtra(UsbManager.EXTRA_DEVICE);
   if(!target.equals(d))return;
   if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(i.getAction())){end("数据线已拔出");return;}
   if(permission.equals(i.getAction())){
    if(usb.hasPermission(target))begin();else end("USB 授权未通过，请重新连接");
   }
  }
 };
 void start(){
  if(usb==null){end("设备不支持 USB 主机模式");return;}
  ArrayList<UsbDevice> list=new ArrayList<>(usb.getDeviceList().values());
  if(list.isEmpty()){
   end("未发现设备，请检查数据线与 OTG 方向");
   new AlertDialog.Builder(a).setTitle("让触控板设备作为 USB 主机")
   .setMessage("用可传数据的 USB 线直接连接两台安卓设备。请在触控板这端开启 OTG，并选择由本设备控制 USB。也可把 OTG 转接头插在触控板这端。接收端需解锁，必要时选择文件传输。无需开启 USB 调试。")
   .setPositiveButton("知道了",null).show();return;
  }
  String[] names=new String[list.size()];
  for(int i=0;i<list.size();i++){
   UsbDevice d=list.get(i);String n=null;
   try{n=d.getProductName();}catch(Exception ignored){}
   names[i]=(n==null?"USB 设备":n)+"  ·  "+String.format(Locale.US,"%04X:%04X",d.getVendorId(),d.getProductId());
  }
  new AlertDialog.Builder(a).setTitle("选择要控制的安卓设备").setItems(names,(dlg,i)->{
   if(closed)return;
   target=list.get(i);
   try{
    IntentFilter f=new IntentFilter(permission);f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
    if(Build.VERSION.SDK_INT>=33)a.registerReceiver(events,f,Context.RECEIVER_NOT_EXPORTED);else a.registerReceiver(events,f);
    registered=true;
    if(usb.hasPermission(target))begin();
    else{
     Intent result=new Intent(permission).setPackage(a.getPackageName()).putExtra(UsbManager.EXTRA_DEVICE,target);
     usb.requestPermission(target,PendingIntent.getBroadcast(a,0,result,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT));
    }
   }catch(Exception ex){end("无法请求 USB 授权，请检查 OTG 设置");}
  }).setOnCancelListener(d->end("已取消选择")).show();
 }
 void begin(){
  a.transportState("正在检查 USB 鼠标支持…");
  new Thread(()->{
   UsbDeviceConnection c=null;
   boolean hid=false;
   String error="USB 打开失败，请重新插线并授权";
   try{
    if(closed)return;
    c=usb.openDevice(target);
    if(c==null)throw new IOException();
    byte[] version=new byte[2];
    error="接收端没有响应 AOA 2.0，请检查 USB 方向";
    if(c.controlTransfer(0xc0,51,0,0,version,2,1000)!=2||((version[0]&255)+256*(version[1]&255))<2)throw new IOException();
    if(closed)return;
    byte[] desc=Frames.descriptor();
    error="接收端未接受 USB 鼠标注册";
    send(c,54,desc.length,null);hid=true;
    send(c,56,0,desc);
    Thread.sleep(120);
    send(c,57,0,new byte[4]);
    if(closed)return;
    connected=true;
    a.timer.post(()->{if(!closed)a.transportState("USB 鼠标已连接");});
    error="USB 传输中断，请检查数据线";
    while(!closed){
     Integer v=frames.data.poll(150,TimeUnit.MILLISECONDS);
     if(v!=null&&!closed)send(c,57,0,Frames.bytes(v));
    }
   }catch(Exception e){if(!closed)end(error);}
   finally{
    connected=false;
    if(c!=null){
     if(hid){
      try{send(c,57,0,new byte[4]);}catch(Exception ignored){}
      try{send(c,55,0,null);}catch(Exception ignored){}
     }
     c.close();
    }
   }
  },"Glide USB").start();
 }
 void send(UsbDeviceConnection c,int request,int index,byte[] data)throws IOException{
  int size=data==null?0:data.length;
  if(c.controlTransfer(0x40,request,ID,index,data,size,500)!=size)throw new IOException();
 }
 void end(String message){a.timer.post(()->{if(!closed&&a.cable==this)a.endTransport(message);});}
 void close(){
  closed=true;connected=false;
  if(registered){a.unregisterReceiver(events);registered=false;}
 }
}
