package studio.glide.touch;

import android.app.KeyguardManager;
import android.os.SystemClock;
import android.os.UserManager;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import static studio.glide.touch.RecoveryPermission.Result;

/** Local setup only. No input from Direct, startup code or the HID worker. */
final class RecoverySetup {
 private final Main a;
 private GlideDialog panel;
 private EditText port;
 private TextView status,confirm,back,assist;
 private AdbMdns finder;
 private Attempt attempt;
 private final Runnable timeout=()->complete(true);
 RecoverySetup(Main owner){a=owner;}
 boolean showing(){return panel!=null;}
 boolean restricted(){return a.prefs.getBoolean("recoveryRestricted",false);}
 private boolean unlocked(){return !a.getSystemService(KeyguardManager.class).isDeviceLocked();}
 private boolean visible(){return a.visible&&!a.isFinishing()&&!a.isDestroyed();}
 private boolean granted(){return a.wirelessStartup.granted();}
 private boolean allowed(){
  return RecoveryPermission.allowed(visible(),showing()&&panel.isShowing()&&confirm.hasWindowFocus(),
   unlocked(),a.localMac.receiver(),a.localMac.paired(),a.active(),granted());
 }
 void open(){open(false,0);}
 void open(boolean initial,int knownPort){
  if(showing()||!visible()||!unlocked()||!a.localMac.receiver())return;
  if(!a.localMac.paired()){a.localMac.menu();return;}
  if(granted()){
   if(!initial)new GlideDialog(a,"重启恢复权限已授予").message(
    "可在接收端设置中分别开启「重启后恢复无障碍」和「Mac 远控 → 重启后开启无线调试」。关闭选项不会撤销系统权限。")
    .positive("知道了",null).open();
   return;
  }
  // A managed profile may share the package name with the device owner.
  // Never target an installation in another Android user or profile.
  if(!a.getSystemService(UserManager.class).isSystemUser()){
   new GlideDialog(a,"请在主用户下设置")
    .message("当前用户不支持本机授权。可继续手动开启无线调试和无障碍。")
    .positive("知道了",null).open();
   return;
  }
  if(a.active()){
   new GlideDialog(a,initial?"本机配对成功":"重启恢复权限")
    .message("授权时需要暂停 Wi-Fi Direct，避免触控板代替你操作。之后请在平板上确认。跳过授权仍可手动开启无线调试。")
    .negative("稍后",null).positive("暂停直连",(d,i)->{
     if(!visible()||!a.localMac.receiver())return;
     if(a.active())a.endTransport("已暂停直连，请在平板上确认");
     a.timer.post(()->open(false,knownPort));
    }).open();
   return;
  }
  a.timer.removeCallbacks(a.autoStart);
  GlideDialog ui=new GlideDialog(a,initial?"已配对 · 重启恢复权限":"重启恢复权限");
  panel=ui;
  ui.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  ui.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  ui.message("可选。通过这台平板已配对的无线调试，为 Glide 申请「修改安全系统设置」权限。权限范围较大，重启后仍有效。"+
    "\n\n仅用于你选中的恢复功能。授权后仍需单独开启相应选项。跳过后也能手动开启无线调试和无障碍。");
  port=a.localMac.input("连接端口 · 无线调试主页 IP 后的数字",5,false);
  if(knownPort!=0)port.setText(Integer.toString(knownPort));
  ui.extra(port);
  status=ui.text("正在查找本机端口，也可手动填写。",13,a.muted);ui.extra(status);
  assist=ui.text("改用手机辅助授权   ›",14,a.mint);assist.setMinHeight(a.dp(44));
  assist.setOnClickListener(v->{
   if(attempt!=null||!visible()||!unlocked()||!v.hasWindowFocus())return;
   leave();a.timer.post(a.guide::assist);
  });
  ui.extra(assist);
  ui.negative("稍后",null).submit("仅授权本机 Glide",v->start());
  back=ui.negativeButton;
  confirm=ui.primaryButton;
  confirm.setFilterTouchesWhenObscured(true);
  ui.afterDismiss=()->{if(panel==ui)clear();};
  ui.open();
  confirm.getViewTreeObserver().addOnWindowFocusChangeListener(focused->{
   if(!focused&&panel==ui&&attempt!=null)cancel();
  });
  if(knownPort!=0)status.setText("已填入本机连接端口。");
  try{
   finder=new AdbMdns(a.getApplicationContext(),AdbMdns.SERVICE_TYPE_TLS_CONNECT,
    (addr,p)->a.timer.post(()->{
     if(panel!=ui||finder==null||attempt!=null||p<1024||p>65535||port.length()!=0)return;
     port.setText(Integer.toString(p));status.setText("已找到本机连接端口。");
    }));
   finder.start();
  }catch(RuntimeException ignored){status.setText("请填写无线调试主页的连接端口。");}
 }
 private void stopScan(){
  try{if(finder!=null)finder.stop();}catch(RuntimeException ignored){}
  finder=null;
 }
 private void clear(){
  stopScan();a.timer.removeCallbacks(timeout);
  Attempt old=attempt;attempt=null;
  if(old!=null)old.close();
  panel=null;port=null;status=confirm=back=assist=null;
 }
 void leave(){
  if(panel!=null){GlideDialog ui=panel;clear();ui.dismiss();}
 }
 private void start(){
  if(attempt!=null)return;
  if(granted()){done(Result.GRANTED);return;}
  if(!allowed()){status.setText("请在已解锁的平板上暂停直连，再确认授权。");return;}
  int p=MacHid.port(port.getText().toString());
  if(p==0){status.setText("请填写无线调试主页上的连接端口。");return;}
  stopScan();
  assist.setVisibility(View.GONE);confirm.setEnabled(false);port.setEnabled(false);
  confirm.setText("正在授权…");back.setText("停止等待");
  status.setTextColor(a.muted);status.setText("正在连接本机无线调试…");
  attempt=new Attempt(p);
  a.timer.postDelayed(timeout,RecoveryPermission.TIMEOUT_MS);
  attempt.start();
 }
 private void cancel(){
  if(attempt!=null)done(granted()?Result.GRANTED:Result.CANCELLED);
 }
 private void complete(boolean timedOut){
  if(attempt!=null)done(RecoveryPermission.result(granted(),attempt.submitted,attempt.restricted,timedOut));
 }
 private void done(Result result){
  android.util.Log.i("GlideSetup","Local recovery permission: "+result);
  a.timer.removeCallbacks(timeout);
  Attempt old=attempt;attempt=null;
  if(old!=null)old.close();
  if(!showing())return;
  boolean ok=result==Result.GRANTED;
  assist.setVisibility(ok?View.GONE:View.VISIBLE);
  back.setText(ok?"完成":"返回");port.setEnabled(!ok);confirm.setEnabled(!ok);
  confirm.setText("重新尝试");status.setTextColor(ok?a.mint:0xffffd597);
  switch(result){
   case GRANTED:
    a.prefs.edit().remove("recoveryRestricted").apply();
    confirm.setVisibility(View.GONE);port.setVisibility(View.GONE);
    panel.heading.setText("已授予重启恢复权限");
    status.setText("在接收端齿轮菜单中，按需开启「重启后恢复无障碍」和「Mac 远控 → 重启后开启无线调试」。设置完成后重新开始接收。");
    a.gestureStartup.refresh();break;
   case DISCONNECTED:status.setText("未连上本机。请检查无线调试、连接端口和配对状态。");break;
   case DENIED:case RESTRICTED:
    if(result==Result.RESTRICTED)a.prefs.edit().putBoolean("recoveryRestricted",true).apply();
    panel.heading.setText("配对已保留");
    port.setVisibility(View.GONE);
    status.setText("系统未允许本机授权。无需重新配对。可在向导中选择「用手机辅助授权」，或在重启后手动开启。");
    back.setText("稍后");confirm.setText("查看设置向导");
    confirm.setOnClickListener(v->{leave();a.timer.post(()->a.guide.open(SetupGuide.RECOVERY));});
    break;
   case TIMEOUT:status.setText("授权超时，尚未确认权限。请检查本机连接端口。");break;
   case CANCELLED:status.setText("已停止等待。已提交的系统请求可能生效，请重新打开此页检查权限。");break;
  }
 }

