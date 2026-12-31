package studio.glide.touch;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import static android.Manifest.permission.*;
import static studio.glide.touch.SetupSteps.Step;

/** Receiver-side walkthrough. State checks never request a permission or
 * change a switch. An action always originates from a visible button. */
final class SetupGuide {
 static final int BASIC=0,MAC=1,RECOVERY=2,NEARBY_REQUEST=39;
 private static final String CLEANUP_PENDING="phoneSetupCleanup";
 private final Main a;
 private GlideDialog ui;
 private Runnable action;
 private int page,computer;
 private TabletHelp phone=TabletHelp.NONE;
 private boolean asked,deferred;
 private String previous;
 private final Runnable tick=this::update;
 SetupGuide(Main a){this.a=a;}
 boolean showing(){return ui!=null&&ui.isShowing();}
 void deferAuto(){deferred=true;}
 private boolean valid(){return a.receive&&a.mode==Main.WIFI&&a.visible&&!a.isFinishing()&&!a.isDestroyed();}
 void open(int tab){
  if(!valid())return;
  if(showing()){select(tab);return;}
  deferred=false;
  GlideDialog panel=new GlideDialog(a,"设置向导");
  ui=panel;
  panel.negative("关闭",null).submit("继续",v->{
   if(!valid()||!showing()||!v.hasWindowFocus())return;
   String last=previous;
   update();
   if(last!=null&&last.equals(previous)&&action!=null)action.run();
  });
  panel.negativeButton.setOnClickListener(v->{
   if(phone==TabletHelp.CLEANUP)panel.dismiss();
   else if(phone!=TabletHelp.NONE)showPhone(phone.cancel());
   else if(computer>0){computer--;update();}
   else panel.dismiss();
  });
  panel.afterDismiss=()->{
   if(ui!=panel)return;
   a.timer.removeCallbacks(tick);ui=null;action=null;previous=null;
   if(phone.needsCleanup()&&valid())a.note("请恢复临时改动，在无线调试中忘记 GlidePhone@setup");
   phone=TabletHelp.NONE;
   if(deferred&&valid()&&!a.active())a.scheduleAuto();
   deferred=false;
  };
  panel.open();
  ScrollView scroll=(ScrollView)panel.body.getParent();
  scroll.setScrollbarFadingEnabled(false);
  scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->hint(panel,scroll));
  panel.getWindow().getDecorView().getViewTreeObserver().addOnWindowFocusChangeListener(focus->{
   if(ui!=panel)return;
   a.timer.removeCallbacks(tick);
   if(focus)a.timer.post(tick);
  });
  select(tab);
 }
 void close(){if(ui!=null)ui.dismiss();}
 void assist(){
  open(RECOVERY);
  if(showing()&&phone==TabletHelp.NONE&&TabletHelp.available(a.localMac.receiver(),
    a.getSystemService(android.os.UserManager.class).isSystemUser(),a.wirelessStartup.granted()))
   showPhone(TabletHelp.PREPARE);
 }
 private void hint(GlideDialog panel,ScrollView scroll){
  if(panel!=ui||!showing())return;
  String title=phone!=TabletHelp.NONE?"手机辅助授权":computer>0?"电脑授权":"设置向导";
  if(scroll.canScrollVertically(1))title+="   ·   上滑查看更多";
  if(!title.contentEquals(panel.heading.getText()))panel.heading.setText(title);
 }
 void update(){
  a.timer.removeCallbacks(tick);
  if(!valid()||!showing())return;
  SetupSteps s=read();
  boolean granted=a.wirelessStartup.granted();
  if(granted)computer=0;
  phone=phone.review(s.active,granted);
  Step step=page==BASIC?s.basic():s.mac();
  String state=page+"/"+computer+"/"+phone+"/"+step+"/"+asked+"/"+s.paired+"/"+s.enabled+"/"+s.wireless+
   "/"+s.accessibility+"/"+s.active+"/"+granted+"/"+a.gestureStartup.enabled()+"/"+
   a.wirelessStartup.enabled()+"/"+a.recoverySetup.restricted()+"/"+a.autoTarget();
  if(!state.equals(previous)){
   previous=state;
   ui.body.removeAllViews();action=null;
   ui.negativeButton.setText(computer>1?"上一步":computer==1?"返回":"关闭");
   ui.negativeButton.setVisibility(View.VISIBLE);
   ui.setCanceledOnTouchOutside(!phone.needsCleanup());
   if(computer==0&&phone==TabletHelp.NONE)tabs();
   if(phone!=TabletHelp.NONE)phoneHelp(s,granted);
   else if(computer>0)computerHelp();
   else if(page==RECOVERY)recovery(s,granted);
   else display(step,s);
   GlideDialog current=ui;
   ui.body.post(()->{
    if(ui!=current||!showing())return;
    ScrollView scroll=(ScrollView)ui.body.getParent();
    scroll.scrollTo(0,0);hint(ui,scroll);
   });
  }
  if(ui.getWindow().getDecorView().hasWindowFocus())a.timer.postDelayed(tick,1000);
 }
 private SetupSteps read(){
  SetupSteps s=new SetupSteps();
  s.supported=a.localMac.receiver();
  WifiManager manager=a.getApplicationContext().getSystemService(WifiManager.class);
  s.wifi=manager!=null&&manager.isWifiEnabled();
  s.location=a.getSystemService(android.location.LocationManager.class).isLocationEnabled();
  s.nearby=a.checkSelfPermission(Build.VERSION.SDK_INT>=33?NEARBY_WIFI_DEVICES:ACCESS_FINE_LOCATION)==0;
  s.accessibility=a.canControl();s.active=a.active();s.linked=a.linked();
  s.preview=s.linked&&a.direct.preview;
  s.trusted=s.linked&&(a.direct.returning||a.direct.remember);
  s.offered=s.linked&&a.direct.macOffered;
  s.enabled=a.localMac.enabled();s.paired=a.localMac.paired();
  s.busy=a.localMac.busy();s.ready=a.localMac.ready;s.error=!a.localMac.detail.isEmpty();
  if(page!=BASIC&&s.supported){
   s.network=a.wirelessStartup.hasWifi();
   s.wireless=a.wirelessStartup.wireless();
  }
  return s;
 }
 private void select(int tab){
  phone=TabletHelp.resume(a.prefs.getBoolean(CLEANUP_PENDING,false));
  page=phone==TabletHelp.NONE?tab:RECOVERY;
  computer=0;previous=null;update();
 }
 private void tabs(){
  LinearLayout tabs=a.row(false);tabs.setBackground(a.box(a.panel,18));
  tabs.setPadding(a.dp(3),a.dp(3),a.dp(3),a.dp(3));
  String[] titles={"连接手机","Mac 远控","重启恢复"};
  for(int i=0;i<titles.length;i++){
   final int index=i;
   TextView cell=a.label(titles[i],13,i==page?a.mint:a.muted);
   if(i==page)cell.setBackground(a.box(0xff25443f,16));
   cell.setSelected(i==page);cell.setOnClickListener(v->select(index));
   a.add(tabs,cell,0,-1,1);
  }
  a.add(ui.body,tabs,-1,44,0);a.gap(ui.body,18);
 }
 private void explain(String title,String text){
  a.add(ui.body,ui.text(title,17,a.white),-1,-2,0);a.gap(ui.body,7);
  ui.message(text);
 }
 private void primary(String text,Runnable next){ui.primaryButton.setText(text);action=next;}
 private void finish(String text){
  ui.negativeButton.setVisibility(View.GONE);
  primary(text,this::close);
 }
 private void option(String text,Runnable next){
  TextView v=ui.text(text+"   ›",14,a.mint);v.setMinHeight(a.dp(44));
  v.setOnClickListener(b->{if(valid()&&showing())next.run();});ui.extra(v);
 }
 private void settings(String name,String fallback){
  try{a.startActivity(new Intent(name));}catch(RuntimeException unavailable){a.note(fallback);}
 }
 private void start(){
  if(!valid()||a.active())return;
  deferred=false;
  a.startTransport();
  update();
 }
 private void developerHelp(){
  new GlideDialog(a,"找不到开发者选项？")
   .message("打开「关于设备 → 版本」，连续点 7 次「版本号 / Build number」。若系统要求，请在平板上验证身份。返回 Glide 再点「打开开发者选项」。")
   .negative("返回",null)
   .positive("关于设备",(d,i)->settings(Settings.ACTION_DEVICE_INFO_SETTINGS,"请在系统设置中打开关于设备")).open();
 }
 private void display(Step step,SetupSteps s){
  switch(step){
   case WIFI:case NETWORK:
    explain(step==Step.WIFI?"打开平板 Wi-Fi":"连接可信的 Wi-Fi",
     page==BASIC?"手机和平板都需要打开 Wi-Fi。直连不要求接入同一路由器。":"无线调试需要平板连接可信的 Wi-Fi。完成后返回 Glide。");
    primary("打开 Wi-Fi 设置",()->settings(Settings.ACTION_WIFI_SETTINGS,"请在设置中打开 Wi-Fi"));break;
   case LOCATION:
    explain("打开系统定位","这台平板需要开启定位开关才能搜索附近设备。完成后返回 Glide。");
    primary("前往定位设置",()->settings(Settings.ACTION_LOCATION_SOURCE_SETTINGS,"请在设置中打开定位"));break;
   case NEARBY:
    String what=Build.VERSION.SDK_INT>=33?"附近设备":"精确位置";
    explain("允许访问"+what,"用于发现手机并建立 Wi-Fi 直连。"+(asked?"若没有系统弹窗，请到「权限」中允许访问。":"请在系统弹窗中点「允许」。"));
    primary(asked?"打开应用设置":"申请权限",()->{
     if(asked){
      try{a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName())));}
      catch(RuntimeException e){a.note("请在系统的应用设置中允许访问"+what);}
     }else{
      asked=true;
      a.requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{NEARBY_WIFI_DEVICES}:
       new String[]{ACCESS_COARSE_LOCATION,ACCESS_FINE_LOCATION},NEARBY_REQUEST);
     }
    });break;
   case ACCESSIBILITY:
    explain("允许手机控制这台平板","在「已下载的应用 / Downloaded apps」中打开「Glide · Wi-Fi 触控」，确认后返回。无需开启快捷方式。"+
     "\n\n这会允许已授权的手机点击、滑动和切换应用。Glide 不读取窗口内容。");
    primary("去开启无障碍",()->a.openGesturePage(false));break;
   case PREVIEW:case TRUST:
    explain(s.preview?"当前只能预览":"请记住这台手机","结束连接再重新配对。两端配对码一致时，勾选「记住设备」并允许控制。");
    primary("停止本次连接",()->a.endTransport("请重新连接并允许控制"));break;
   case START:
    explain("让手机找到平板","点下方按钮，再到手机的「齿轮 → 触控板 → Wi-Fi Direct」搜索接收端。两边显示的码一致时，在平板勾选记住设备并允许控制。");
    if(!a.transportMessage.isEmpty())ui.extra(ui.text(a.transportMessage,13,a.muted));
    primary("开始接收",this::start);break;
   case WAIT:
    explain("等待手机连接","手机打开 Glide，选「触控板 → Wi-Fi Direct」。如未自动连接，点「搜索接收端」并选中平板。");
    finish("返回接收页");break;
   case CONNECTED:
    explain("手机已连接","默认单指移动光标、轻点单击、双指滚动。打开「单指刷视频」后，单指滚动，双指移动光标。控制平板无需无线调试或电脑授权。");
    option("可选 · 设置 Mac 远控",()->select(MAC));finish("完成");break;
   case UNSUPPORTED:
    explain("本机不支持无线调试","Wi-Fi 远控 Mac 需要 Android 11 或更高版本。仍可用手机控制平板。");
    primary("连接手机",()->select(BASIC));break;
   case UPDATE:
    explain("手机未提供 Mac 手势","请确认手机运行 Android 10 或更高版本，两端使用同一版 Glide。普通触控仍可使用，无需重复配对。");
    primary("返回连接",()->select(BASIC));break;
   case DEBUG:
    explain("打开无线调试","在「开发者选项 / Developer options」中找到「无线调试 / Wireless debugging」。仅信任自己的网络，打开后返回 Glide。"+
     (s.paired?"\n\n已记住本机，无需再次输入配对码。":"\n\n下一步只在平板上操作，不用连接电脑。"));
    option("找不到开发者选项？",this::developerHelp);
    if(!s.paired)option("无线调试已开，填写配对信息",()->a.localMac.form(true));
    else option("无线调试已开，检查连接",a.localMac::menu);
    primary("打开开发者选项",a.localMac::settings);break;
   case PAIR:
    explain("将 Glide 与本机配对","把 Glide 与系统设置分屏，在「无线调试」中选「使用配对码配对设备」。保持弹窗打开，在 Glide 填入弹窗端口和 6 位码。"+
     "\n\n连接端口可留空。它来自无线调试主页，和弹窗端口不同。");
    if(s.wireless<0)option("找不到开发者选项？",this::developerHelp);
    primary("填写配对信息",()->a.localMac.form(true));break;
   case ENABLE:case FIX:
    explain(step==Step.ENABLE?"开启 Mac 远控":"检查本机连接",step==Step.ENABLE?"平板已配对。点下方按钮，在 Mac 远控中选择「开启」。":
     "请检查无线调试是否开启，再点「重新启动」。仅在本机配对已失效时重新配对。");
    primary("打开 Mac 远控",a.localMac::menu);break;
   case STARTING:
    explain("正在准备触控板","请保持平板解锁，等待系统识别触控板。若长时间未就绪，可在 Mac 远控中检查连接端口。");
    primary("查看状态",a.localMac::menu);break;
   case READY:
    explain("可以远控 Mac 了","① 手机齿轮中开启 Wi-Fi 的「Mac 远控」。\n② 平板进入 OPPO「远程控制电脑」，连接 Mac 并保持全屏。无需打开虚拟鼠标。");
    option("可选 · 设置重启恢复",()->select(RECOVERY));finish("完成");break;
  }
 }
 private void recovery(SetupSteps s,boolean granted){
  if(!granted){
   boolean blocked=a.recoverySetup.restricted();
   explain(blocked?"平板未允许本机授权":"重启后怎么继续用？",
    (blocked?"已保留本机配对。":"")+"可手动补开缺少的项目。只有自动恢复需要额外的系统权限。");
   boolean owner=a.getSystemService(android.os.UserManager.class).isSystemUser();
   if(TabletHelp.available(s.supported,owner,granted))
    option("用手机辅助授权",()->showPhone(TabletHelp.PREPARE));
   if(!s.accessibility)option("开启 Glide · Wi-Fi 触控",()->select(BASIC));
   else ui.extra(ui.text("✓  无障碍服务已连接",14,a.mint));
   if(s.paired&&s.enabled){
    if(s.wireless==1)ui.extra(ui.text("✓  无线调试已开启",14,a.mint));
    else option("打开开发者选项 → 无线调试",a.localMac::settings);
   }
   if(s.supported&&!blocked&&owner){
    if(s.paired&&s.wireless!=0)option("尝试在平板上授权",a.recoverySetup::open);
    else option(s.paired?"开启无线调试后尝试本机授权":"先配对本机，再尝试授权",()->select(MAC));
   }
   if(owner)option("用电脑一次性授权 · 操作说明",()->{computer=1;update();});
   if(owner&&blocked&&s.paired&&s.supported)option("重新尝试本机授权",a.recoverySetup::open);
   primary("手动使用",()->select(s.paired&&s.enabled?MAC:BASIC));
   return;
  }
  boolean gesture=a.gestureStartup.enabled(),wireless=a.wirelessStartup.enabled();
  explain("已获得重启恢复权限",gesture&&wireless?"正常重启后解锁平板，从桌面打开 Glide，保持在 Wi-Fi 接收端即可。":
   "按需开启下方选项。两项相互独立。关闭选项不会撤销系统权限。");
  if(!s.accessibility)option("无障碍未连接，去检查",()->select(BASIC));
  if(s.paired&&s.enabled&&s.wireless==0)option("无线调试已关闭，去开启",a.localMac::settings);
  option("重启后恢复无障碍  ·  "+(gesture?"已开启":"未开启"),a.gestureStartup::configure);
  if(s.paired&&s.enabled)option("重启后开启无线调试  ·  "+(wireless?"已开启":"未开启"),a.wirelessStartup::configure);
  else if(s.supported)option("先设置 Mac 远控，再恢复无线调试",()->select(MAC));
  if(s.active&&(!gesture||s.paired&&s.enabled&&!wireless)){
   ui.extra(ui.text("部分更改需先暂停直连，设置后可重新开始接收。",13,a.muted));
   primary("暂停直连",()->a.endTransport("已暂停直连"));return;
  }
  if(!s.active&&s.basic()==Step.START)primary("开始接收",this::start);
  else finish("完成");
 }
 private void showPhone(TabletHelp next){
  if(next.needsCleanup()&&!phone.needsCleanup())a.prefs.edit().putBoolean(CLEANUP_PENDING,true).apply();
  phone=next;update();
 }
 private void phoneHelp(SetupSteps s,boolean granted){
  ui.negativeButton.setText(phone==TabletHelp.PREPARE?"返回":phone==TabletHelp.CLEANUP?"稍后":"取消并清理");
  switch(phone){
   case PREPARE:
    explain("1 / 4   准备自己的两台设备",
     "可选。两端需 Android 11 或更高版本，平板使用主用户。手机会临时获得平板调试权限，为平板 Glide 申请「修改安全系统设置」。权限范围较大，重启后仍有效。"+
     "\n\n请暂停两端直连，连接同一可信 Wi-Fi。手机打开 Glide，选择「触控板 → Wi-Fi Direct」，点齿轮里的「手机辅助授权」。");
    option("打开 Wi-Fi 设置",()->settings(Settings.ACTION_WIFI_SETTINGS,"请在设置中连接可信 Wi-Fi"));
    primary(s.active?"暂停直连并继续":"下一步",()->{
     if(a.active()){a.endTransport("手机辅助授权期间已暂停直连");deferred=true;}
     showPhone(TabletHelp.ADDRESS);
    });break;
   case ADDRESS:
    explain("2 / 4   填写平板连接地址",
     "在平板「开发者选项 / Developer options」打开「无线调试 / Wireless debugging」。只允许自己信任的网络。"+
     "\n\n在手机填写平板无线调试主页的 IPv4 地址和连接端口。冒号前是地址，后面是端口。填好后回到这一步。");
    option("打开开发者选项",a.localMac::settings);
    option("找不到开发者选项？",this::developerHelp);
    primary("已填地址，下一步",()->showPhone(TabletHelp.PAIR));break;
   case PAIR:
    explain("3 / 4   配对并确认授权",
     "在平板无线调试页点「使用配对码配对设备」，保持弹窗打开。在手机输入弹窗中的配对端口和 6 位码，点配对。配对端口与主页连接端口不同。切勿把码发给他人。"+
     "\n\n在手机核对平板地址，仅在确认无误后点「仅授权平板 Glide」。完成或取消都请回来清理。");
    option("打开开发者选项",a.localMac::settings);
    option("系统拒绝授权怎么办？",this::restrictedHelp);
    option("返回核对地址",()->showPhone(TabletHelp.ADDRESS));
    primary("下一步，清理配对",()->showPhone(TabletHelp.CLEANUP));break;
   case CLEANUP:
    explain("4 / 4   恢复设置，移除临时配对",
     "如改过系统优化，请立即恢复原状。进入平板「开发者选项 → 无线调试 → 已配对的设备」，仅点 GlidePhone@setup 旁的齿轮，选「忘记 / Forget」。保留 Glide@localhost 和其他设备。"+
     "\n\n如果列表为空，请重新进入确认。平时不用无线调试可关闭它。完成后回到这里，平板会核对实际权限。");
    ui.extra(ui.text(granted?"✓  已获权限，请完成清理":"平板目前未获权限",14,granted?a.mint:a.muted));
    option("打开开发者选项",a.localMac::settings);
    if(!granted){
     option("系统拒绝授权怎么办？",this::restrictedHelp);
     if(!s.active)option("继续配对",()->showPhone(TabletHelp.PAIR));
    }
    primary("已清理，检查权限",()->{
     boolean ok=a.wirelessStartup.granted();
     a.prefs.edit().remove(CLEANUP_PENDING).apply();
     if(ok){
      a.prefs.edit().remove("recoveryRestricted").apply();
      a.gestureStartup.refresh();
     }else a.note("平板尚未获得权限，可继续手动使用");
     select(RECOVERY);
    });break;
  }
 }
 private void restrictedHelp(){
  new GlideDialog(a,"手机提示系统拒绝授权")
   .message("请优先使用手动恢复。受管理的设备请联系管理员。\n\n在测试的 OPPO Pad Mini 上，首次申请被拒绝。若是自己的平板，且愿意临时放宽全机限制，可在英文开发者选项的 Autofill 上方临时打开「Disable system optimization」。这可能增加耗电，请只连接信任的设备。"+
    "\n\n保持手机授权页在前台，用同一配对再确认一次。无论结果如何，立即把开关恢复原状，再移除临时配对。找不到开关时请勿改动其他设置。")
   .positive("返回向导",null).open();
 }
 private void computerHelp(){
  if(computer==1){
   explain("1 / 3   准备电脑和数据线","仅在信任此安装包和电脑时操作。「修改安全系统设置」权限范围较大，重启后仍生效。"+
    "\n\n在电脑上从 Android 开发者官网下载 SDK Platform-Tools，解压并在 platform-tools 文件夹中打开终端。只连接这台平板。");
   option("查看官方下载页",()->{
    try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://developer.android.com/tools/releases/platform-tools")));}
    catch(RuntimeException e){a.note("请在电脑上搜索 Android SDK Platform-Tools");}
   });
   primary("下一步",()->{computer=2;update();});
  }else if(computer==2){
   explain("2 / 3   平板允许调试","打开开发者选项中的 USB 调试。用数据线连接电脑，仅在平板上确认自己电脑的调试请求。"+
    "\n\n在终端运行下方命令。只有一台设备且状态为 device 时继续。若显示 unauthorized，请解锁平板确认。");
   command("devices");
   option("打开开发者选项",a.localMac::settings);
   option("找不到开发者选项？",this::developerHelp);
   primary("已连接",()->{computer=3;update();});
  }else{
   explain("3 / 3   给这台平板授权","在电脑终端执行下方命令。回到此页后 Glide 会检查权限。若系统拒绝，返回「重启恢复」选择手动使用。");
   command("shell pm grant --user 0 "+a.getPackageName()+" android.permission.WRITE_SECURE_SETTINGS");
   ui.extra(ui.text("操作完成后，若平时不用 USB 调试，请将它关闭。",13,a.muted));
   primary("检查权限",()->{
    if(!a.wirelessStartup.granted())a.note("尚未获得权限，可手动使用");
    select(RECOVERY);
   });
  }
 }
 private void command(String args){
  TextView t=ui.text("./adb "+args,13,a.white);
  t.setTypeface(Typeface.MONOSPACE);t.setTextIsSelectable(true);
  t.setBackground(a.box(a.panel,12));int p=a.dp(12);t.setPadding(p,p,p,p);
  ui.extra(t);
  ui.extra(ui.text("适用于 macOS 终端和 Windows PowerShell",12,a.muted));
 }
}
