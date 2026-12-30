package studio.glide.touch;

import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import io.github.muntashirakon.adb.android.AdbMdns;

/** Receiver-side opt-in. All state changes except the worker's I/O run on the main thread. */
final class WifiMac {
 static final String ENABLED="wifiMacReceiver",PAIRED="localPadPaired";
 final Main a;
 final DesktopFocus focus=new DesktopFocus();
 LocalPad worker;
 boolean ready,discovering;
 String detail="";
 TextView summary,card,feedback;
 GlideDialog dialog;
 EditText pair,connection,code;
 AdbMdns pairingService,connectionService;
 int generation;
 final Runnable idle=()->{if(!inSession()&&!remoteWait())stop();};
 private LocalPad checking;
 private final Runnable probe=this::checkFocus;
 private final Runnable expire=()->{
  focus.invalidate();
  applyFocus();
 };
 private void applyFocus(){
  CursorService service=CursorService.running;
  if(service!=null&&service.observer==this)service.applyFocus();
 }
 // Reconcile noisy or missing accessibility events. Coalesce bursts, keep
 // blocking I/O off the HID queue, and never apply a result after a newer event.
 void recheck(){
  if(!ready||worker==null||checking!=null)return;
  a.timer.removeCallbacks(probe);a.timer.postDelayed(probe,75);
 }
 private void checkFocus(){
  CursorService service=CursorService.running;
  if(!ready||checking!=null||worker==null||service==null||service.observer!=this)return;
  checking=worker;
  a.timer.postDelayed(expire,1100);
  checking.checkFocus(focus.revision());
 }
 void checked(long ticket,boolean matched){
  a.timer.removeCallbacks(expire);checking=null;
  if(ticket!=focus.revision()){recheck();return;}
  boolean unlocked=!a.getSystemService(KeyguardManager.class).isDeviceLocked();
  if(focus.confirm(ticket,matched&&unlocked&&!a.visible))applyFocus();
  if(!a.visible)a.timer.postDelayed(probe,focus.verified()?1200:1800);
 }
 final Runnable timeout=()->failed("本机连接超时，请检查无线调试后重试");
 final Runnable missing=()->failed("请在开发者选项中打开无线调试后返回 Glide。若已开启，可手动填连接端口");

