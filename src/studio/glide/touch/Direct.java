package studio.glide.touch;

import android.app.*;
import android.content.*;
import android.net.wifi.*;
import android.net.wifi.p2p.*;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.SSLSocket;

final class Direct {
 final Main a;
 final boolean receiver;
 final WifiP2pManager manager;
 final Handler main=new Handler(Looper.getMainLooper());
 final Frames frames=new Frames();
 final CountDownLatch confirmation=new CountDownLatch(1);
 volatile boolean approved,connected,closed;
 volatile Socket tcp;
 volatile ServerSocket listener;
 volatile AlertDialog confirm;
 WifiP2pManager.Channel channel;
 boolean ownsGroup,negotiating,discovery,registered,transportStarted,chosen,preview;
 int tries;
 String selected;
 AlertDialog chooser;
 WifiManager.WifiLock lock;
 final List<WifiP2pDevice> peers=new ArrayList<>();
 ArrayAdapter<String> names;
 CursorService service;
 Direct(Main activity){
  a=activity;receiver=a.receive;manager=a.getSystemService(WifiP2pManager.class);
 }
 final BroadcastReceiver off=new BroadcastReceiver(){
  public void onReceive(Context c,Intent i){
   if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))end("锁屏后已停止直连");
  }
 };
 void start(){
  if(manager==null){end("此设备没有 Wi-Fi Direct");return;}
  if(Build.VERSION.SDK_INT>=33)a.registerReceiver(off,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);
  else a.registerReceiver(off,new IntentFilter(Intent.ACTION_SCREEN_OFF));
  registered=true;
  try{
   channel=manager.initialize(a.getApplicationContext(),Looper.getMainLooper(),()->end("Wi-Fi Direct 服务已断开"));
   if(channel==null){end("Wi-Fi Direct 初始化失败");return;}
   manager.requestGroupInfo(channel,g->{
    if(closed)return;
    if(g!=null){end("已有 Wi-Fi 直连组，请先在系统中结束其他直连");return;}
    if(receiver)host();else search();
   });
   main.postDelayed(()->{if(!connected&&!closed)end("配对超时，请先打开接收端再重试");},150000);
  }catch(RuntimeException e){end("无法使用 Wi-Fi Direct，请检查附近设备权限");}
 }
 WifiP2pManager.ActionListener result(Runnable ok,String message){
  return new WifiP2pManager.ActionListener(){
   public void onSuccess(){if(!closed)ok.run();}
   public void onFailure(int why){end(message+(why==2?"，系统正忙，请稍后重试":" ("+why+")"));}
  };
 }
 void host(){
  a.transportState("正在创建 Wi-Fi Direct 组…");
  manager.createGroup(channel,result(()->{ownsGroup=true;poll();},"无法创建直连组"));
 }
 void search(){
  a.transportState("正在查找 Wi-Fi Direct 接收端");
  names=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1);
  chooser=new AlertDialog.Builder(a).setTitle("寻找接收端…")
    .setAdapter(names,(dlg,i)->{if(!closed&&i<peers.size())join(peers.get(i));})
    .setNegativeButton("取消",(dlg,i)->end("已取消搜索")).setOnCancelListener(d->end("已取消搜索")).show();
  scan();
 }
 void scan(){
  if(closed||chosen)return;
  manager.discoverPeers(channel,result(()->{discovery=true;list();},"搜索失败，请检查定位开关与 Wi-Fi"));
 }
 void list(){
  if(closed||chosen)return;
  manager.requestPeers(channel,found->{
   if(closed||chosen)return;
   peers.clear();peers.addAll(found.getDeviceList());
   peers.sort(Comparator.comparing(d->!d.isGroupOwner()));
   names.clear();
   for(WifiP2pDevice p:peers)names.add((p.deviceName==null||p.deviceName.isEmpty()?p.deviceAddress:p.deviceName)+(p.isGroupOwner()?"  ·  可加入":""));
   chooser.setTitle(peers.isEmpty()?"正在搜索，请在另一端开始接收":"选择接收端");
   main.postDelayed(++tries%12==0?this::scan:this::list,1250);
  });
 }
 void join(WifiP2pDevice d){
  chosen=true;selected=d.deviceAddress;
  WifiP2pConfig cfg=new WifiP2pConfig();cfg.deviceAddress=selected;
  cfg.groupOwnerIntent=0;cfg.wps.setup=WpsInfo.PBC;
  a.transportState("请在接收端确认系统连接请求");
  negotiating=true;
  manager.connect(channel,cfg,result(this::poll,"未能加入直连组"));
 }
 void poll(){
  if(closed||transportStarted)return;
  manager.requestConnectionInfo(channel,info->{
   if(closed||transportStarted)return;
   if(info==null||!info.groupFormed||info.groupOwnerAddress==null){
    main.postDelayed(this::poll,450);return;
   }
   ownsGroup=true;negotiating=false;
   if(info.isGroupOwner!=receiver){end("连接方向有误，请先在接收端创建直连组");return;}
   manager.requestGroupInfo(channel,g->{
    if(closed||transportStarted)return;
    if(g==null){main.postDelayed(this::poll,450);return;}
    if(!receiver&&g.getOwner()!=null&&!selected.equalsIgnoreCase(g.getOwner().deviceAddress)){
     end("连接的设备与选择不符");return;
    }
    transportStarted=true;
    a.transportState(receiver?"等待触控板加入，请接受系统连接请求":"正在建立加密连接…");
    new Thread(()->run(info.groupOwnerAddress,g.getInterface()),"Glide Direct").start();
   });
  });
 }
 void displayCode(String code){
  main.post(()->{if(!closed){
   a.transportState("请核对 "+code);
   confirm=new AlertDialog.Builder(a).setTitle("在接收端核对配对码").setMessage(code+"\n\n只在两端显示相同配对码时，才在接收端允许连接。")
     .setNegativeButton("取消",(dlg,i)->end("已取消")).setCancelable(false).show();
  }});
 }
 boolean approve(String code)throws InterruptedException{
  main.post(()->{
   if(closed||!a.visible){end("请在前台确认设备");return;}
   preview=CursorService.running==null;
   confirm=new AlertDialog.Builder(a).setTitle("配对码是否一致？").setMessage(code+"\n\n"+
     (preview?"手势服务未开启。本次仅在 Glide 内预览指针，不执行操作。":"确认后，另一端可以在本机执行点击、拖拽、滚动和返回。要结束控制，请返回 Glide 点「停止 Wi-Fi Direct」或锁屏。"))
     .setPositiveButton(preview?"一致，预览":"一致，允许控制",(dlg,i)->{approved=true;confirmation.countDown();})
     .setNegativeButton("拒绝",(dlg,i)->end("已拒绝连接")).setCancelable(false).show();
  });
  return confirmation.await(60,TimeUnit.SECONDS)&&approved&&!closed;
 }
 void run(InetAddress owner,String iface){
  try{
   if(receiver){
    try(ServerSocket server=new ServerSocket()){
     listener=server;
     server.setReuseAddress(true);server.bind(new InetSocketAddress(owner,39736),1);
     server.setSoTimeout(145000);
     if(closed)return;
     tcp=server.accept();
    }
   }else{
    for(int i=0;i<15&&!closed;i++){
     Socket s=new Socket();tcp=s;
     try{
      NetworkInterface ni=NetworkInterface.getByName(iface);
      if(ni!=null)for(InetAddress ip:Collections.list(ni.getInetAddresses())){
       if(ip instanceof Inet4Address&&owner instanceof Inet4Address){s.bind(new InetSocketAddress(ip,0));break;}
      }
      s.connect(new InetSocketAddress(owner,39736),1500);break;
     }catch(IOException ex){s.close();if(i==14)throw ex;Thread.sleep(350);}
    }
   }
   if(closed){closeSocket(tcp);return;}
   try(SSLSocket s=Pairing.start(tcp,this)){
    if(closed)return;
    connected=true;
    main.post(()->{
     if(closed)return;
     if(confirm!=null)confirm.dismiss();
     if(receiver&&!preview){
      service=CursorService.running;
      if(service==null||!a.visible||!service.show(this)){end("请解锁设备并重新开启 Glide 手势服务");return;}
      if(a.check!=null&&a.check.isShowing())service.testMode(true);
     }
     if(Build.VERSION.SDK_INT>=29)try{
      WifiManager wifi=a.getApplicationContext().getSystemService(WifiManager.class);
      lock=wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY,"Glide:Direct");lock.acquire();
     }catch(RuntimeException ignored){}
     a.transportState(preview?"已连接 · 仅限应用内预览":"Wi-Fi Direct 已连接");
    });
    DataInputStream in=new DataInputStream(s.getInputStream());
    DataOutputStream out=new DataOutputStream(s.getOutputStream());
    if(receiver){
     while(!closed){
      int frame=in.readInt();
      if(frame==Frames.HEARTBEAT){out.writeInt(frame);out.flush();continue;}
      if((frame>>>24)>3)throw new IOException("invalid frame");
      main.post(()->{
       if(closed)return;
       if(a.visible&&a.check!=null&&a.check.isShowing())a.check.receive(frame);
       else if(service!=null)service.input(this,frame);
       else if(preview&&a.visible&&a.demo!=null)a.demo.move(frame);
      });
     }
    }else{
     new Thread(()->{
      try{while(!closed)if(in.readInt()!=Frames.HEARTBEAT)break;}catch(IOException ignored){}
      if(!closed)end("接收端已断开");
     },"Glide monitor").start();
     long next=0;
     while(!closed){
      Integer v=frames.data.poll(700,TimeUnit.MILLISECONDS);
      if(closed)break;
      if(v!=null)out.writeInt(v);
      long now=SystemClock.elapsedRealtime();
      if(now>=next){out.writeInt(Frames.HEARTBEAT);next=now+800;}
      out.flush();
     }
    }
   }
  }catch(Exception e){
   if(!closed){android.util.Log.w("GlideDirect","Transport",e);end(connected?"Wi-Fi Direct 已断开":"配对未完成，请检查两端连接后重试");}
  }finally{closeSocket(tcp);}
 }
 void end(String reason){main.post(()->{if(!closed&&a.direct==this)a.endTransport(reason);});}
 static void closeSocket(Closeable c){try{if(c!=null)c.close();}catch(Exception ignored){}}
 void close(){
  closed=true;connected=false;confirmation.countDown();
  main.removeCallbacksAndMessages(null);
  if(service!=null&&service.session==this)service.hide();
  if(confirm!=null)confirm.dismiss();
  if(chooser!=null)chooser.dismiss();
  if(registered){a.unregisterReceiver(off);registered=false;}
  if(lock!=null&&lock.isHeld())lock.release();
  closeSocket(tcp);closeSocket(listener);
  if(channel!=null){
   try{
    if(discovery)manager.stopPeerDiscovery(channel,null);
    if(ownsGroup)manager.removeGroup(channel,null);
    else if(negotiating)manager.cancelConnect(channel,null);
   }catch(RuntimeException ignored){}
   a.timer.postDelayed(channel::close,400);
  }
 }
}
