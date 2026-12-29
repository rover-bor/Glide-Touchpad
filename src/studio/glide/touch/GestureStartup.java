package studio.glide.touch;

import android.app.KeyguardManager;
import android.content.*;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Local, voluntary handoff for a previously enabled service. This is never
 * called by the network input paths and cannot grant first-time consent. */
final class GestureStartup {
 private static final String PREFS="local_gesture_handoff";
 private static final String APPROVED="approvedPad",SHUTDOWN="shutdown";
 // Main-thread only. Cleared on leaving the receiver or binding the service.
 private static GestureStartup waiting;
 private final Main a;
 private TextView label;
 private boolean pending,launcher;
 private String snapshot;
 private final Runnable request=this::restore;
 private long deadline;

 GestureStartup(Main a){this.a=a;}
 private static SharedPreferences prefs(Context c){
  return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
 }
 private static int boot(Context c){
  try{return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
  catch(RuntimeException unavailable){return -1;}
 }
 private static String services(Context c){
  try{return Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);}
  catch(RuntimeException unavailable){return null;}
 }
 private static boolean listed(Context c,String list){
  ComponentName self=new ComponentName(c,CursorService.class);
  return GestureRecovery.contains(list,self.flattenToString(),self.flattenToShortString());
 }

 // Registered dynamically only while Android is actually bound to this service.
 // Neither a force-stop nor an ordinary unbind can produce a handoff.
 static BroadcastReceiver watchShutdown(CursorService service){
  BroadcastReceiver receiver=new BroadcastReceiver(){
   public void onReceive(Context context,Intent intent){
    if(!Intent.ACTION_SHUTDOWN.equals(intent.getAction())||CursorService.running!=service)return;
    SharedPreferences store=prefs(service);
    if(!store.contains(APPROVED))return;
    int before=boot(service);
    if(before>=0&&listed(service,services(service)))store.edit().putInt(SHUTDOWN,before).commit();
   }
  };
  IntentFilter filter=new IntentFilter(Intent.ACTION_SHUTDOWN);
  if(Build.VERSION.SDK_INT>=33)service.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
  else service.registerReceiver(receiver,filter);
  return receiver;
 }
 static void bound(CursorService service){
  // A normal system bind, including one explicitly requested in Settings,
  // exhausts any outstanding handoff. A later manual off must stay off.
  SharedPreferences store=prefs(service);
  int previous=store.getInt(SHUTDOWN,-1);
  if(previous>=0&&previous!=boot(service))store.edit().remove(SHUTDOWN).commit();
  GestureStartup target=waiting;
  if(target!=null){
   target.cancel();
   if(target.local()){
    target.a.updateTransport();
    target.a.scheduleAuto();
   }
  }
 }
 private String approved(){return prefs(a).getString(APPROVED,null);}
 boolean enabled(){return trusted(approved());}
 private boolean trusted(String id){
  return GestureRecovery.matches(id,a.autoTarget(),PadTrust.allows(a.trustedPads.getAll(),id,false));
 }
 void checkTarget(){
  if(a.receive&&approved()!=null&&!trusted(approved())){
   disable();
   a.note("自动连接设备已变更，已关闭无障碍恢复");
  }
 }
 private void disable(){
  prefs(a).edit().clear().apply();cancel();refresh();
 }
 private boolean receiver(){return a.mode==Main.WIFI&&a.receive;}
 private boolean local(){
  return receiver()&&a.visible&&a.hasWindowFocus()&&!a.active()&&!a.isFinishing()&&!a.isDestroyed();
 }
 void launched(Intent intent){
  launcher=Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_LAUNCHER)
   &&(intent.getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)==0;
 }
 void arm(){
  pending=launcher&&receiver()&&!a.active()&&approved()!=null&&prefs(a).contains(SHUTDOWN);
  launcher=false;
  deadline=SystemClock.uptimeMillis()+7500;
 }
 void cancel(){
  pending=launcher=false;deadline=0;snapshot=null;
  if(waiting==this)waiting=null;
  a.timer.removeCallbacks(request);
 }
 boolean restoring(){return snapshot!=null;}
 void interrupt(){
  if(!restoring())return;
  cancel();a.transportState("已取消本次恢复，可手动开启无障碍");
  a.timer.removeCallbacks(a.autoStart);
 }
 boolean binding(){
  if(!receiver()||a.canControl())return false;
  boolean listed=listed(a,services(a));
  if(listed||restoring())waiting=this;
  return GestureRecovery.waitForService(a.canControl(),pending||restoring(),listed,SystemClock.uptimeMillis(),deadline);
 }
 void focused(){
  if(!pending||!local())return;
  pending=false;
  SharedPreferences store=prefs(a);
  int previous=store.getInt(SHUTDOWN,-1);
  if(previous<0)return;
  int now=boot(a);
  if(now==previous)return;
  // Consume before any request, including when the target or consent changed.
  if(!store.edit().remove(SHUTDOWN).commit())return;
  String id=approved();
  if(!GestureRecovery.eligible(previous,now,id!=null,local(),trusted(id),
     !a.getSystemService(KeyguardManager.class).isDeviceLocked(),a.wirelessStartup.granted()))return;
  String current=services(a);
  if(a.canControl()||listed(a,current))return;
  if(current==null){a.note("无法确认手势服务状态，请在系统中检查");return;}
  snapshot=current;
  waiting=this;
  a.transportState("即将恢复 Glide · Wi-Fi 触控");
  a.timer.postDelayed(request,3000);
 }
 private void restore(){
  String current=snapshot;
  snapshot=null;
  if(current==null)return;
  // The attempt was already consumed. Don't write if the user navigated
  // away or any enabled-service entry changed while the notice was visible.
  ComponentName self=new ComponentName(a,CursorService.class);
  String entry=self.flattenToString();
  if(!local()||a.canControl()||!trusted(approved())||!a.wirelessStartup.granted()||
     a.getSystemService(KeyguardManager.class).isDeviceLocked()||
     !GestureRecovery.unchanged(current,services(a),entry,self.flattenToShortString())){
   if(receiver()&&!a.active())a.transportState("恢复条件已变化，请确认无障碍状态");
   return;
  }
  try{
   String updated=current.isEmpty()?entry:current+":"+entry;
   if(Settings.Secure.putString(a.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,updated)){
    deadline=SystemClock.uptimeMillis()+7500;
    a.transportState("正在等待系统连接 Glide 手势服务…");
    a.note("已请求恢复 Glide · Wi-Fi 触控");
    android.util.Log.i("GlideStartup","Requested previously enabled gesture service on local open");
    return;
   }
  }catch(RuntimeException denied){}
  a.note("系统未允许恢复，请手动开启 Glide · Wi-Fi 触控");
 }
 void row(LinearLayout parent){
  LinearLayout line=a.row(false);line.setBackground(a.box(a.panel,16));
  line.setPadding(a.dp(12),0,a.dp(12),0);
  a.add(line,a.label("重启后恢复无障碍",14,a.white),-2,-1,0);
  label=a.label("",13,a.mint);label.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  a.add(line,label,0,-1,1);a.gap(line,8);a.add(line,a.label("›",20,a.muted),-2,-1,0);
  line.setOnClickListener(v->configure());a.gap(parent,8);a.add(parent,line,-1,44,0);
  refresh();
 }
 void refresh(){
  if(label==null)return;
  String id=approved();
  label.setText(id==null?"关闭":!trusted(id)?"目标已变更":!a.wirelessStartup.granted()?"需授权":"已开启");
 }
 void configure(){
  String id=a.autoTarget();
  GlideDialog ui=new GlideDialog(a,"重启后恢复无障碍");
  ui.message("仅在正常关机时「Glide · Wi-Fi 触控」仍在运行，下次解锁后从桌面打开 Wi-Fi 接收端时才尝试恢复一次。"+
   "\n\n该服务允许已授权的手机在平板上点击、滑动及切换应用。还可在 OPPO 远程桌面中转发 Mac 手势。不会读取窗口内容。");
  ui.negative("返回",null);
  if(approved()!=null){
   ui.message("\n关闭恢复不会中断当前服务。要停止手势服务，请在系统无障碍设置中关闭。");
   ui.positive("关闭恢复",(d,i)->{
    disable();a.note("已关闭自动恢复");
   });
  }else if(!a.wirelessStartup.granted()){
   ui.message("\n需要单独授予「修改安全系统设置」权限。可在设置向导中选择手机辅助授权或本机授权。");
   ui.positive("查看设置向导",(d,i)->a.timer.post(()->a.guide.open(SetupGuide.RECOVERY)));
  }else if(!a.canControl()||!listed(a,services(a))){
   ui.message("\n请先在系统设置中亲自开启 Glide 的无障碍服务。");
   ui.positive("前往设置",(d,i)->a.openGesturePage(false));
  }else if(!trusted(id)){
   ui.message("\n请先选择已记住且允许控制的自动连接设备。");
  }else if(a.active()){
   ui.message("\n请先停止 Wi-Fi Direct，再在平板上开启恢复。");
  }else{
   ui.message("\n仅用于自动连接设备「"+a.peerLabel(id)+"」。每次恢复前有 3 秒可取消。换设备或忘记设备会关闭此选项。");
   ui.positive("同意并开启",(d,i)->{
    if(!receiver()||a.active()||!a.visible||!a.canControl()||!trusted(id)||!a.wirelessStartup.granted()||
       !listed(a,services(a))||a.getSystemService(KeyguardManager.class).isDeviceLocked())return;
    prefs(a).edit().remove(SHUTDOWN).putString(APPROVED,id).apply();
    refresh();a.note("已开启，下次正常重启后生效");
   });
  }
  ui.open();
 }
}