 WifiMac(Main a){this.a=a;}
 boolean enabled(){return a.prefs.getBoolean(ENABLED,false);}
 boolean paired(){return a.prefs.getBoolean(PAIRED,false);}
 boolean receiver(){return a.mode==Main.WIFI&&a.receive&&Build.VERSION.SDK_INT>=30;}
 boolean inSession(){
  return receiver()&&a.linked()&&a.direct.service!=null&&a.direct.macOffered&&
    (a.direct.returning||a.direct.remember)&&!a.direct.preview;
 }
 boolean busy(){return worker!=null||discovering;}
 void refresh(){
  String state=ready?"已就绪":busy()?"正在启动":!enabled()?"关闭":!detail.isEmpty()?"需处理":"等待直连";
  if(summary!=null)summary.setText(state);
  if(card!=null){
   card.setText("Mac 远控   ·   "+state+"   ›");
   card.setTextColor(ready?a.mint:enabled()&&!busy()&&!detail.isEmpty()?0xffffd597:a.muted);
  }
  if(feedback!=null)feedback.setText(detail);
 }
 boolean eligible(String id){
  return receiver()&&enabled()&&paired()&&id!=null&&id.equals(a.autoTarget())&&
    PadTrust.allows(a.trustedPads.getAll(),id,false)&&CursorService.running!=null;
 }
 void watch(boolean on){
  CursorService service=CursorService.running;
  if(service!=null&&(on||service.observer==this))service.watchDesktop(on?this:null);
 }
 boolean waiting(){
  return CursorService.running!=null&&CursorService.running.observer==this&&eligible(a.autoTarget());
 }
 boolean remoteWait(){
  return waiting()&&focus.active()&&!a.getSystemService(KeyguardManager.class).isDeviceLocked();
 }
 void focusChanged(){
  android.util.Log.i("GlideMac",focus.verified()?"已核实远程桌面":focus.active()?"等待核实远程桌面":"远程桌面已暂停");
  // The desktop may open before the phone connects. Start the local
  // verifier while waiting, but only for the owner's selected trusted pad.
  if(focus.active()&&!a.linked()&&waiting()&&!busy()&&detail.isEmpty())discover();
  if(!a.visible&&!focus.active())a.pausePendingReceiver();
 }
 void session(){
  if(!inSession()||!enabled())return;
  a.timer.removeCallbacks(idle);
  watch(true);
  if(ready)recheck();
  else if(!busy()&&paired()&&detail.isEmpty())discover();
 }
 void foreground(){
  // ColorOS may keep the trusted peer but turn off wireless debugging at reboot.
  // A trip to system settings can also change the local TLS port.
  if(inSession()&&enabled()&&paired()&&!busy()&&dialog==null){
   detail="";session();
  }
 }
 void reset(){if(worker!=null)worker.resetInput();}
 void stop(){watch(false);releaseWorker();}
 void releaseWorker(){
  ready=false;
  a.timer.removeCallbacks(expire);a.timer.removeCallbacks(probe);checking=null;
  focus.invalidate();
  if(worker!=null){worker.finish();worker=null;}
  a.timer.removeCallbacks(idle);a.timer.removeCallbacks(timeout);
  if(discovering)stopDiscovery();
  detail="";refresh();
 }
 void failed(String message){
  stop();detail=message;refresh();
  if(a.visible&&dialog==null)a.note(message);
 }
 void post(LocalPad task,Runnable r){
  a.timer.post(()->{if(worker==task&&!a.isDestroyed())r.run();});
 }
 void launch(int pairPort,String password,int connectPort){
  if(!receiver()||a.getSystemService(KeyguardManager.class).isDeviceLocked())return;
  releaseWorker();
  detail=pairPort==0?"正在启动本机触控板…":"正在与本机配对…";
  worker=new LocalPad(this,pairPort,password,connectPort);
  worker.start();a.timer.postDelayed(timeout,16000);refresh();
 }
 void paired(LocalPad task){
  a.timer.removeCallbacks(timeout);worker=null;
  // A cold start in split screen can otherwise infer the phone role
  // from the smaller window, despite completing receiver setup here.
  a.prefs.edit().putBoolean(PAIRED,true).putBoolean(ENABLED,true).putBoolean("receive",true).apply();
  int port=task.connectionPort;
  if(port!=0)launch(0,null,port);else discover();
  if(!a.guide.showing()&&!a.wirelessStartup.granted()&&!a.recoverySetup.restricted())
   a.recoverySetup.open(true,port);
 }
 void started(){
  a.timer.removeCallbacks(timeout);ready=true;
  android.util.Log.i("GlideMac","触控板就绪 · 等待核实远程桌面");
  detail="";refresh();
  if(inSession())watch(true);
  else a.timer.postDelayed(idle,90000);
  recheck();
  if(a.visible)a.note("Mac 远控已就绪");
 }
 void stopDiscovery(){
  generation++;discovering=false;a.timer.removeCallbacks(missing);
  try{if(pairingService!=null)pairingService.stop();}catch(RuntimeException ignored){}
  try{if(connectionService!=null)connectionService.stop();}catch(RuntimeException ignored){}
  pairingService=connectionService=null;
 }
 void discover(){
  stopDiscovery();
  discovering=true;detail="正在查找无线调试端口…";refresh();
  a.timer.postDelayed(missing,6500);
  scan(false,generation);
 }
 void scan(boolean pairing,int token){
  try{
   AdbMdns finder=new AdbMdns(a.getApplicationContext(),pairing?
    AdbMdns.SERVICE_TYPE_TLS_PAIRING:AdbMdns.SERVICE_TYPE_TLS_CONNECT,
    (addr,port)->a.timer.post(()->{
     if(token!=generation||port<1024||port>65535||!receiver())return;
     // Use only the local service port. LocalPad never connects to the advertised host.
     if(!pairing&&discovering){launch(0,null,port);return;}
     EditText field=pairing?pair:connection;
     if(field!=null&&field.length()==0)field.setText(Integer.toString(port));
    }));
   if(pairing)pairingService=finder;else connectionService=finder;
   finder.start();
  }catch(RuntimeException ignored){} // Manual port entry also works without mDNS.
 }
 void row(LinearLayout parent){
  LinearLayout line=a.row(false);
  line.setPadding(a.dp(12),0,a.dp(12),0);line.setBackground(a.box(a.panel,16));
  a.add(line,a.label("Mac 远控",14,a.white),-2,-1,0);
  summary=a.label("",13,a.mint);summary.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  a.add(line,summary,0,-1,1);a.gap(line,8);a.add(line,a.label("›",20,a.muted),-2,-1,0);
  line.setOnClickListener(v->menu());a.gap(parent,8);a.add(parent,line,-1,44,0);refresh();
 }
 void settings(){
  try{a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT));}
  catch(Exception e){a.note("请在系统设置中打开开发者选项 → 无线调试");}
 }
 void menu(){
  if(!receiver()){a.note("平板需 Android 11 或更新版本");return;}
  if(!paired()){a.guide.open(SetupGuide.MAC);return;}
  GlideDialog ui=new GlideDialog(a,"Mac 远控");
  ui.message(ready?"本机触控板已就绪。请在手机开启 Wi-Fi 的「Mac 远控」，再进入 OPPO 远程控制电脑。":
    !detail.isEmpty()?detail:"已与本机配对。保持无线调试开启，连接已记住的手机后自动启动。");
  ui.message("\n通过本机无线调试核对前台窗口，仅在 OPPO 远程桌面转发 Mac 手势。不读取屏幕内容。关闭后会停止本机调试连接。要撤销配对，请在系统无线调试中忘记 Glide@localhost。");
  String recovery=!a.wirelessStartup.enabled()?"关闭":a.wirelessStartup.granted()?"已开启":"需授权";
  ui.alternate("重启恢复权限  ·  "+(a.wirelessStartup.granted()?"已授予":"设置向导")+"  ›",
    (d,i)->a.timer.post(()->a.guide.open(SetupGuide.RECOVERY)));
  ui.alternate("重启后开启无线调试  ·  "+recovery+"  ›",(d,i)->a.wirelessStartup.configure());
  if(enabled())ui.alternate("关闭 Mac 远控",(d,i)->{a.prefs.edit().putBoolean(ENABLED,false).apply();stop();});
  if(!ready){
   ui.alternate("打开开发者选项",(d,i)->settings());
   ui.alternate("手动填写连接端口",(d,i)->form(false));
   ui.alternate("重新配对本机",(d,i)->form(true));
  }
  ui.negative("返回",null);
  if(!ready)ui.positive(enabled()?"重新启动":"开启",(d,i)->{
   stop();a.prefs.edit().putBoolean(ENABLED,true).apply();discover();
  });
  ui.open();
 }
 EditText input(String hint,int limit,boolean secret){
  EditText field=new EditText(a);
  field.setSingleLine(true);field.setInputType(InputType.TYPE_CLASS_NUMBER|
    (secret?InputType.TYPE_NUMBER_VARIATION_PASSWORD:0));
  field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
  field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  field.setSaveEnabled(false);field.setHint(hint);field.setHintTextColor(a.muted);
  field.setTextSize(15);field.setTextColor(a.white);
  field.setBackground(a.box(a.panel,14));field.setMinHeight(a.dp(48));
  field.setPadding(a.dp(12),a.dp(8),a.dp(12),a.dp(8));
  return field;
 }
 void form(boolean pairing){
  if(busy())stop();
  stopDiscovery();
  GlideDialog ui=new GlideDialog(a,pairing?"配对本机 · Mac 远控":"连接本机 · Mac 远控");
  dialog=ui;
  ui.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  ui.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  if(pairing){
   ui.message("请在可信 Wi-Fi 下操作。配对用于模拟外接触控板。配对成功后可另外选择是否授权重启恢复。\n\n将系统设置和 Glide 分屏。打开「开发者选项 → 无线调试 → 使用配对码配对设备」，保持系统弹窗打开。");
   pair=input("配对端口 · 弹窗中冒号后的数字",5,false);
   code=input("6 位配对码",6,true);ui.extra(pair).extra(code);
  }else ui.message("打开系统「开发者选项 → 无线调试」，填写主页 IP 地址后面的端口。");
  connection=input(pairing?"连接端口 · 主页，留空自动查找":"连接端口",5,false);ui.extra(connection);
  feedback=ui.text("",13,0xffffd597);ui.extra(feedback);
  TextView jump=a.label("打开开发者选项",14,a.mint);
  jump.setMinHeight(a.dp(40));jump.setOnClickListener(v->settings());ui.extra(jump);
  ui.negative("取消",null).submit(pairing?"配对并启动":"启动",v->{
   int p=pairing?MacHid.port(pair.getText().toString()):0;
   int c=MacHid.port(connection.getText().toString());
   if(pairing&&(p==0||code.length()!=6)){feedback.setText("请输入配对端口和 6 位配对码");return;}
   if((!pairing||connection.length()!=0)&&c==0){feedback.setText("请检查连接端口");return;}
   if(c!=0&&p==c){feedback.setText("连接端口和配对端口不同，请核对");return;}
   String secret=pairing?code.getText().toString():null;
   ui.dismiss();
   if(!pairing)a.prefs.edit().putBoolean(ENABLED,true).apply();
   launch(p,secret,c);
  });
  // Keep the form alive while the system pairing dialog is visible in split screen.
  int token=generation;
  ui.afterDismiss=()->{
   if(token==generation)stopDiscovery();
   if(code!=null)code.setText("");
   code=pair=connection=null;feedback=null;dialog=null;
  };
  ui.open();
  if(pairing)scan(true,token);
  scan(false,token);
 }
}
