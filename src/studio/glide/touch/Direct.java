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
 final boolean receiver,previewOnly;
 String target; // Set before the transport thread starts, also for manual reuse of a pinned group.
 final SharedPreferences peersSaved;
 volatile String peerId;
 String peerName;
 boolean remember,returning;
 boolean macOffered;
 volatile boolean macEnabled;
 final WifiP2pManager manager;
 final Handler main=new Handler(Looper.getMainLooper());
 final Frames frames=new Frames();
 final WifiStandby standby=new WifiStandby();
 volatile long lastReply;
 // Exactly one reply per heartbeat, in TCP order. Ignore replies that were
 // already in flight when switching back from the launcher.
 volatile long heartbeatsSent;
 long firstFreshReply;
 void probeOnReturn(){
  firstFreshReply=heartbeatsSent+1;
  frames.data.offer(Frames.HEARTBEAT);
 }
 void heartbeat(DataOutputStream out)throws IOException{
  heartbeatsSent++;
  out.writeInt(Frames.HEARTBEAT);
 }
 final CountDownLatch confirmation=new CountDownLatch(1);
 volatile boolean approved,connected,closed;
 volatile Socket tcp;
 volatile ServerSocket listener;
 volatile GlideDialog confirm;
 WifiP2pManager.Channel channel;
 boolean negotiating,discovery,registered,transportStarted,chosen,preview;
 int tries;
 DirectGroup borrowed,created;
 boolean confirmedEmpty;
 static String groupKey(boolean receiver,String id){return (receiver?"hostGroup.":"padGroup.")+id;}
 String selected;
 GlideDialog chooser;
 WifiManager.WifiLock lock;
 final List<WifiP2pDevice> peers=new ArrayList<>();
 CursorService service;
 Direct(Main activity,boolean previewOnly,String target){
  this.target=target;peersSaved=activity.savedPeers();
  this.previewOnly=previewOnly;
  a=activity;receiver=a.receive;manager=a.getSystemService(WifiP2pManager.class);
 }
 final BroadcastReceiver off=new BroadcastReceiver(){
  public void onReceive(Context c,Intent i){
   if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))end("锁屏后已停止直连");
  }
 };
 boolean locked(){return a.getSystemService(KeyguardManager.class).isDeviceLocked();}
 final Runnable expireStandby=this::expireStandby;
 void expireStandby(){
  if(!closed&&a.direct==this&&!a.visible&&standby.expired(SystemClock.elapsedRealtime()))
   a.endTransport("触控板已在后台超过 1 分钟");
 }
 boolean pauseSender(){
  if(receiver||!connected||closed||!standby.begin(SystemClock.elapsedRealtime(),peerId,a.autoTarget(),remember,locked()))return false;
  main.postDelayed(expireStandby,WifiStandby.LIMIT_MS);
  return true;
 }
 boolean resumeSender(){
  main.removeCallbacks(expireStandby);
  return connected&&!closed&&standby.resume(SystemClock.elapsedRealtime(),lastReply,locked());
 }
 final Runnable connectTimeout=()->{if(!connected&&!closed)end("配对超时，请先打开接收端再重试");};
 void armConnectTimeout(){
  main.removeCallbacks(connectTimeout);
  main.postDelayed(connectTimeout,150000);
 }
 void start(){
  if(manager==null){end("此设备没有 Wi-Fi Direct");return;}
  if(Build.VERSION.SDK_INT>=33)a.registerReceiver(off,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);
  else a.registerReceiver(off,new IntentFilter(Intent.ACTION_SCREEN_OFF));
  registered=true;
  try{
   channel=manager.initialize(a.getApplicationContext(),Looper.getMainLooper(),()->end("Wi-Fi Direct 服务已断开"));
   if(channel==null){end("Wi-Fi Direct 初始化失败");return;}
   armConnectTimeout();
   inspectGroup(this::startNewGroup);
  }catch(RuntimeException e){end("无法使用 Wi-Fi Direct，请检查附近设备权限");}
 }
 static DirectGroup snapshot(WifiP2pGroup g){
  int size=g.getClientList().size();
  WifiP2pDevice other=!g.isGroupOwner()?g.getOwner():size==1?g.getClientList().iterator().next():null;
  return new DirectGroup(g.isGroupOwner(),g.getNetworkName(),g.getInterface(),
   other==null?null:other.deviceName,size);
 }
 DirectGroup.Action recovery(DirectGroup group){
  boolean pinned=target!=null&&target.equals(a.autoTarget())&&peersSaved.contains(target);
  return group.action(receiver,pinned,pinned?a.peerName(target):null,
   pinned?a.prefs.getString(groupKey(receiver,target),""):"");
 }
 void startNewGroup(){
  if(receiver){
   if(target==null)a.localMac.watch(false);
   host();
  }else search();
 }
 void readGroup(WifiP2pManager.GroupInfoListener next){
  if(closed||transportStarted)return;
  try{manager.requestGroupInfo(channel,g->{if(!closed&&!transportStarted)next.onGroupInfoAvailable(g);});}
  catch(RuntimeException e){end("无法检查直连组，请检查附近设备权限和 Wi-Fi");}
 }
 // Keep discovery and recovery on a single callback chain. ColorOS can form a
 // group after the first check, even while Glide is still looking for peers.
 void inspectGroup(Runnable missing){
  readGroup(g->{
   if(g==null){missing.run();return;}
   // A pinned, already joined group can be rechecked immediately in poll().
   // Keep the settling delay for ambiguous or disappearing groups.
   DirectGroup found=snapshot(g);
   if(target!=null&&(!receiver||found.clients==1)&&recovery(found)==DirectGroup.Action.REUSE){
    resumeGroup(found,false);return;
   }
   if(receiver&&target==null&&!previewOnly&&a.localMac.eligible(a.autoTarget()))a.localMac.watch(true);
   // Android may briefly report a group that is being removed.
   main.postDelayed(()->readGroup(current->{
    if(current==null){missing.run();return;}
    if(target==null&&(a.visible||(receiver&&a.localMac.waiting())))target=a.autoTarget();
    considerGroup(snapshot(current),0);
   }),850);
  });
 }
 void considerGroup(DirectGroup group,int attempt){
  DirectGroup.Action action=recovery(group);
  if(action==DirectGroup.Action.REUSE){
   resumeGroup(group,false);return;
  }
  // The owner's client list can lag behind OPPO's group creation. Wait for
  // the selected phone before offering manual use of a still-empty group.
  if(receiver&&target!=null&&group.owner&&group.valid()&&group.clients<=1&&
     (group.peer==null||group.peer.isEmpty())&&attempt<6){
   if(attempt==0)a.transportState("正在等待直连组更新设备信息…");
   main.postDelayed(()->readGroup(g->{
    if(g==null){startNewGroup();return;}
    DirectGroup next=snapshot(g);
    if(!group.same(next)){end("直连组已变化，请重试");return;}
    considerGroup(next,attempt+1);
   }),500);
   return;
  }
  if(action==DirectGroup.Action.ASK&&a.visible){
   chooser=new GlideDialog(a,"继续使用空闲直连组？")
    .message("平板上有一个空闲直连组。若是上次 Glide 留下的，可继续接收。若其他应用正在使用，请取消。")
    .cancelAction(d->end("已取消接收"))
    .positive("继续接收",(d,i)->{if(!closed&&a.visible)resumeGroup(group,true);else end("已取消接收");}).open();
   return;
  }
  end("已有其他 Wi-Fi 直连，请核对自动连接目标或结束该直连");
 }
 void resumeGroup(DirectGroup group,boolean confirmed){
  chosen=false;negotiating=false;selected=null;peerName=null;
  borrowed=group;confirmedEmpty=confirmed;
  a.transportState("正在恢复 Wi-Fi Direct 连接…");
  poll();
 }
 void rememberGroup(DirectGroup group,String id){
  if(id!=null&&peersSaved.contains(id)&&group!=null&&group.valid())
   a.prefs.edit().putString(groupKey(receiver,id),group.name).apply();
 }
 WifiP2pManager.ActionListener result(Runnable ok,String message){
  return new WifiP2pManager.ActionListener(){
   public void onSuccess(){if(!closed)ok.run();}
   public void onFailure(int why){
    if(closed||transportStarted)return;
    negotiating=false;
    String error=message+(why==WifiP2pManager.BUSY?"，系统正忙，请稍后重试":" ("+why+")");
    if((target!=null||receiver&&a.autoTarget()!=null)&&
       (why==WifiP2pManager.BUSY||why==WifiP2pManager.ERROR))checkAfterFailure(error,0);
    else end(error);
   }
  };
 }
 void checkAfterFailure(String error,int attempt){
  if(attempt>=3){end(error);return;}
  main.postDelayed(()->inspectGroup(()->checkAfterFailure(error,attempt+1)),350L<<attempt);
 }
 void host(){
  a.transportState("正在创建 Wi-Fi Direct 组…");
  manager.createGroup(channel,result(this::poll,"无法创建直连组"));
 }
 void search(){
  if(target!=null){
   if(a.peerName(target).isEmpty()){end("请先手动连接，更新接收端名称");return;}
   a.transportState("正在自动查找 "+a.peerName(target));scan();return;
  }
  a.transportState("正在查找 Wi-Fi Direct 接收端");
  chooser=new GlideDialog(a,"寻找接收端").message("请在另一端开启 Wi-Fi Direct 接收。")
    .cancelAction(d->end("已取消搜索")).open();
  scan();
 }
 void scan(){
  if(closed||chosen)return;
  manager.discoverPeers(channel,result(()->{discovery=true;list();},"搜索失败，请检查定位开关与 Wi-Fi"));
 }
 void list(){
  if(closed||chosen)return;
  if(target!=null)inspectGroup(this::listPeers);else listPeers();
 }
 void listPeers(){
  if(closed||chosen)return;
  manager.requestPeers(channel,found->{
   if(closed||chosen)return;
   peers.clear();peers.addAll(found.getDeviceList());
   peers.sort(Comparator.comparing(d->!d.isGroupOwner()));
   if(target!=null){
    WifiP2pDevice match=null;
    for(WifiP2pDevice p:peers)if(p.isGroupOwner()&&a.peerName(target).equals(p.deviceName)){
     if(match!=null){end("发现多个同名接收端，请手动选择");return;}
     match=p;
    }
    if(match!=null){join(match);return;}
    main.postDelayed(++tries%6==0?this::scan:this::list,850);return;
   }
   String[] names=new String[peers.size()];
   for(int i=0;i<names.length;i++){
    WifiP2pDevice p=peers.get(i);
    names[i]=(p.deviceName==null||p.deviceName.isEmpty()?p.deviceAddress:p.deviceName)+(p.isGroupOwner()?"  ·  可加入":"");
   }
   chooser.heading.setText(peers.isEmpty()?"正在搜索…":"选择接收端");
   chooser.choices(names,-1,(dlg,i)->{if(!closed&&i<peers.size())join(peers.get(i));});
   main.postDelayed(++tries%12==0?this::scan:this::list,1250);
  });
 }
 void join(WifiP2pDevice d){
  chosen=true;selected=d.deviceAddress;peerName=d.deviceName;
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
    if(borrowed!=null){
     borrowed=null;confirmedEmpty=false;
     main.postDelayed(()->inspectGroup(this::startNewGroup),500);return;
    }
    main.postDelayed(this::poll,450);return;
   }
   negotiating=false;
   if(info.isGroupOwner!=receiver){end("连接方向有误，请先在接收端创建直连组");return;}
   readGroup(g->{
    if(g==null){main.postDelayed(this::poll,450);return;}
    DirectGroup live=snapshot(g);
    if(borrowed!=null){
     boolean allowed=recovery(live)==DirectGroup.Action.REUSE||(confirmedEmpty&&a.visible&&live.clients==0);
     if(!borrowed.same(live)||!allowed){end("直连组已变化，请重试");return;}
     if(!receiver&&live.peer!=null&&!live.peer.isEmpty())peerName=live.peer;
    }else{
     if(live.owner!=receiver||(!receiver&&(g.getOwner()==null||!selected.equalsIgnoreCase(g.getOwner().deviceAddress)))){
      end("连接的设备与选择不符");return;
     }
     created=live;
     if(receiver)rememberGroup(live,target);
    }
    transportStarted=true;
    // Group discovery can consume the five seconds between accept and setup timeouts.
    if(receiver&&borrowed!=null&&target!=null&&!previewOnly)armConnectTimeout();
    String wait=target==null?"等待触控板加入，请接受系统连接请求":"正在等待 "+a.peerName(target);
    a.transportState(receiver?wait:"正在建立加密连接…");
    new Thread(()->run(info.groupOwnerAddress,g.getInterface()),"Glide Direct").start();
   });
  });
 }
 void displayCode(String code){
  main.post(()->{if(!closed&&!connected){
   a.transportState("请核对 "+code);
   confirm=new GlideDialog(a,"在接收端核对配对码").code(code).message("只在两端显示相同配对码时，才在接收端允许连接。")
     .negative("取消",(dlg,i)->end("已取消")).requireDecision().open();
  }});
 }
 boolean readyToReceive(){
  if(closed||a.direct!=this||a.getSystemService(KeyguardManager.class).isDeviceLocked())return false;
  if(a.visible)return true;
  // Never approve a new device, a preview or an ordinary Wi-Fi session in the background.
  return receiver&&a.localMac.waiting()&&a.localMac.focus.mayAccept(a.autoTarget(),target,peerId,
   PadTrust.allows(peersSaved.getAll(),peerId,false),returning,macOffered,preview,false);
 }
 boolean trustedControl(){
  return receiver&&approved&&(returning||remember)&&!preview&&connected&&!closed&&
   a.direct==this&&service!=null&&service.session==this&&
   PadTrust.CONTROL.equals(peersSaved.getString(peerId,""))&&
   !a.getSystemService(KeyguardManager.class).isDeviceLocked();
 }
 boolean macReady(){return connected&&!closed&&macEnabled;}
 // Run all checks on the main thread. Advertising readiness is never a
 // grant: recheck local consent and the pinned control session on each report.
 boolean canReceiveMac(){
  return !a.visible&&macOffered&&trustedControl()&&a.wifiMacReady()&&service.desktop();
 }
 void updateMac(boolean ready){
  if(macEnabled==ready)return;
  macEnabled=ready;
  if(receiver){if(!ready)a.wifiMacReset();}
  else{
   if(!ready)a.remotePad.reset();
   a.wifiMacChanged();
  }
 }
 int heartbeatReply()throws Exception{
  if(!macOffered||!(returning||remember)||preview)return Frames.HEARTBEAT;
  FutureTask<Integer> reply=new FutureTask<>(()->{
   if(closed||a.direct!=this)return Frames.HEARTBEAT;
   updateMac(canReceiveMac());
   return macReady()?Frames.MAC_READY:Frames.HEARTBEAT;
  });
  main.post(reply);
  return reply.get(3,TimeUnit.SECONDS);
 }
 boolean approve(String code,boolean knownAtPad,DataOutputStream out)throws IOException,InterruptedException{
  preview=previewOnly||CursorService.running==null;
  returning=knownAtPad&&PadTrust.allows(peersSaved.getAll(),peerId,preview);
  if(!returning){out.writeByte(Pairing.VERIFY);out.flush();}
  main.post(()->{
   if(!readyToReceive()){end("请解锁设备并在前台接收");return;}
   if(returning){
    approved=true;confirmation.countDown();return;
   }
   CheckBox save=new CheckBox(a);
   save.setText(preview?"记住设备，下次自动连接（仅预览）":"记住设备，下次自动连接并允许控制");
   save.setChecked(true);save.setMinHeight(a.dp(48));
   save.setTextColor(a.white);save.setTextSize(14);
   save.setButtonTintList(android.content.res.ColorStateList.valueOf(a.mint));
   String control="允许后，另一端可以在本机点击、拖拽、滚动、返回、回到桌面、打开最近任务和切换应用。"+
     (macOffered?"记住设备后，若在本机启用 Wi-Fi Mac 远控，还可在 OPPO 远程桌面中操作 Mac。":"")+
     "返回 Glide 点「停止 Wi-Fi Direct」或锁屏即可断开。";
   confirm=new GlideDialog(a,"配对码是否一致？").code(code).message(
     preview?"本次仅在 Glide 内预览指针，不执行操作。":control)
     .extra(save).negative("拒绝",(dlg,i)->end("已拒绝连接"))
     .positive(preview?"一致，预览":"一致，允许控制",(dlg,i)->{
      if(!readyToReceive()){end("请解锁设备并在前台接收");return;}
      remember=save.isChecked();approved=true;confirmation.countDown();
     })
     .requireDecision().open();
  });
  return confirmation.await(90,TimeUnit.SECONDS)&&approved&&!closed;
 }
 // Only a timeout in accept() is eligible. Failed authentication, a stopped
 // receiver or a background desktop wait must still end the session.
 void receiverIdle(){
  if(closed||a.direct!=this)return;
  String timeout="等待触控板超时，请重新开始接收";
  if(borrowed==null||target==null||previewOnly||!a.visible){end(timeout);return;}
  try{
   manager.requestGroupInfo(channel,g->{
    if(closed||a.direct!=this)return;
    if(!a.visible||locked()||!a.canControl()||!target.equals(a.autoTarget())||
       !PadTrust.allows(peersSaved.getAll(),target,false)||g==null||
       !borrowed.stillJoinedBy(snapshot(g),a.peerName(target))){
     end(timeout);return;
    }
    a.endTransport("");
    a.scheduleAuto(true);
   });
  }catch(RuntimeException e){end(timeout);}
 }
 void run(InetAddress owner,String iface){
  try{
   if(receiver){
    try(ServerSocket server=new ServerSocket()){
     listener=server;
     server.setReuseAddress(true);server.bind(new InetSocketAddress(owner,39736),1);
     server.setSoTimeout(145000);
     if(closed)return;
     try{tcp=server.accept();}
     catch(SocketTimeoutException idle){main.post(this::receiverIdle);return;}
    }
   }else{
    // The phone can rejoin the system group well before Glide starts listening.
    long deadline=SystemClock.elapsedRealtime()+(target!=null?60000:10000);
    for(int i=0;!closed;i++){
     Socket s=new Socket();tcp=s;
     try{
      NetworkInterface ni=NetworkInterface.getByName(iface);
      if(ni!=null)for(InetAddress ip:Collections.list(ni.getInetAddresses())){
       if(ip instanceof Inet4Address&&owner instanceof Inet4Address){s.bind(new InetSocketAddress(ip,0));break;}
      }
      if(!s.isBound())throw new IOException("Wi-Fi Direct interface not ready");
      s.connect(new InetSocketAddress(owner,39736),1500);break;
     }catch(IOException ex){
      s.close();if(closed)return;
      if(SystemClock.elapsedRealtime()>=deadline){end("接收端未就绪，请打开平板 Glide 后重新连接");return;}
      if(i==3)main.post(()->{if(!closed&&!connected)a.transportState("已加入直连组，等待平板 Glide 开始接收…");});
      Thread.sleep(i<8?350:1000);
     }
    }
   }
   if(closed){closeSocket(tcp);return;}
   try(SSLSocket s=Pairing.start(tcp,this)){
    if(closed)return;
    lastReply=SystemClock.elapsedRealtime();
    connected=true;
    main.post(()->{
     if(closed)return;
     if(confirm!=null)confirm.dismiss();
     if(receiver&&!readyToReceive()){end("请解锁设备并在前台接收");return;}
     if(receiver&&returning&&!PadTrust.allows(peersSaved.getAll(),peerId,preview)){
      end("已取消信任，请重新配对");return;
     }
     if(receiver&&a.check!=null)a.check.keys=0;
     if(receiver&&!preview){
      service=CursorService.running;
      if(service==null||!service.show(this)){end("请解锁设备并重新开启 Glide 手势服务");return;}
      if(a.check!=null&&a.check.isShowing())service.testMode(true);
     }
     // Save only after the pinned handshake and receiver setup both succeeded.
     if(remember)a.rememberPeer(this);
     if(remember||returning)rememberGroup(borrowed==null?created:borrowed,peerId);
     if(receiver&&(remember||returning)){
      // A group owner starts listening before the first client has joined.
      try{manager.requestGroupInfo(channel,g->{
       if(closed||g==null||g.getClientList().size()!=1||!peersSaved.contains(peerId))return;
       String name=g.getClientList().iterator().next().deviceName;
       if(name!=null&&!name.isEmpty()){
        a.prefs.edit().putString("wifiName."+peerId,name).apply();a.refreshAuto();
       }
      });}catch(RuntimeException ignored){}
     }
     if(!receiver&&target!=null&&a.settings!=null)a.settings.dismiss();
     if(Build.VERSION.SDK_INT>=29)try{
      WifiManager wifi=a.getApplicationContext().getSystemService(WifiManager.class);
      lock=wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY,"Glide:Direct");lock.acquire();
     }catch(RuntimeException ignored){}
     String status=target!=null?"已自动连接 "+a.peerName(target):returning?"Wi-Fi Direct 已连接 · 已信任":"Wi-Fi Direct 已连接";
     a.transportState(preview?status+" · 仅预览":status);
    });
    DataInputStream in=new DataInputStream(s.getInputStream());
    DataOutputStream out=new DataOutputStream(s.getOutputStream());
    if(receiver){
     while(!closed){
      int frame=in.readInt();
      if(frame==Frames.HEARTBEAT){out.writeInt(heartbeatReply());out.flush();continue;}
      boolean mac=Frames.validMac(frame);
      if(mac){
       if(!macOffered||!(returning||remember)||preview)throw new IOException("unexpected Mac report");
       if(!macReady())continue;
      }else if(!Frames.validWifi(frame))throw new IOException("invalid frame");
      main.post(()->{
       if(closed)return;
       if(mac){
        if(!macReady())return;
        if(!canReceiveMac()){updateMac(false);return;}
        a.wifiMacInput(frame);
       }else if(a.visible&&a.check!=null&&a.check.isShowing())a.check.receive(frame);
       else if(service!=null)service.input(this,frame);
       else if(preview&&a.visible&&a.demo!=null)a.demo.move(frame);
      });
     }
    }else{
     new Thread(()->{
      long replies=0;
      try{
       while(!closed){
        int reply=in.readInt();
        boolean ready=reply==Frames.MAC_READY&&macOffered&&remember;
        if(!ready&&reply!=Frames.HEARTBEAT)break;
        long number=++replies,received=SystemClock.elapsedRealtime();
        lastReply=received;
        main.post(()->{if(!closed&&a.direct==this){
         updateMac(ready);
         if(number>=firstFreshReply)a.wifiReply(this,received);
        }});
       }
      }catch(IOException ignored){}
      if(!closed)disconnected("接收端已断开");
     },"Glide monitor").start();
     // Confirm readiness immediately, even if no input has been sent yet.
     heartbeat(out);out.flush();
     long next=SystemClock.elapsedRealtime()+800;
     while(!closed){
      Integer v=frames.data.poll(700,TimeUnit.MILLISECONDS);
      if(closed)break;
      long now=SystemClock.elapsedRealtime();
      boolean probe=v!=null&&v==Frames.HEARTBEAT;
      if(v!=null&&!probe&&(macReady()||!Frames.validMac(v)))out.writeInt(v);
      if(probe||now>=next){heartbeat(out);next=now+800;}
      out.flush();
     }
    }
   }
  }catch(Exception e){
   if(!closed){
    if(connected)disconnected("Wi-Fi Direct 已断开");
    else{android.util.Log.w("GlideDirect","Transport",e);end("配对未完成，请检查两端连接后重试");}
   }
  }finally{closeSocket(tcp);}
 }
 void disconnected(String reason){
  main.post(()->{
   if(closed||a.direct!=this)return;
   boolean retry=peerId!=null&&peerId.equals(a.autoTarget());
   boolean inDesktop=retry&&receiver&&trustedControl()&&a.localMac.remoteWait();
   boolean resumePad=retry&&!receiver;
   a.endTransport(resumePad?"":reason,inDesktop,resumePad);
   if(retry)a.scheduleAuto(borrowed!=null);
  });
 }
 void end(String reason){main.post(()->{if(!closed&&a.direct==this)a.endTransport(reason);});}
 static void closeSocket(Closeable c){try{if(c!=null)c.close();}catch(Exception ignored){}}
 void close(){
  closed=true;connected=false;confirmation.countDown();
  if(macEnabled){
   macEnabled=false;
   if(receiver)a.wifiMacReset();else a.remotePad.reset();
  }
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
    // A resumed group may also be in use elsewhere. Close our sockets only.
    if(created!=null){
     manager.requestGroupInfo(channel,g->{
      if(g==null||a.direct!=null&&a.direct!=this)return;
      DirectGroup current=snapshot(g);
      if(!created.same(current)||current.clients>1)return;
      if(receiver&&current.clients==1&&target!=null&&current.peer!=null&&
         !current.peer.isEmpty()&&!current.peer.equals(a.peerName(target)))return;
      if(!receiver&&(g.getOwner()==null||!selected.equalsIgnoreCase(g.getOwner().deviceAddress)))return;
      try{manager.removeGroup(channel,null);}catch(RuntimeException ignored){}
     });
    }else if(negotiating)manager.cancelConnect(channel,null);
   }catch(RuntimeException ignored){}
   a.timer.postDelayed(channel::close,400);
  }
 }
}
