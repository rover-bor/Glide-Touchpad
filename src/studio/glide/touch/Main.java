package studio.glide.touch;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static android.bluetooth.BluetoothProfile.*;
import static android.view.ViewGroup.LayoutParams.*;
import static android.Manifest.permission.*;
import java.util.*;
import java.io.*;

public class Main extends Activity {
 final int bg=0xff0e1319, panel=0xff192129, mint=0xff83f5cf, white=0xffeef5f8, muted=0xffa4b5c2;
 BluetoothAdapter bt;
 BluetoothHidDevice hid;
 BluetoothDevice host,pending;
 boolean ready,opening,registering,boot,visible;
 String status="连接设备";
 TextView link,diag;
 int sent,failedReports,gestures;
 int mode;
 static final int BT=0,WIFI=1,USB=2;
 final String[] modesList={"蓝牙","Wi-Fi Direct","USB 直连"};
 Direct direct;
 boolean wifiPaused,returningToPad;
 String pausedPeer;
 final ReturnTap returnTap=new ReturnTap();
 int inputEpoch;
 final WifiMac localMac=new WifiMac(this);
 final WirelessStartup wirelessStartup=new WirelessStartup(this);
 final GestureStartup gestureStartup=new GestureStartup(this);
 final RecoverySetup recoverySetup=new RecoverySetup(this);
 final PhoneSetup phoneSetup=new PhoneSetup(this);
 final SetupGuide guide=new SetupGuide(this);
 boolean wifiMac(){return mode==WIFI&&!receive&&prefs.getBoolean("wifiMac",false);}
 boolean wifiMacReady(){return receive&&mode==WIFI&&localMac.enabled()&&localMac.ready;}
 void wifiMacInput(int frame){
  CursorService service=CursorService.running;
  if(wifiMacReady()&&service!=null&&service.session==direct&&service.desktop()&&localMac.worker!=null)
   localMac.worker.input(frame);
 }
 void wifiMacReset(){localMac.reset();}
 void wifiMacChanged(){if(mode==WIFI&&!receive)updateTransport();}
 Cable cable;
 CursorService.Pointer demo;
 CheckPage check;
 String transportMessage="";
 TextView hand;
 boolean active(){return direct!=null||cable!=null;}
 boolean linked(){return mode==BT?host!=null&&ready:mode==WIFI?direct!=null&&direct.connected:cable!=null&&cable.connected;}
 void transportState(String detail){
  transportMessage=detail;
  if(receive&&mode==WIFI&&linked())localMac.session();
  android.util.Log.i("GlideDirect",detail.startsWith("请核对")?"verification":detail);
  updateTransport();
 }
 void updateTransport(){
  if(mode==BT)return;
  String prompt=mode==WIFI?"搜索接收端":"选择 USB 设备";
  if(receive){
   receiverStatus.setText(transportMessage.isEmpty()?(mode==USB?"等待手机通过 USB 注册鼠标":"等待建立直连"):transportMessage);
   if(mode==WIFI){
    action.setText(active()?"停止 Wi-Fi Direct":"开始接收");
    hand.setText(gestureStartup.restoring()?"3 秒后恢复无障碍 · 点此取消":canControl()?"✓  无障碍已开启 · 管理":"开启无障碍，控制其他应用  ›");
    boolean preview=direct!=null&&direct.preview&&direct.connected;
    hand.setVisibility(!active()||preview?View.VISIBLE:View.GONE);
    hand.setTextColor(canControl()?mint:0xffffd597);
    hand.setBackground(box(canControl()?0xff223438:0xff3c3025,16));
    demo.setVisibility(direct!=null&&direct.preview&&direct.connected?View.VISIBLE:View.GONE);
   }
  }else{
   link.setText(active()?(linked()?"断开连接":"取消连接"):prompt);
   link.setBackground(box(linked()?0xff22443f:mint,24));link.setTextColor(linked()?mint:bg);
   if(wifiMac()&&linked()){
    diag.setText(direct.macReady()?"Mac 远控已就绪 · OPPO 远程桌面":"等待平板就绪 · 请让 OPPO 远程桌面保持全屏");
    return;
   }
   diag.setText(transportMessage.isEmpty()?(mode==USB?"触控板端需开启 OTG，使用 USB 数据线":"请先在接收端点「开始接收」"):transportMessage);
  }
 }
 void endTransport(String reason){endTransport(reason,false,false);}
 void endTransport(String reason,boolean keepFocus,boolean retrySender){
  // Old socket EOF can arrive just after onStart. Keep only an unsent tap
  // during auto-retry to that same peer, without extending its deadline.
  if(!retrySender)returnTap.clear();
  if(dragCheck!=null)dragCheck.stop();
  timer.removeCallbacks(pauseReceiver);
  if(receive&&mode==WIFI){
   if(keepFocus)localMac.releaseWorker();else localMac.stop();
  }
  if(direct!=null){direct.close();direct=null;}
  if(cable!=null){cable.close();cable=null;}
  transportState(reason);
  if(visible&&!receive&&settings!=null&&!settings.isShowing()&&!reason.isEmpty())note(reason);
 }
 void changeMode(int m){
  if(mode==m)return;
  guide.close();phoneSetup.leave();
  recoverySetup.leave();
  wirelessStartup.cancel();gestureStartup.cancel();
  awaitingService=false;
  if(!receive)release();
  menuRequested=pairing=false;resumeTarget=null;
  if(mode==BT){
   if(receive)stopService(new Intent(this,Link.class));
   else{if(host!=null&&hid!=null)hid.disconnect(host);clear();}
  }else endTransport("");
  mode=m;transportMessage="";prefs.edit().putInt("mode",mode).apply();render();
  if(!receive&&mode==BT)init();
  scheduleAuto();
 }
 void addTransports(LinearLayout root){
  LinearLayout group=row(false);group.setBackground(box(0xff101a22,20));group.setPadding(dp(3),dp(3),dp(3),dp(3));
  for(int i=0;i<3;i++){
   final int tab=i;
   TextView b=label(modesList[i],13,i==mode?mint:muted);
   b.setSelected(i==mode);
   if(i==mode)b.setBackground(box(0xff22443f,18));b.setOnClickListener(v->changeMode(tab));
   add(group,b,0,-1,i==1?1.45f:1);
  }
  gap(root,8);add(root,group,-1,46,0);
 }
 boolean awaitingService,previewAfterPermission;
 boolean canControl(){return CursorService.running!=null;}
 void openGesturePage(boolean resume){
  if(active())endTransport("已结束预览，开启后请重新连接");
  awaitingService=resume;
  Intent downloaded=new Intent("oplus.intent.action.settings.ACCESSIBILITY_DOWNLOAD").setPackage("com.android.settings");
  try{startActivity(downloaded);}
  catch(ActivityNotFoundException|SecurityException e){
   try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
   catch(Exception unavailable){awaitingService=false;note("请前往系统设置 → 无障碍 → 已下载的应用");}
  }
 }
 void gesturesSettings(){
  if(gestureStartup.restoring())gestureStartup.interrupt();
  else gesturePrompt(false);
 }
 void gesturePrompt(boolean begin){
  boolean on=canControl();
  boolean preview=direct!=null&&direct.preview;
  GlideDialog ui=new GlideDialog(this,on?"Wi-Fi 触控已就绪":"控制其他应用需要无障碍权限")
   .message((on?"你已开启「Glide · Wi-Fi 触控」。":(preview?"本次连接只能在 Glide 内预览。开启前会结束本次预览。\n\n":"")+
      "在「已下载的应用 / Downloaded apps」选择「Glide · Wi-Fi 触控」，手动打开服务并返回。无需开启快捷方式。")+
      "\n\n连接已授权的触控板后，对方可在本机点击、滚动、拖动、返回、回到桌面、打开最近任务和切换应用。Glide 不请求读取窗口内容。要结束控制，请返回 Glide 点「停止 Wi-Fi Direct」或锁屏。")
   .negative("取消",null)
   .positive(on?"管理服务":"去开启",(d,i)->openGesturePage(!on&&(begin||preview)));
  if(begin&&!on)ui.alternate("仅预览",(d,i)->beginTransport(true));
  ui.open();
 }
 void startTransport(){beginTransport(false);}
 void beginTransport(boolean previewOnly){beginTransport(previewOnly,null);}
 void beginTransport(boolean previewOnly,String target){
  if(recoverySetup.showing()||phoneSetup.showing()||localMac.dialog!=null)return;
  if(target==null&&gestureStartup.restoring())gestureStartup.interrupt();
  timer.removeCallbacks(autoStart);
  if(active()){endTransport("连接已停止");return;}
  if(mode==BT){if(receive)receiverMenu();else if(host==null)connectMenu();return;}
  if(mode==USB){
   if(receive)return;
   cable=new Cable(this);transportState("选择设备并允许 USB 访问");cable.start();return;
  }
  if(receive&&!previewOnly&&!canControl()){
   if(target!=null){transportState("自动连接需要先开启手势服务");return;}
   gesturePrompt(true);return;
  }
  String permission=Build.VERSION.SDK_INT>=33?NEARBY_WIFI_DEVICES:ACCESS_FINE_LOCATION;
  if(checkSelfPermission(permission)!=0){
   if(target!=null){transportState("自动连接需要附近设备权限，请先手动连接");return;}
   previewAfterPermission=previewOnly;
   requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{permission}:new String[]{ACCESS_COARSE_LOCATION,permission},8);return;
  }
  WifiManager wifi=getApplicationContext().getSystemService(WifiManager.class);
  if(wifi==null||!wifi.isWifiEnabled()){transportState("请打开 Wi-Fi 后重试");return;}
  if(!getSystemService(android.location.LocationManager.class).isLocationEnabled()){
   transportState("请打开系统定位开关后重试");return;
  }
  if(receive)localMac.watch(!previewOnly&&localMac.eligible(target));
  direct=new Direct(this,previewOnly,target);transportState("准备 Wi-Fi Direct…");direct.start();
 }

 void stats(){
  if(receive)return;
  if(mode!=BT){updateTransport();return;}
  String info=!ready?"鼠标服务未就绪":host==null?"等待蓝牙鼠标连接":(boot?"Boot":"HID")+" · 触摸 "+gestures+" · 已提交 "+sent+" · 失败 "+failedReports;
  if(macRemote())info=(boot?"Boot 模式不支持 Mac 手势":"Mac 远控")+" · "+info;
  syncLink();diag.setText(info);
  diag.setTextColor(failedReports>0?0xffffb380:muted);
  android.util.Log.i("GlideHID",info);
 }
 DragCheck dragCheck;
 void testPointer(){
  if(wifiMac()){note("请在 OPPO 远控全屏中滑动测试");return;}
  if(!linked()){note("请先建立连接");return;}
  if(mode==WIFI){new DragCheck(this);return;}
  movePointer();
 }
 void movePointer(){
  int targetMode=mode,epoch=inputEpoch;
  Direct session=direct;
  BluetoothDevice target=host;
  for(int i=0;i<64;i++){
   final int step=i;
   timer.postDelayed(()->{
    if(epoch!=inputEpoch)return;
    if(!receive&&visible&&mode==targetMode&&direct==session&&linked()&&host==target&&pad.count==0&&(held|drag|pulse)==0)
     send(step<16||step>=48?10:-10,0,0);
    if(step==63)stats();
   },i*22);
  }
 }
 Pad pad;
 SharedPreferences prefs,trustedPads,trustedReceivers;
 float scale;
 int speed,held,drag,pulse;
 Handler timer=new Handler(Looper.getMainLooper());
 int dp(float n){return Math.round(n*scale);}
 GradientDrawable box(int color,int radius){
  GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
 }
 LinearLayout row(boolean vertical){
  LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;
 }
 TextView label(String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
  t.setGravity(Gravity.CENTER);t.setSingleLine();t.setTypeface(Typeface.create("sans-serif-medium",0));return t;
 }
 void add(LinearLayout l,View v,int w,int h,float weight){
  l.addView(v,new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h,weight));
 }
 void gap(LinearLayout l,int n){add(l,new Space(this),n,n,0);}
 void note(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void state(String s){status=s;link.setText(host==null?s:"●  "+name(host));link.setBackground(box(host==null?mint:0xff22443f,24));link.setTextColor(host==null?bg:mint);}
 String name(BluetoothDevice d){try{String n=d.getName();return n==null?d.getAddress():n;}catch(SecurityException e){return "蓝牙设备";}}
 public void onCreate(Bundle b){
  super.onCreate(b);
  scale=getResources().getDisplayMetrics().density;
  trustedPads=getSharedPreferences("trusted_wifi_pads",MODE_PRIVATE);
  trustedReceivers=getSharedPreferences("trusted_wifi_receivers",MODE_PRIVATE);
  new Thread(PhoneGrant::discardOrphan,"Glide temporary key cleanup").start();
  prefs=getPreferences(0);speed=prefs.getInt("speed",100);
  bt=getSystemService(BluetoothManager.class).getAdapter();
  mode=prefs.getInt("mode",BT);
  receive=prefs.getBoolean("receive",getResources().getConfiguration().smallestScreenWidthDp>=600);
  if(b==null)gestureStartup.launched(getIntent());
  render();
  IntentFilter f=new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
  f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(events,f,Context.RECEIVER_EXPORTED);else registerReceiver(events,f);
 }
 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);
  gestureStartup.launched(intent);
  if(visible)gestureStartup.arm();
 }
 boolean receive;
 TextView receiverStatus,action;
 final Runnable refresh=new Runnable(){
  public void run(){
   if(!receive||!visible)return;
   if(mode!=BT)return;
   receiverStatus.setText(Link.info);
   action.setText(Link.active?"停止低延迟连接":"选择触控设备");
   timer.postDelayed(this,600);
  }
 };
 void switchRole(boolean next){
  if(receive==next)return;
  guide.close();phoneSetup.leave();
  recoverySetup.leave();
  wirelessStartup.cancel();gestureStartup.cancel();
  if(settings!=null)settings.dismiss();
  awaitingService=false;
  if(mode!=BT)endTransport("");
  if(receive)stopService(new Intent(this,Link.class));
  else{
   release();menuRequested=pairing=false;resumeTarget=null;
   if(host!=null&&hid!=null)hid.disconnect(host);
   clear();
  }
  receive=next;prefs.edit().putBoolean("receive",next).apply();
  render();if(!receive){init();if(settings!=null){settings.show();applyWake();}}
  scheduleAuto();
 }
 public void onConfigurationChanged(android.content.res.Configuration config){
  super.onConfigurationChanged(config);
  if(!receive)release();
  render();
 }
 void receiverMenu(){
  if(Link.active){btAuto.pause();stopService(new Intent(this,Link.class));return;}
  if(bt==null){note("此设备没有蓝牙");return;}
  if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(BLUETOOTH_CONNECT)!=0){
   requestPermissions(new String[]{BLUETOOTH_CONNECT},4);return;
  }
  if(!bt.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),5);return;}
  bluetoothDevices(true);
 }
 void bluetoothDevices(boolean source){
  ArrayList<BluetoothDevice> devices=new ArrayList<>(bt.getBondedDevices());
  String last=prefs.getString(source?"source":"lastDevice","");
  devices.sort(Comparator.comparing((BluetoothDevice d)->!last.equals(d.getAddress()))
    .thenComparing(this::name,String.CASE_INSENSITIVE_ORDER));
  String[] names=new String[devices.size()];
  for(int i=0;i<names.length;i++)names[i]=name(devices.get(i));
  boolean recent=names.length>0&&last.equals(devices.get(0).getAddress());
  GlideDialog list=new GlideDialog(this,source?"选择触控设备":"连接蓝牙设备");
  if(names.length==0)list.message(source?"请在系统蓝牙设置中与触控板配对。":"还没有已配对的设备。添加后，在对方的蓝牙设置中搜索本机。");
  else list.message(source?"选择已配对、正在运行 Glide 的触控板。":"选择已配对的设备，或添加新设备。")
    .choices(names,recent?0:-1,(dialog,i)->{
     BluetoothDevice device=devices.get(i);
     if(!device.getAddress().equals(btAuto.selected()))btAuto.pause();
     if(!source){connect(device);return;}
     String address=device.getAddress();prefs.edit().putString("source",address).apply();
     startForegroundService(new Intent(this,Link.class).putExtra("address",address));
    });
  list.negative("取消",null).positive(source?"系统蓝牙设置":"添加新设备",(dialog,i)->{
   if(source){startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));return;}
   btAuto.pause();pairing=true;timer.postDelayed(()->pairing=false,130000);note("请在另一台设备的蓝牙设置中搜索 "+bt.getName());
   try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120),3);}
   catch(Exception e){pairing=false;note("请打开系统蓝牙页面进行配对");}
  }).open();
 }
 final Set<GlideDialog> dialogs=new HashSet<>();
 Dialog settings;
 void immersive(){
  Window w=getWindow();
  if(Build.VERSION.SDK_INT>=30){
   WindowInsetsController c=w.getInsetsController();
   if(c==null)return;
   if(receive)c.show(WindowInsets.Type.systemBars());
   else{
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
   }
  }else w.getDecorView().setSystemUiVisibility(receive?0:5894);
 }
 void render(){
  boolean reopen=settings!=null&&settings.isShowing();
  if(autoDialog!=null)autoDialog.dismiss();
  localMac.card=localMac.summary=null;
  if(settings!=null){settings.dismiss();settings=null;}
  WindowManager.LayoutParams params=getWindow().getAttributes();
  params.layoutInDisplayCutoutMode=receive?0:(Build.VERSION.SDK_INT>=30?3:1);
  getWindow().setAttributes(params);
  timer.removeCallbacks(refresh);
  scale=getResources().getDisplayMetrics().density;
  android.content.res.Configuration cfg=getResources().getConfiguration();

  applyWake();
  getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
  LinearLayout root=row(true);root.setBackgroundColor(bg);
  root.setPadding(dp(16),dp(12),dp(16),dp(12));
  if(receive&&Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
   android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(dp(16)+a.left,dp(12)+a.top,dp(16)+a.right,dp(12)+a.bottom);return i;});
  LinearLayout top=row(false);
  ImageView logo=new ImageView(this);logo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
  add(top,logo,38,38,0);gap(top,9);
  TextView title=label("Glide",25,white);title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  add(top,title,0,-1,1);
  if(receive){
   TextView more=label("⚙︎",24,mint);more.setContentDescription("接收端设置");
   more.setOnClickListener(v->receiverSettings());add(top,more,44,-1,0);
  }
  LinearLayout modes=row(false);modes.setBackground(box(panel,24));modes.setPadding(dp(4),dp(4),dp(4),dp(4));
  for(int k=0;k<2;k++){
   boolean selected=receive==(k==1);final boolean next=k==1;
   TextView tab=label(next?"接收端":"触控板",14,selected?bg:muted);
   if(selected)tab.setBackground(box(mint,20));
   tab.setSelected(selected);tab.setOnClickListener(v->switchRole(next));add(modes,tab,0,-1,1);
  }
  add(top,modes,cfg.screenWidthDp<340?150:168,46,0);
  add(root,top,-1,50,0);addTransports(root);
  if(receive){
   ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
   LinearLayout center=row(true);center.setGravity(Gravity.CENTER);
   scroll.addView(center,-1,-2);
   LinearLayout card=row(true);card.setBackground(box(panel,28));
   card.setPadding(dp(22),dp(24),dp(22),dp(24));
   add(card,label(mode==WIFI?"Wi-Fi Direct 接收":mode==USB?"USB 鼠标":"蓝牙鼠标",20,white),-1,38,0);
   receiverStatus=label(Link.info,15,mint);receiverStatus.setSingleLine(false);
   add(card,receiverStatus,-1,-2,0);gap(card,16);
   String usbHelp="用可传数据的线连接两台安卓设备。开启触控板端的 OTG，接收端保持解锁，必要时选择文件传输。\n\n在触控板端选择本机并授权。USB 由系统接收，无需在本页开启服务。";
   TextView how=label(mode==USB?usbHelp:mode==WIFI?
    "手机选择「触控板 → Wi-Fi Direct」搜索本机。首次连接请核对两端配对码。":
    "在另一台设备选择「触控板」并连接本机。然后在这里选择那台设备，可在后台维持低延迟连接。",14,muted);
   how.setSingleLine(false);how.setGravity(Gravity.START);how.setLineSpacing(dp(3),1);
   if(mode==WIFI){
    hand=label("",15,mint);hand.setOnClickListener(v->gesturesSettings());add(card,hand,-1,48,0);gap(card,12);
   }
   LinearLayout tools=row(false);
   action=label(Link.active?"停止低延迟连接":"选择触控设备",15,bg);action.setBackground(box(mint,21));
   action.setOnClickListener(v->startTransport());
   if(mode!=USB){add(tools,action,0,-1,1.65f);gap(tools,9);}
   TextView runCheck=label("功能测试",15,mint);
   runCheck.setBackground(box(0xff22443f,21));
   runCheck.setOnClickListener(v->{if(check==null){check=new CheckPage(this);check.open();}});
   add(tools,runCheck,0,-1,1);add(card,tools,-1,48,0);gap(card,16);
   add(card,how,-1,-2,0);
   if(mode==WIFI){
    LinearLayout links=row(false);
    TextView guideButton=label("设置向导  ›",14,mint);guideButton.setBackground(box(bg,18));
    guideButton.setOnClickListener(v->guide.open(SetupGuide.BASIC));
    add(links,guideButton,0,-1,1);gap(links,8);
    localMac.card=label("",14,muted);localMac.card.setBackground(box(bg,18));
    localMac.card.setOnClickListener(v->localMac.menu());gap(card,12);
    add(links,localMac.card,0,-1,1.68f);add(card,links,-1,46,0);localMac.refresh();
    demo=new CursorService.Pointer(this);demo.setBackground(box(bg,20));demo.setVisibility(View.GONE);
    gap(card,6);add(card,demo,-1,122,0);
   }
   updateTransport();
   gap(center,12);add(center,card,cfg.screenWidthDp>=560?480:-1,-2,0);gap(center,12);
   add(root,scroll,-1,0,1);setContentView(root);immersive();timer.post(refresh);if(reopen)receiverSettings();return;
  }
  FrameLayout screen=new FrameLayout(this);
  LinearLayout surface=row(true),connection=row(false),controls=root;
  screen.addView(surface,-1,-1);surface.setBackgroundColor(bg);
  pad=new Pad();add(surface,pad,-1,0,1);
  link=label("",14,bg);link.setMaxWidth(dp(165));link.setPadding(dp(16),0,dp(16),0);
  link.setEllipsize(android.text.TextUtils.TruncateAt.END);link.setOnClickListener(v->connectionTapped());
  link.setMaxWidth(dp(240));add(connection,link,0,42,1);state(status);
  TextView test=label("测试指针",13,mint);test.setOnClickListener(v->testPointer());
  add(connection,test,76,-1,0);gap(controls,6);add(controls,connection,-1,44,0);
  LinearLayout diagnostics=row(false);
  diag=label("",12,muted);diag.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  add(diagnostics,diag,0,-1,1);
  diag.setSingleLine(false);diag.setMaxLines(3);diag.setMinHeight(dp(32));add(controls,diagnostics,-1,-2,0);stats();

  LinearLayout keys=row(false);
  for(int i=1;i<=2;i++){
   final int bit=i;
   TextView key=label(i==1?"左键":"右键",16,white);
   key.setBackground(box(panel,0));key.setOnTouchListener((v,e)->{
    int a=e.getActionMasked();
    if(a==0){returnTap.clear();held|=bit;v.setBackground(box(0xff295448,0));buzz();send(0,0,0);}
    if(a==1||a==3){held&=~bit;v.setBackground(box(panel,0));send(0,0,0);}
    return true;});
   add(keys,key,0,-1,1);if(i==1)gap(keys,2);
  }
  keyStrip=keys;
  keys.setPadding(0,dp(2),0,0);
  keys.setVisibility(prefs.getBoolean("showButtons",false)?View.VISIBLE:View.GONE);
  add(surface,keys,-1,Math.max(54,Math.min(100,cfg.screenHeightDp/7)),0);
  LinearLayout bar=row(false);
  TextView speedText=label("灵敏度",13,muted);add(bar,speedText,56,-1,0);
  SeekBar slider=new SeekBar(this);slider.setMax(170);slider.setProgress(speed-30);
  android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(mint);
  slider.setThumbTintList(tint);slider.setProgressTintList(tint);
  add(bar,slider,0,-1,1);
  TextView value=label(speed+"%",13,white);add(bar,value,48,-1,0);
  slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar s,int p,boolean user){speed=p+30;value.setText(speed+"%");}
   public void onStartTrackingTouch(SeekBar s){}
   public void onStopTrackingTouch(SeekBar s){prefs.edit().putInt("speed",speed).apply();}
  });
  TextView help=label("帮助",14,mint);help.setOnClickListener(v->help());add(bar,help,50,-1,0);
  add(root,bar,-1,48,0);
  if(mode==WIFI){
   gestureOption(root,"Mac 远控","平板也需开启，仅用于 OPPO 远程桌面","wifiMac");
   gestureOption(root,"单指刷视频","单指轻点或滑动页面，双指移动光标","singleFingerScroll");
   gestureOption(root,"三指手势","上滑松手回桌面，停住 0.4 秒看最近任务","threeFinger");
   gestureOption(root,"四指手势","右滑到上一个应用，左滑到下一个","fourFinger");
  }
  if(mode==BT)gestureOption(root,"Mac 远控","三指拖拽，四指上滑打开调度中心","macRemote");
  boolean split=cfg.screenWidthDp>=650&&cfg.screenHeightDp<540;
  LinearLayout shell=row(!split);
  LinearLayout options=split?row(true):root;
  if(split){
   add(shell,root,0,-2,1);add(shell,options,0,-2,1);
   options.setPadding(dp(14),dp(12),dp(14),dp(12));
   shell.setBackgroundColor(bg);
  }else add(shell,root,-1,-2,0);
  addOptions(options);
  TextView done=label("返回触控板",15,mint);
  done.setBackground(box(panel,22));done.setOnClickListener(v->settings.dismiss());gap(options,8);add(options,done,-1,46,0);
  ScrollView sheet=new ScrollView(this);sheet.addView(shell,-1,-2);
  settings=new Dialog(this);settings.requestWindowFeature(Window.FEATURE_NO_TITLE);
  settings.setContentView(sheet);settings.setCanceledOnTouchOutside(true);
  Window win=settings.getWindow();win.setBackgroundDrawable(box(bg,26));
  win.setLayout(Math.min(dp(split?720:400),dp(cfg.screenWidthDp-24)),WRAP_CONTENT);
  TextView gear=label("⚙︎",23,0xffbcd0d6);
  gear.setContentDescription("设置");gear.setBackground(box(0xaa273842,24));
  FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(46),dp(46),Gravity.TOP|Gravity.END);
  pos.setMargins(dp(10),dp(12),dp(12),0);
  screen.addView(gear,pos);
  gear.setOnClickListener(v->{release();sheet.scrollTo(0,0);settings.show();applyWake();});
  screen.setOnApplyWindowInsetsListener((v,i)->{
   DisplayCutout cut=i.getDisplayCutout();
   pos.topMargin=dp(12)+(cut==null?0:cut.getSafeInsetTop());
   pos.rightMargin=dp(12)+(cut==null?0:cut.getSafeInsetRight());
   gear.setLayoutParams(pos);return i;
  });
  setContentView(screen);immersive();
  if(reopen||!prefs.getBoolean("setup3",false)){
   settings.show();applyWake();prefs.edit().putBoolean("setup3",true).apply();
  }
 }
 void help(){
  if(mode!=BT){
   new GlideDialog(this,modesList[mode]).message(mode==USB?
    "仅支持 AOA 2.0 HID 兼容的安卓接收设备。线缆直连时触控板端必须是 USB 主机。若找不到设备，尝试开启 OTG、更换数据线或使用 OTG 转接头。\n\n无需电脑、网络或 USB 调试。":
    "两端选 Wi-Fi Direct。接收端先开启手势服务并点「开始接收」。在这里点「搜索接收端」，在对方屏幕上确认系统邀请。首次连接请核对配对码。\n\n单指刷视频仅适用于普通 Wi-Fi 触控。用双指将光标移到视频区域，再用单指上下滑动切换视频，也可左右滑动翻页。单指轻点仍是点击，长按仍可拖拽，双指轻点仍是返回。\n\n远控 Mac 时，请在平板开启「Mac 远控」并按引导完成本机无线调试配对。两端记住设备并允许控制后，在手机开启同名开关。进入 OPPO 远程桌面后可单指移动，双指滚动，三指拖拽，四指上滑打开调度中心。退出时关闭开关即可恢复安卓手势。\n\n右键对应系统返回。打开「三指手势」后，三指上滑松手回到桌面，上滑后停住约 0.4 秒打开最近任务。打开「四指手势」后，四指右滑切到上一个应用，左滑切到下一个。平板需支持底部横滑切换应用。锁屏会断开连接。")
    .positive("知道了",null).open();return;
  }
  new GlideDialog(this,"使用轻触 Glide").message(
   "点右上角齿轮，在设置里点「连接设备」→ 添加新设备。在电脑或平板的蓝牙设置里搜索本手机，核对配对码后确认。已配对的设备可在列表中选择。\n\n单指滑动移动指针，轻点左击，双指轻点右击。双指上下滑动滚动页面。长按后移动可拖拽，也可以按住左键再滑动。\n\nMac 远控（蓝牙）\n仅在平板已远控 Mac 时开启。双指横向或纵向滑动滚动页面，三指拖拽，四指上滑打开调度中心，左右滑动切换桌面，四指张开显示或还原桌面。\n\n这些手势发送滚轮和键盘快捷键。请在平板 Glide 蓝牙接收端选择手机，开启低延迟连接。旧配对如未识别触控板，请重新配对。使用时请让触控板保持前台。").positive("知道了",null).open();
 }
 boolean allowed(){return Build.VERSION.SDK_INT<31||(checkSelfPermission(BLUETOOTH_CONNECT)==0&&checkSelfPermission(BLUETOOTH_ADVERTISE)==0);}
 boolean menuRequested;
 void connectMenu(){
  if(bt==null){note("本机没有蓝牙适配器");return;}
  if(!allowed()){requestPermissions(new String[]{BLUETOOTH_CONNECT,BLUETOOTH_ADVERTISE},1);return;}
  if(!bt.isEnabled()){try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),2);}catch(Exception e){note("请在系统设置中开启蓝牙");}return;}
  if(!ready){menuRequested=true;init();return;}
  if(host==null&&pending==null)bluetoothDevices(false);
 }
 // Only a tap on an already connected device may offer to disconnect it.
 void connectionTapped(){
  if(mode!=BT||receive||host==null||!ready){startTransport();return;}
  BluetoothDevice device=host;
  new GlideDialog(this,"蓝牙已连接").message(name(device)).negative("返回",null)
    .danger("断开连接",(d,i)->{
     if(device.equals(host)&&hid!=null){btAuto.pause();resumeTarget=null;release();hid.disconnect(device);}
    }).open();
 }
 public void onRequestPermissionsResult(int code,String[] p,int[] r){
  super.onRequestPermissionsResult(code,p,r);
  if(code==SetupGuide.NEARBY_REQUEST){guide.update();return;}
  if(code==8){if(mode==WIFI&&checkSelfPermission(Build.VERSION.SDK_INT>=33?NEARBY_WIFI_DEVICES:ACCESS_FINE_LOCATION)==0)beginTransport(previewAfterPermission);else note("请允许 Wi-Fi 直连所需权限");return;}
  if(mode!=BT)return;
  if(code==6){if(btAuto.permitted())autoMenu();else note("请允许访问附近设备");return;}
  if(code==4){if(receive&&r.length>0&&r[0]==0)receiverMenu();else note("请允许访问附近设备");return;}
  if(allowed())connectMenu();else note("请在应用设置里允许访问附近设备");
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(mode!=BT)return;
  if(code==7){if(result==RESULT_OK)autoMenu();return;}
  if(receive){if(code==5&&result==RESULT_OK)receiverMenu();return;}
  if(code==2&&result==RESULT_OK)connectMenu();
  if(code==3){
   if(result<=0)pairing=false;
   else if(host==null)state("等待配对…");
   timer.postDelayed(restore,250);
  }
 }
 final BroadcastReceiver events=new BroadcastReceiver(){
  public void onReceive(Context c,Intent i){
   if(mode!=BT||!btAuto.permitted())return;
   if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction())&&bt.isEnabled())btAuto.schedule(900);
   if(receive)return;
   if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction())){
    if(bt.isEnabled())init();else clear();
   }else if(i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,0)==BluetoothDevice.BOND_BONDED&&host==null&&pairing){
    BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    if(d!=null&&bt.getBondedDevices().contains(d))timer.postDelayed(()->{if(host==null&&ready&&pairing)connect(d);},1000);
   }
  }
 };
 boolean pairing;
 int retries;
 BluetoothDevice resumeTarget;
 final Runnable restore=()->{if(visible&&(hasWindowFocus()||settings!=null&&settings.isShowing())&&!isDestroyed())init();};
 public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(!focused)returnTap.clear();
  if(!focused)gestureStartup.interrupt();
  if(focused&&awaitingService){
   awaitingService=false;
   timer.postDelayed(()->{
    if(!visible||isDestroyed()||!receive||mode!=WIFI||active())return;
    if(canControl()&&autoTarget()!=null){scheduleAuto();return;}
    if(canControl())new GlideDialog(this,"已开启 Wi-Fi 触控").message("现在可以开始接收连接。请在触控板端搜索本机。首次连接请核对配对码。")
      .negative("稍后",null).positive("开始接收",(dlg,k)->startTransport()).open();
    else transportState("尚未开启手势服务，仅可预览");
   },650);
  }
  if(focused){
   wirelessStartup.focused();gestureStartup.focused();
   if(mode!=BT)updateTransport();
   if(receive&&mode==WIFI)timer.postDelayed(()->{if(receive&&mode==WIFI&&visible&&!isDestroyed())updateTransport();},850);
   immersive();timer.removeCallbacks(restore);timer.postDelayed(restore,200);
  }
 }
 volatile BluetoothServerSocket listener;
 volatile BluetoothSocket peer;
 volatile BluetoothDevice acceptedHost;
 static final UUID LINK=UUID.fromString("0cc78660-48a3-4901-aa7e-25d7b243b308");
 void syncLink(){
  acceptedHost=visible&&ready?host:null;
  if(acceptedHost==null){
   BluetoothServerSocket server=listener;listener=null;
   BluetoothSocket socket=peer;peer=null;
   try{if(server!=null)server.close();}catch(Exception ignored){}
   try{if(socket!=null)socket.close();}catch(Exception ignored){}
   return;
  }
  if(listener!=null)return;
  try{
   final BluetoothServerSocket server=bt.listenUsingRfcommWithServiceRecord("Glide Link",LINK);
   listener=server;
   new Thread(()->{
    while(server==listener){
     try(BluetoothSocket s=server.accept()){
      if(!s.getRemoteDevice().equals(acceptedHost)||server!=listener)continue;
      peer=s;
      java.io.InputStream in=s.getInputStream();
      java.io.OutputStream out=s.getOutputStream();
      while(server==listener&&in.read()==71)out.write(76);
     }catch(java.io.IOException ex){if(server!=listener)break;}
     finally{if(server==listener)peer=null;}
    }
   },"Glide Link").start();
  }catch(Exception ex){android.util.Log.w("GlideHID","Link unavailable");}
 }
 protected void onStart(){
  super.onStart();timer.removeCallbacks(pauseReceiver);
  if(returningToPad&&direct!=null&&!direct.resumeSender())endTransport("");
  if(returningToPad&&!wifiMac()&&pausedPeer!=null){
   returnTap.open(SystemClock.elapsedRealtime(),pausedPeer,autoTarget());
   if(direct!=null&&returnTap.active())direct.probeOnReturn();
  }
  pausedPeer=null;
  visible=true;retries=0;wirelessStartup.arm();gestureStartup.arm();
  scheduleAuto(returningToPad);returningToPad=false;localMac.foreground();
  if(receive)timer.post(refresh);else syncLink();
  if(check!=null&&check.isShowing()&&CursorService.running!=null)CursorService.running.testMode(true);
 }
 @Override protected void onResume(){
  super.onResume();
  wifiPaused=false;
  if(guide.showing())guide.update();
 }
 @Override protected void onPause(){
  if(!receive&&mode==WIFI){
   wifiPaused=true;inputEpoch++;timer.removeCallbacks(up);
   if(linked())direct.frames.releaseWifi(direct.macReady());
   release();
  }
  if(dragCheck!=null)dragCheck.stop();
  phoneSetup.pause();super.onPause();
 }
 protected void onStop(){
  recoverySetup.leave();
  wirelessStartup.cancel();gestureStartup.cancel();
  returningToPad=!receive&&mode==WIFI;
  if(!receive&&mode!=WIFI)remotePad.reset();
  visible=false;menuRequested=false;timer.removeCallbacks(btAuto);timer.removeCallbacks(refresh);timer.removeCallbacks(autoStart);
  if(receive&&mode==WIFI)localMac.recheck();
  if(returningToPad){
   if(direct!=null){
    if(!isFinishing()&&direct.pauseSender())pausedPeer=direct.peerId;
    else endTransport("触控板已退至后台");
   }
  }else if(!linked()&&localMac.waiting()){
   // The new window event can arrive on either side of onStop.
   pausePendingReceiver();
  }else if(direct!=null&&direct.target!=null&&!direct.connected)endTransport("已暂停自动连接");
  if(check!=null&&CursorService.running!=null)CursorService.running.testMode(false);
  if(!receive){syncLink();if(mode!=WIFI)release();}
  super.onStop();
 }
 protected void onDestroy(){phoneSetup.leave();localMac.stop();for(GlideDialog d:new ArrayList<>(dialogs))d.dismiss();if(autoDialog!=null)autoDialog.dismiss();if(check!=null)check.dismiss();if(active())endTransport("");if(settings!=null)settings.dismiss();unregisterReceiver(events);timer.removeCallbacksAndMessages(null);if(!receive)clear();super.onDestroy();}
 void clear(){
  if(receive)return;
  if(hid!=null){try{if(ready)hid.unregisterApp();bt.closeProfileProxy(HID_DEVICE,hid);}catch(Exception ignored){}}
  hid=null;host=pending=null;ready=opening=registering=boot=false;state("连接设备");stats();
 }
 void failed(){
  menuRequested=false;clear();state("重新连接");
  if(visible)new GlideDialog(this,"蓝牙鼠标模式不可用").message("请关闭其他模拟蓝牙键鼠的应用，再重启蓝牙重试。部分手机系统未开放 HID 设备模式。").positive("知道了",null).open();
 }
 void init(){
  if(mode!=BT||receive||bt==null||!allowed()||!bt.isEnabled()||opening||registering||ready)return;
  state("准备中…");
  if(hid!=null){register();return;}
  opening=true;
  if(!bt.getProfileProxy(this,new BluetoothProfile.ServiceListener(){
   public void onServiceConnected(int profile,BluetoothProfile proxy){
    if(isDestroyed()||!opening||mode!=BT||receive){bt.closeProfileProxy(profile,proxy);return;}
    opening=false;hid=(BluetoothHidDevice)proxy;register();
   }
   public void onServiceDisconnected(int profile){if(mode==BT&&!receive){hid=null;clear();}}
  },HID_DEVICE)){failed();return;}
  timer.postDelayed(()->{if(opening||registering)failed();},7000);
 }
 void register(){
  registering=true;
  // Keep report IDs stable when the switch changes. Hosts cache the descriptor at pairing.
  byte[] desc=MacHid.descriptor();
  BluetoothHidDeviceAppQosSettings out=new BluetoothHidDeviceAppQosSettings(
    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,800,9,0,8000,BluetoothHidDeviceAppQosSettings.MAX);
  if(!hid.registerApp(new BluetoothHidDeviceAppSdpSettings("Glide","Keyboard and Mouse","Glide",BluetoothHidDevice.SUBCLASS1_COMBO,desc),null,out,getMainExecutor(),callback))failed();
 }
 void connect(BluetoothDevice d){
  if(receive||!ready||host!=null||pending!=null)return;
  pending=d;state("连接中…");
  if(!hid.connect(d)){connectionFailed(d);return;}
  timer.postDelayed(()->connectionFailed(d),12000);
 }
 void connectionFailed(BluetoothDevice d){
  if(!d.equals(pending)||host!=null)return;
  pending=null;state("重新连接");btAuto.failed(d);
 }
 final BluetoothHidDevice.Callback callback=new BluetoothHidDevice.Callback(){
  public void onAppStatusChanged(BluetoothDevice d,boolean ok){
   if(hid==null)return;
   android.util.Log.i("GlideHID","registered="+ok);
   boolean requested=registering;
   registering=false;ready=ok;
   if(!ok){
    remotePad.reset();releaseKey();
    if(host!=null)resumeTarget=host;
    host=pending=null;boot=false;state("连接设备");stats();
    if(visible&&hasWindowFocus()&&retries++<2)timer.postDelayed(restore,750);
    else if(requested&&visible&&hasWindowFocus())failed();
    return;
   }
   host=null;
   for(BluetoothDevice device:hid.getConnectedDevices())host=device;
   state("连接设备");stats();
   BluetoothDevice previous=resumeTarget;resumeTarget=null;
   if(menuRequested){menuRequested=false;if(visible&&host==null)connectMenu();}
   else if(btAuto.selected()!=null)btAuto.schedule(350);
   else if(host==null&&previous!=null&&bt.getBondedDevices().contains(previous))connect(previous);
  }
  public void onConnectionStateChanged(BluetoothDevice d,int s){
   if(hid==null)return;
   android.util.Log.i("GlideHID","connection="+s);
   if(s==STATE_CONNECTED){menuRequested=false;btAuto.attempt=null;sent=failedReports=gestures=0;host=d;pending=null;pairing=false;state("");send(0,0,0);stats();prefs.edit().putString("lastDevice",d.getAddress()).apply();}
   if(s==STATE_DISCONNECTED){
    if(d.equals(host)){remotePad.reset();releaseKey();host=null;boot=false;state("连接设备");stats();btAuto.schedule(1800);}
    connectionFailed(d);
   }
  }
  public void onSetProtocol(BluetoothDevice d,byte p){boot=p==BluetoothHidDevice.PROTOCOL_BOOT_MODE;stats();}
  public void onGetReport(BluetoothDevice d,byte type,byte id,int size){
   if(hid!=null&&type==BluetoothHidDevice.REPORT_TYPE_INPUT)hid.replyReport(d,type,id,new byte[id==1?8:id==3?14:boot?3:5]);
  }
 };
 LinearLayout keyStrip;
 long lastTick;
 void wake(Window w){
  if(w==null)return;
  if(prefs.getBoolean("awake",true))w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 }
 void applyWake(){
  wake(getWindow());
  if(settings!=null)wake(settings.getWindow());
  if(check!=null)wake(check.getWindow());
 }
 Switch styledSwitch(String caption,boolean checked){
  Switch sw=new Switch(this);sw.setText(caption);sw.setTextSize(14);sw.setTextColor(white);
  sw.setPadding(dp(6),0,dp(6),0);
  sw.setChecked(checked);
  int[][] states={{android.R.attr.state_checked},{}};
  sw.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{mint,muted}));
  sw.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{0xff377863,0xff3b4953}));
  return sw;
 }
 Switch toggle(LinearLayout layout,String caption,String key,boolean def){
  Switch sw=styledSwitch(caption,prefs.getBoolean(key,def));
  sw.setOnCheckedChangeListener((b,on)->{
   boolean remote=key.equals("macRemote")||key.equals("wifiMac");
   if(remote)release();
   prefs.edit().putBoolean(key,on).apply();
   if(remote)stats();
   if(key.equals("awake"))applyWake();
   if(key.equals("showButtons")&&keyStrip!=null){
    if(!receive)release();
    keyStrip.setVisibility(on?View.VISIBLE:View.GONE);
   }
   if(key.equals("wheelHaptic")&&on)feedback(true);
  });
  add(layout,sw,-1,getResources().getConfiguration().screenHeightDp<380?38:44,0);return sw;
 }
 void gestureOption(LinearLayout layout,String name,String hint,String key){
  Switch sw=toggle(layout,name,key,false);
  android.text.SpannableString text=new android.text.SpannableString(name+"\n"+hint);
  int start=name.length()+1;
  text.setSpan(new android.text.style.RelativeSizeSpan(.82f),start,text.length(),0);
  text.setSpan(new android.text.style.ForegroundColorSpan(muted),start,text.length(),0);
  sw.setSingleLine(false);sw.setText(text);
  sw.getLayoutParams().height=WRAP_CONTENT;
  sw.setMinHeight(dp(44));
 }
 void addOptions(LinearLayout layout){
  if(mode==WIFI||mode==BT){
   LinearLayout line=row(false);line.setBackground(box(panel,16));line.setPadding(dp(12),0,dp(12),0);
   add(line,label("自动连接",14,white),-2,-1,0);gap(line,10);
   autoButton=label("",13,mint);autoButton.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
   autoButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
   add(line,autoButton,0,-1,1);gap(line,8);add(line,label("›",20,muted),-2,-1,0);
   line.setOnClickListener(v->autoMenu());add(layout,line,-1,42,0);refreshAuto();
  }
  if(mode==WIFI&&receive){localMac.row(layout);gestureStartup.row(layout);}
  if(mode==WIFI&&!receive)phoneSetup.row(layout);
  toggle(layout,"前台屏幕常亮","awake",true);
  if(receive)return;
  toggle(layout,"多指触控时防截屏","protectMultitouch",true);
  toggle(layout,"显示左右键","showButtons",false);
  Switch wheel=toggle(layout,"滚动震动","wheelHaptic",false);
  TextView label=label("震动强度",13,muted);label.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  label.setPadding(dp(6),0,0,0);add(layout,label,-1,28,0);
  String[] levels={"关闭","轻","中","强"};
  LinearLayout levelsRow=row(false);levelsRow.setBackground(box(panel,18));levelsRow.setPadding(dp(3),dp(3),dp(3),dp(3));
  Runnable paint=()->{
   int level=prefs.getInt("strength",2);
   for(int i=0;i<levelsRow.getChildCount();i++){
    TextView t=(TextView)levelsRow.getChildAt(i);
    t.setSelected(level==i);t.setTextColor(i==level?mint:muted);
    t.setBackground(i==level?box(0xff22443f,16):null);
   }
   wheel.setEnabled(level!=0);wheel.setAlpha(level==0?.5f:1);
  };
  for(int i=0;i<4;i++){
   final int k=i;TextView option=label(levels[i],14,mint);
   option.setOnClickListener(v->{prefs.edit().putInt("strength",k).apply();paint.run();feedback(false);});
   add(levelsRow,option,0,-1,1);
  }
  paint.run();add(layout,levelsRow,-1,43,0);
 }
 final BluetoothAuto btAuto=new BluetoothAuto(this);
 TextView autoButton;
 SharedPreferences savedPeers(){return receive?trustedPads:trustedReceivers;}
 String targetKey(){return receive?"autoPad":"autoReceiver";}
 String autoTarget(){
  String id=prefs.getString(targetKey(),"");
  return savedPeers().contains(id)?id:null;
 }
 String peerName(String id){return prefs.getString("wifiName."+id,"");}
 String peerLabel(String id){
  String name=peerName(id);
  return (name.isEmpty()?(receive?"触控板":"接收端"):name)+" · "+id.substring(0,6);
 }
 void rememberPeer(Direct d){
  String id=d.peerId;
  d.peersSaved.edit().putString(id,d.preview?PadTrust.PREVIEW:PadTrust.CONTROL).apply();
  SharedPreferences.Editor edit=prefs.edit();
  if(d.peerName!=null&&!d.peerName.isEmpty())edit.putString("wifiName."+id,d.peerName);
  // An explicit choice of manual mode or another peer always wins.
  if(!prefs.contains(targetKey()))edit.putString(targetKey(),id);
  edit.apply();gestureStartup.checkTarget();refreshAuto();
 }
 void refreshAuto(){
  if(autoButton==null)return;
  if(mode==BT){
   String address=btAuto.selected();
   autoButton.setText(address==null?"关闭":btAuto.name(address));return;
  }
  String id=autoTarget();
  autoButton.setText(id==null?"关闭":peerName(id).isEmpty()?peerLabel(id):peerName(id));
 }
 final Runnable pauseReceiver=()->{
  if(visible||linked())return;
  if(localMac.waiting()&&localMac.busy()&&!localMac.ready){
   pausePendingReceiver();return;
  }
  if(localMac.remoteWait()){
   if(!active())this.autoStart.run();
  }else if(direct!=null&&direct.target!=null)endTransport("已暂停自动连接");
  else if(!active())localMac.watch(false);
 };
 void pausePendingReceiver(){
  timer.removeCallbacks(pauseReceiver);
  timer.postDelayed(pauseReceiver,1200);
 }
 final Runnable autoStart=()->{
  if((!visible&&!localMac.remoteWait())||mode!=WIFI||active()||awaitingService||isFinishing()||isDestroyed()
     ||recoverySetup.showing()||phoneSetup.showing()||localMac.dialog!=null)return;
  if(guide.showing()){guide.deferAuto();return;}
  String id=autoTarget();
  if(id==null||getSystemService(KeyguardManager.class).isDeviceLocked())return;
  boolean preview=receive&&PadTrust.PREVIEW.equals(trustedPads.getString(id,""));
  if(!preview&&gestureStartup.binding()){
   if(!gestureStartup.restoring()&&!transportMessage.startsWith("正在等待系统"))transportState("正在等待系统连接 Glide 手势服务…");
   awaitGestureBinding();return;
  }
  beginTransport(preview,id);
  if(!active())localMac.watch(false);
 };
 void awaitGestureBinding(){timer.postDelayed(autoStart,180);}
 void scheduleAuto(){scheduleAuto(false);}
 void scheduleAuto(boolean immediate){
  btAuto.start();
  timer.removeCallbacks(autoStart);
  if((visible||localMac.remoteWait())&&mode==WIFI&&!active()&&autoTarget()!=null){
   if(receive)localMac.watch(localMac.eligible(autoTarget()));
   timer.postDelayed(autoStart,immediate?0:800);
  }
 }
 void selectTarget(String id){
  returnTap.clear();
  prefs.edit().putString(targetKey(),id).apply();gestureStartup.checkTarget();refreshAuto();
  if(direct!=null&&!direct.connected&&direct.target!=null&&!direct.target.equals(id))endTransport("");
  if(!id.isEmpty()){
   if(direct!=null&&(!direct.connected||!id.equals(direct.peerId)))endTransport("");
   scheduleAuto();
  }else{timer.removeCallbacks(autoStart);if(!active())localMac.watch(false);}
 }
 AutoConnectDialog autoDialog;
 void autoMenu(){
  if(mode==BT){
   if(bt==null){note("本机没有蓝牙适配器");return;}
   if(!btAuto.permitted()){
    requestPermissions(receive?new String[]{BLUETOOTH_CONNECT}:new String[]{BLUETOOTH_CONNECT,BLUETOOTH_ADVERTISE},6);return;
   }
   if(!bt.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),7);return;}
   if(!receive)init();
  }
  Dialog parent=settings;
  if(parent!=null)parent.dismiss();
  autoDialog=new AutoConnectDialog(this);
  autoDialog.setOnDismissListener(d->{
   autoDialog=null;
   if(visible&&!isFinishing()&&!isDestroyed()&&parent!=null&&settings==parent)parent.show();
  });
  autoDialog.show();
 }
 void forgetPeer(String id){
  if(id.equals(autoTarget()))selectTarget("");
  savedPeers().edit().remove(id).apply();
  prefs.edit().remove(Direct.groupKey(receive,id)).apply();
  gestureStartup.checkTarget();
  if(!trustedPads.contains(id)&&!trustedReceivers.contains(id))prefs.edit().remove("wifiName."+id).apply();
  if(direct!=null&&id.equals(direct.peerId))endTransport("已忘记设备");
  refreshAuto();note("已忘记设备");
 }
 void receiverSettings(){
  LinearLayout body=row(true);body.setPadding(dp(20),dp(14),dp(20),dp(20));
  TextView title=label("接收端设置",20,white);title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  LinearLayout header=row(false);add(header,title,0,-1,1);
  if(mode==WIFI){
   TextView help=label("设置向导  ›",14,mint);
   help.setOnClickListener(v->guide.open(SetupGuide.BASIC));add(header,help,86,-1,0);
  }
  add(body,header,-1,48,0);gap(body,6);addOptions(body);gap(body,12);
  TextView done=label("完成",15,bg);done.setBackground(box(mint,22));
  done.setOnClickListener(v->settings.dismiss());add(body,done,-1,46,0);
  settings=new Dialog(this);settings.requestWindowFeature(Window.FEATURE_NO_TITLE);
  ScrollView sheet=new ScrollView(this);sheet.addView(body,-1,-2);
  settings.setContentView(sheet);settings.setCanceledOnTouchOutside(true);
  GlideDialog.style(this,settings);
  settings.show();applyWake();
 }
 void feedback(boolean tick){
  int level=prefs.getInt("strength",2);
  if(level==0)return;
  Vibrator v=getSystemService(Vibrator.class);
  if(v==null||!v.hasVibrator())return;
  int duration=level==1?10:level==2?18:32;
  int amplitude=level==1?60:level==2?144:240;
  if(tick){duration=duration*2/3;amplitude=amplitude*3/4;}
  try{
   VibrationEffect effect;
   if(Build.VERSION.SDK_INT>=29){
    int kind=level==1?VibrationEffect.EFFECT_TICK:level==2?VibrationEffect.EFFECT_CLICK:VibrationEffect.EFFECT_HEAVY_CLICK;
    effect=VibrationEffect.createPredefined(kind);
   }else effect=VibrationEffect.createOneShot(duration,v.hasAmplitudeControl()?amplitude:VibrationEffect.DEFAULT_AMPLITUDE);
   v.vibrate(effect,
    new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build());
  }catch(RuntimeException e){if(!tick&&pad!=null)pad.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}
 }
 void buzz(){feedback(false);}
 void scrollTick(){
  long now=SystemClock.uptimeMillis();
  if(prefs.getBoolean("wheelHaptic",false)&&now-lastTick>=65){lastTick=now;feedback(true);}
 }
 boolean macRemote(){
  return mode==BT?!receive&&prefs.getBoolean("macRemote",false):wifiMac()&&direct!=null&&direct.macReady();
 }
 BluetoothDevice keyHost;
 final Runnable keyUp=this::releaseKey;
 void releaseKey(){
  timer.removeCallbacks(keyUp);
  BluetoothDevice target=keyHost;keyHost=null;
  if(target!=null&&target.equals(host)&&hid!=null&&ready){
   try{if(!hid.sendReport(target,1,new byte[8]))failedReports++;}
   catch(SecurityException ignored){}
  }
 }
 void shortcut(int code){
  if(code==0||!macRemote()||host==null||!visible||!ready||hid==null||boot)return;
  releaseKey();
  byte ctrl=(byte)(code==MacGesture.F11?0:1);
  try{
   if(hid.sendReport(host,1,new byte[]{ctrl,0,(byte)code,0,0,0,0,0})){
    keyHost=host;timer.postDelayed(keyUp,85);buzz();
   }else failedReports++;
  }catch(SecurityException ignored){}
 }
 final RemotePad remotePad=new RemotePad(this);
 void release(){returnTap.clear();remotePad.reset();releaseKey();pad.cancel();held=drag=pulse=0;send(0,0,0);}
 void wifi(int type,int x,int y){
  if(mode==WIFI&&!receive&&visible&&!wifiPaused&&linked()&&!direct.frames.wifi(type,x,y))
   endTransport("传输积压，已断开，请重新连接");
 }
 void send(int x,int y,int wheel){
  byte buttons=(byte)(held|drag|pulse);
  if(mode==WIFI){
   if(wifiMac()){
    if(linked()&&direct.macReady())remotePad.buttons(buttons);
    return;
   }
   wifi(buttons,Math.round(x*1.45f*Frames.UNIT),Math.round(y*1.45f*Frames.UNIT));
   return;
  }
  if(mode==USB){
   if(!receive&&linked()&&!cable.frames.offer(buttons,x,y,wheel))
    endTransport("传输积压，已断开，请重新连接");
   return;
  }
  if(host==null||hid==null||!ready)return;
  try{
   do{
    int a=Math.max(-127,Math.min(127,x)),b=Math.max(-127,Math.min(127,y));
    byte[] data={buttons,(byte)a,(byte)b,(byte)Math.max(-127,Math.min(127,wheel)),0};
    if(!hid.sendReport(host,2,boot?Arrays.copyOf(data,3):data)){failedReports++;stats();break;}
    if((x!=0||y!=0||wheel!=0||buttons!=0)&&++sent%30==0)stats();
    x-=a;y-=b;wheel=0;
   }while(x!=0||y!=0);
  }catch(SecurityException e){host=null;state("连接设备");}
 }
 final Runnable up=()->{pulse=0;send(0,0,0);};
 boolean canReturnTap(){
  return visible&&!wifiPaused&&mode==WIFI&&!receive&&!wifiMac()&&(direct==null||!direct.closed)&&
   hasWindowFocus()&&!getSystemService(KeyguardManager.class).isDeviceLocked()&&(held|drag|pulse)==0&&pad.count==0;
 }
 void wifiReply(Direct session,long received){
  if(!returnTap.active()||session!=direct)return;
  if(returnTap.confirmed(SystemClock.elapsedRealtime(),received,session.peerId,autoTarget(),
     session.connected&&session.remember&&canReturnTap()))click(1);
 }
 void click(int bit){
  if(returnTap.active()){
   if(bit==1&&canReturnTap()&&returnTap.defer(SystemClock.elapsedRealtime(),
      direct==null?autoTarget():direct.target!=null?direct.target:direct.peerId))return;
   returnTap.clear();
  }
  timer.removeCallbacks(up);
  if(pulse!=0)up.run();
  pulse=bit;send(0,0,0);buzz();timer.postDelayed(up,38);
 }
 class Pad extends View{
  Paint p=new Paint(3);
  final float[] touchX=new float[4],touchY=new float[4];
  final WifiMotion motion=new WifiMotion();
  float x,y,sx,sy,rx,ry,scroll,centerY;
  float spanX,spanY;
  boolean panActive,singleFingerScroll;
  final NavigationGesture nav=new NavigationGesture();
  final int[] navIds=new int[4];
  final float[] downX=new float[4],downY=new float[4],offsetX=new float[4],offsetY=new float[4];
  Direct navSession;
  boolean navigated;
  final Runnable hover=()->navigate(nav.action(SystemClock.uptimeMillis(),false),false);
  int firstId,count,max;
  boolean moved,protectedTouch;
  long start;
  final Runnable hold=()->{if(count==1&&max==1&&!moved){drag=1;buzz();send(0,0,0);invalidate();}};
  Pad(){super(Main.this);setContentDescription("触控区域");setBackground(box(0xff172129,0));setClipToOutline(true);}
  // A secure window protects the pad content. Only the OS can suppress its own gestures.
  final Runnable allowCapture=()->getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  void finishPan(){
   if(panActive){panActive=false;wifi(Frames.PAN_END,0,0);}
  }
  void stopNav(){
   timer.removeCallbacks(hover);nav.cancel();navSession=null;
  }
  void beginNav(MotionEvent e,int n){
   stopNav();
   if(n>4||n<=max||navigated||mode!=WIFI||!linked()||
      !prefs.getBoolean(n==3?"threeFinger":"fourFinger",false))return;
   navSession=direct;
   for(int i=0;i<n;i++){
    navIds[i]=e.getPointerId(i);downX[i]=e.getX(i);downY[i]=e.getY(i);
   }
   nav.begin();
  }
  void navigate(int action,boolean lifted){
   boolean valid=navSession!=null&&navSession==direct&&linked()&&count==max&&visible;
   if(!valid||action!=0||lifted)stopNav();
   if(valid&&action!=0){navigated=true;wifi(action,0,0);buzz();}
  }
  void trackNav(MotionEvent e,boolean lifted){
   if(navSession==null)return;
   if(e.getPointerCount()!=max||(lifted&&(e.getFlags()&MotionEvent.FLAG_CANCELED)!=0)){
    stopNav();return;
   }
   for(int i=0;i<max;i++){
    int index=e.findPointerIndex(navIds[i]);
    if(index<0){stopNav();return;}
    offsetX[i]=(e.getX(index)-downX[i])/scale;
    offsetY[i]=(downY[i]-e.getY(index))/scale;
   }
   if(max==4){
    if(lifted)navigate(nav.four(offsetX,offsetY),true);
    return;
   }
   long previous=nav.deadline();
   nav.update((offsetX[0]+offsetX[1]+offsetX[2])/3,offsetY[0],offsetY[1],offsetY[2],e.getEventTime());
   if(lifted){navigate(nav.action(e.getEventTime(),true),true);return;}
   if(previous!=nav.deadline()){
    timer.removeCallbacks(hover);
    if(nav.deadline()!=0)timer.postAtTime(hover,nav.deadline());
   }
  }
  void cancel(){
   stopNav();finishPan();
   timer.removeCallbacks(hold);count=0;invalidate();
   if(protectedTouch){
    protectedTouch=false;
    timer.removeCallbacks(allowCapture);
    // Some screenshot gestures capture just after the final UP or CANCEL.
    timer.postDelayed(allowCapture,400);
   }
  }
  protected void onDetachedFromWindow(){
   stopNav();finishPan();timer.removeCallbacks(hold);timer.removeCallbacks(allowCapture);allowCapture.run();
   super.onDetachedFromWindow();
  }
  void halo(Canvas c,float a,float b){
   p.setColor(0x3083f5cf);c.drawCircle(a,b,dp(42),p);p.setColor(mint);c.drawCircle(a,b,dp(6),p);
  }
  protected void onDraw(Canvas c){
   int w=getWidth(),h=getHeight();
   p.setColor(0xff33434b);
   for(int a=w/2%dp(21);a<w;a+=dp(21))for(int b=h/2%dp(21);b<h;b+=dp(21))c.drawCircle(a,b,scale*.85f,p);
   for(int i=0;i<count;i++)halo(c,touchX[i],touchY[i]);
  }
  void updateTouches(MotionEvent e){
   int lifted=e.getActionMasked()==MotionEvent.ACTION_POINTER_UP?e.getActionIndex():-1;
   count=0;
   for(int i=0;i<e.getPointerCount()&&count<touchX.length;i++){
    if(i==lifted)continue;
    touchX[count]=e.getX(i);touchY[count]=e.getY(i);count++;
   }
  }
  void wifiSamples(MotionEvent e){
   int n=e.getPointerCount();
   if(n!=max||max>2)return;
   boolean pan=WifiMotion.scrolls(n,singleFingerScroll,drag!=0||held!=0);
   int history=e.getHistorySize();
   for(int i=0;i<=history;i++){
    boolean current=i==history;
    float u=current?e.getX(0):e.getHistoricalX(0,i);
    float v=current?e.getY(0):e.getHistoricalY(0,i);
    if(n==2){
     float u1=current?e.getX(1):e.getHistoricalX(1,i);
     float v1=current?e.getY(1):e.getHistoricalY(1,i);
     int sign=e.getPointerId(0)==firstId?1:-1;
     if(Math.hypot(u-u1-sign*spanX,v-v1-sign*spanY)>dp(10))moved=true;
     u=(u+u1)*.5f;v=(v+v1)*.5f;
    }
    if((n==1||!pan)&&!moved&&Math.hypot(u-sx,v-sy)>dp(2)){
     moved=true;timer.removeCallbacks(hold);
    }
    if(!pan){
     if(!moved&&drag==0)continue;
     motion.point(u/scale,v/scale,current?e.getEventTime():e.getHistoricalEventTime(i),speed);
     if(motion.dx!=0||motion.dy!=0)wifi(held|drag|pulse,motion.dx,motion.dy);
    }else{
     motion.pan(u/scale,v/scale);
     if(motion.dx==0&&motion.dy==0)continue;
     panActive=moved=true;
     wifi(Frames.PAN,motion.dx,motion.dy);
     scroll+=Math.abs(motion.dx+motion.dy)/(3f*Frames.UNIT);
     if(scroll>=17){scroll%=17;scrollTick();}
    }
   }
  }
  public boolean onTouchEvent(MotionEvent e){
   int a=e.getActionMasked(),n=e.getPointerCount();
   if((a==MotionEvent.ACTION_DOWN&&returnTap.waiting())||a==MotionEvent.ACTION_CANCEL||
      a==MotionEvent.ACTION_POINTER_DOWN)returnTap.clear();
   if(wifiMac()&&!macRemote()){
    if(a==MotionEvent.ACTION_DOWN)note(linked()?"等待平板确认远程桌面，请保持 OPPO 远控全屏":"请先连接平板");
    return true;
   }
   if(macRemote()&&(mode==WIFI||!boot)&&linked()){
    remotePad.touch(e);
    if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP){cancel();gestures++;stats();}
    else{
     updateTouches(e);
     if(n>1&&!protectedTouch&&prefs.getBoolean("protectMultitouch",true)){
      protectedTouch=true;timer.removeCallbacks(allowCapture);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
     }
     invalidate();
    }
    return true;
   }
   if(a==MotionEvent.ACTION_DOWN){
    navigated=false;stopNav();finishPan();firstId=e.getPointerId(0);
    singleFingerScroll=mode==WIFI&&prefs.getBoolean("singleFingerScroll",false);
    sx=x=e.getX();sy=y=e.getY();rx=ry=scroll=0;start=e.getEventTime();max=1;moved=false;
    motion.reset(x/scale,y/scale,start);timer.postDelayed(hold,430);
   }else if(count==0)return true;
   if((e.getFlags()&MotionEvent.FLAG_CANCELED)!=0){
    if(a==MotionEvent.ACTION_UP)a=MotionEvent.ACTION_CANCEL;
    if(a==MotionEvent.ACTION_POINTER_UP)moved=true;
   }
   if(mode==WIFI&&(a==MotionEvent.ACTION_MOVE||a==MotionEvent.ACTION_POINTER_UP||a==MotionEvent.ACTION_UP))
    wifiSamples(e);
   if(a==MotionEvent.ACTION_MOVE||a==MotionEvent.ACTION_POINTER_UP){
    trackNav(e,a==MotionEvent.ACTION_POINTER_UP);
   }
   if(a==MotionEvent.ACTION_POINTER_UP)finishPan();
   if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
    gestures++;cancel();stats();
    if(drag!=0){drag=0;send(0,0,0);}
    else if(a==MotionEvent.ACTION_UP&&!moved&&max<=2&&e.getEventTime()-start<360)click(max);
    else returnTap.clear();
    return true;
   }
   updateTouches(e);
   if(a==MotionEvent.ACTION_POINTER_DOWN){
    finishPan();
    if(max==1&&prefs.getBoolean("protectMultitouch",true)){
     protectedTouch=true;timer.removeCallbacks(allowCapture);
     getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    if(n>=3)beginNav(e,n);
    timer.removeCallbacks(hold);max=Math.max(max,n);
    if(drag!=0){drag=0;send(0,0,0);moved=true;}
    if(max==2){
     centerY=(touchY[0]+touchY[1])*.5f;
     if(mode==WIFI){
      spanX=touchX[0]-touchX[1];spanY=touchY[0]-touchY[1];
      sx=(touchX[0]+touchX[1])*.5f;sy=centerY;
      motion.reset(sx/scale,sy/scale,e.getEventTime());
     }
    }
   }else if(a==MotionEvent.ACTION_MOVE&&mode!=WIFI){
    // After a third finger joins, only draw contacts until all fingers lift.
    if(n==1&&max==1){
     float u=touchX[0],v=touchY[0];
     if(Math.hypot(u-sx,v-sy)>dp(2)){moved=true;timer.removeCallbacks(hold);}
     if(moved||drag!=0){
      float gain=speed*.022f/scale;
      rx+=(u-x)*gain;ry+=(v-y)*gain;
      int dx=(int)rx,dy=(int)ry;rx-=dx;ry-=dy;
      if(dx!=0||dy!=0)send(dx,dy,0);
      x=u;y=v;
     }
    }else if(n==2&&max==2){
     float nextY=(touchY[0]+touchY[1])*.5f;
     scroll+=(nextY-centerY)/dp(17);centerY=nextY;
     int first=e.findPointerIndex(firstId);
     if(Math.abs(scroll)>.28||first<0||Math.hypot(touchX[first]-sx,touchY[first]-sy)>dp(6))moved=true;
     int steps=(int)scroll;
     if(steps!=0){send(0,0,steps);scrollTick();scroll-=steps;}
    }
   }
   invalidate();return true;
  }
 }
 public static class Link extends Service{
  static volatile String info="等待连接";
  static volatile boolean active;
  volatile BluetoothSocket current;
  public IBinder onBind(Intent i){return null;}
  void close(){BluetoothSocket old=current;current=null;if(old!=null)try{old.close();}catch(Exception ignored){}}
  public void onDestroy(){active=false;close();info="连接已停止，选择触控设备可重试";super.onDestroy();}
  public int onStartCommand(Intent i,int flags,int id){
   NotificationManager nm=getSystemService(NotificationManager.class);
   nm.createNotificationChannel(new NotificationChannel("link","蓝牙连接",2));
   startForeground(1,new Notification.Builder(this,"link").setSmallIcon(getApplicationInfo().icon).setContentTitle("Glide · 接收模式").setContentText("点此管理连接").setContentIntent(PendingIntent.getActivity(this,1,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
   close();active=true;info="正在连接…";
   try{
    BluetoothDevice d=BluetoothAdapter.getDefaultAdapter().getRemoteDevice(i.getStringExtra("address"));
    BluetoothSocket socket=d.createRfcommSocketToServiceRecord(LINK);
    current=socket;
    new Thread(()->{
     try{
      socket.connect();
      InputStream in=socket.getInputStream();OutputStream out=socket.getOutputStream();
      long last=0;
      while(socket==current){
       long t=SystemClock.elapsedRealtime();out.write(71);if(in.read()!=76)break;
       long ms=SystemClock.elapsedRealtime()-t;
       if(t-last>1000){last=t;info="已连接 · "+d.getName()+"   蓝牙往返 "+ms+" ms\n可返回桌面，使用结束后请停止连接。";android.util.Log.i("GlideLink","rtt="+ms);}
       Thread.sleep(30);
      }
     }catch(Exception e){android.util.Log.i("GlideLink","disconnected "+e.getClass().getSimpleName());}
     finally{if(socket==current)stopSelf(id);}
    }).start();
   }catch(Exception e){stopSelf(id);}
   return START_NOT_STICKY;
  }
 }
}