 private final class Attempt extends Thread {
  final int localPort;
  final RecoveryPermission consent=new RecoveryPermission(SystemClock.elapsedRealtime());
  private final CountDownLatch checked=new CountDownLatch(1);
  private volatile boolean proceed,closed,submitted,restricted;
  private volatile LocalPad.Identity client;
  Attempt(int p){super("Glide recovery setup");localPort=p;}
  void close(){
   closed=true;consent.cancel();interrupt();checked.countDown();
   LocalPad.Identity current=client;
   if(current!=null)new Thread(()->LocalPad.disconnect(current),"Glide setup release").start();
  }
  @Override public void run(){
   try{
    LocalPad.Identity adb=new LocalPad.Identity();client=adb;
    if(closed||!adb.connectLocal(localPort)||closed)return;
    a.timer.post(()->{
     proceed=consent.consume(SystemClock.elapsedRealtime(),attempt==this&&!closed&&allowed());
     checked.countDown();
    });
    checked.await();
    if(!proceed||closed)return;
    // Only the installed application's own ID, never an intent, text field or network value.
    String self=a.getPackageName();
    if(!self.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))return;
    if(closed||granted())return;
    try(AdbStream reply=adb.openStream("exec:/system/bin/pm grant --user 0 "+self+
        " android.permission.WRITE_SECURE_SETTINGS")){
     submitted=true;
     // LibADB can defer stream closure until output is drained. Classify
     // policy errors in memory only. Only the OS can confirm a grant.
     byte[] response=new byte[4096];
     int n=0;
     while(!closed&&!reply.isClosed()&&!granted()&&n<response.length){
      if(reply.available()==0){sleep(50);continue;}
      int len=reply.read(response,n,response.length-n);
      if(len<=0)break;
      n+=len;
      restricted=RecoveryPermission.restricted(new String(response,0,n,StandardCharsets.UTF_8));
      if(restricted)break;
     }
     for(int i=0;i<8&&!closed&&!granted();i++)sleep(80);
    }
   }catch(Exception|LinkageError ignored){
    // Report a verified outcome only. Never log ADB messages or credentials.
   }finally{
    LocalPad.Identity current=client;client=null;
    if(current!=null)LocalPad.disconnect(current);
    if(!closed)a.timer.post(()->{if(attempt==this)complete(false);});
   }
  }
 }
}
