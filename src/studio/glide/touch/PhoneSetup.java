package studio.glide.touch;

import android.app.KeyguardManager;
import android.net.Network;
import android.os.Build;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import static studio.glide.touch.PhoneConsent.Result;

/** Visible, local phone controls only. No incoming requests or background retries. */
final class PhoneSetup {
 private static final int INTRO=0,ADDRESS=1,PAIR=2,CONFIRM=3,CLEANUP=4;
 final Main a;
 private GlideDialog panel;
 private EditText address,port,code;
 private TextView feedback;
 private TabletAddress tablet;
 private PhoneGrant session;
 private PhoneGrant.Task task;
 private long confirmAfter;
 private int page;
 private boolean resume;
 private final Runnable expire=()->finish("临时配对已超时，请在平板核对结果");
 private final Runnable timeout=()->finish("等待超时，请在平板核对结果");
 PhoneSetup(Main a){this.a=a;}

 void row(LinearLayout layout){
  LinearLayout line=a.row(false);line.setBackground(a.box(a.panel,16));
  line.setPadding(a.dp(12),0,a.dp(12),0);
  a.add(line,a.label("手机辅助授权",14,a.white),-2,-1,0);
  TextView label=a.label("平板重启恢复",13,a.mint);
  label.setGravity(android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL);
  a.add(line,label,0,-1,1);a.gap(line,8);a.add(line,a.label("›",20,a.muted),-2,-1,0);
  a.gap(layout,7);a.add(layout,line,-1,44,0);
  line.setOnClickListener(v->open());
 }
 boolean showing(){return panel!=null;}
 private boolean sender(){return !a.receive&&a.mode==Main.WIFI;}
 private boolean visible(){return a.visible&&!a.isFinishing()&&!a.isDestroyed();}
 private boolean unlocked(){return !a.getSystemService(KeyguardManager.class).isDeviceLocked();}
 private boolean focused(){return panel!=null&&panel.isShowing()&&panel.primaryButton.hasWindowFocus();}
 private boolean ready(){return visible()&&sender()&&unlocked()&&focused();}
 private void open(){
  if(showing()||!visible()||!sender()||!unlocked())return;
  if(Build.VERSION.SDK_INT<30){
   new GlideDialog(a,"手机辅助授权").message("请用 Android 11 或更高版本的手机和平板。也可以在平板的设置向导中选择手动使用。")
    .positive("知道了",null).open();return;
  }
  resume=a.active()||a.timer.hasCallbacks(a.autoStart);
  a.timer.removeCallbacks(a.autoStart);
  GlideDialog ui=new GlideDialog(a,"手机辅助授权");panel=ui;
  ui.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  ui.negative("返回",null).submit("下一步",v->next());
  ui.primaryButton.setFilterTouchesWhenObscured(true);
  ui.negativeButton.setOnClickListener(v->back());
  ui.setOnCancelListener(d->{if(session!=null&&visible())a.note("请恢复平板设置并忘记 GlidePhone@setup");});
  ui.afterDismiss=()->{
   if(panel!=ui)return;
   stop();clearFields();tablet=null;panel=null;
   if(resume&&visible()&&sender()&&!a.active())a.scheduleAuto();
  };
  page=INTRO;ui.open();intro();
  ui.primaryButton.getViewTreeObserver().addOnWindowFocusChangeListener(focus->{
   if(!focus&&panel==ui&&ui.isShowing()&&session!=null)finish("授权已中断，请在平板核对结果");
  });
 }
 void pause(){
  if(code!=null)code.setText("");
  if(session!=null)finish("手机已离开授权页，请在平板核对结果");
 }
 void leave(){
  stop();
  if(panel!=null)panel.dismiss();
 }
 private void stop(){
  a.timer.removeCallbacks(timeout);a.timer.removeCallbacks(expire);
  if(session!=null){session.close();session=null;}
  if(task!=null){task.cancel();task=null;}
 }
 private void clearFields(){
  if(code!=null)code.setText("");
  address=port=code=null;feedback=null;
 }
 private void screen(int step,String title,String text,String primary){
  page=step;
  android.util.Log.i("GlideSetup","Phone wizard step "+step);
  clearFields();
  panel.body.removeAllViews();
  panel.heading.setText("手机辅助授权");
  panel.setCanceledOnTouchOutside(step<PAIR);
  panel.negativeButton.setText(step==CONFIRM?"结束并清理":step==INTRO?"返回":"上一步");
  panel.negativeButton.setVisibility(step==CLEANUP?View.GONE:View.VISIBLE);
  panel.primaryButton.setText(primary);
  panel.primaryButton.setEnabled(true);
  panel.primaryButton.setAlpha(1f);
  TextView heading=panel.text(step+" / 4    "+title,17,a.white);
  if(step==INTRO)heading.setText(title);
  a.add(panel.body,heading,-1,-2,0);a.gap(panel.body,8);
  panel.message(text);
  ScrollView scroll=(ScrollView)panel.body.getParent();
  scroll.setScrollbarFadingEnabled(false);scroll.post(()->scroll.scrollTo(0,0));
 }
 private void intro(){
  screen(INTRO,"让平板重启后恢复设置",
   "只在你自己的两台设备上操作。请在平板主用户打开「接收端 → Wi-Fi Direct → 设置向导 → 重启恢复 → 用手机辅助授权」。已有权限可直接跳过。"+
   "\n\n两端连同一可信 Wi-Fi。配对会临时信任本手机的调试密钥。手机需要你再次确认，才会为平板 Glide 申请「修改安全系统设置」。普通触控可跳过。",a.active()?"暂停直连并继续":"开始设置");
 }
 private EditText field(String hint,boolean numeric,boolean secret){
  EditText field=a.localMac.input(hint,32,secret);
  // Reject malformed data instead of silently truncating or changing pasted ports.
  field.setFilters(new android.text.InputFilter[0]);
  if(!secret)field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|
    InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
  if(numeric)field.setRawInputType(InputType.TYPE_CLASS_NUMBER|(secret?InputType.TYPE_NUMBER_VARIATION_PASSWORD:0));
  field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NEXT);
  panel.extra(field);return field;
 }
 private void notice(){
  feedback=panel.text("",13,0xffffd597);feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  panel.extra(feedback);
 }
 private void addressPage(){
  panel.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  screen(ADDRESS,"填写平板地址","打开平板「开发者选项 → 无线调试」。在主页找到「IP 地址和端口」，把冒号前后的数字分开填，也可把整行粘贴到第一格。","下一步");
  address=field("平板 IPv4 地址",false,false);
  port=field("主页连接端口",true,false);
  if(tablet!=null){address.setText(tablet.host);port.setText(String.valueOf(tablet.port));}
  notice();
 }
 private void pairPage(){
  screen(PAIR,"临时配对","平板主页  "+tablet+"\n\n点平板「使用配对码配对设备」，保持弹窗打开。确认 IP 与上面相同，填写弹窗端口和 6 位码。不要把码发给别人。","仅配对");
  port=field("弹窗配对端口",true,false);
  code=field("6 位配对码",true,true);
  code.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
  notice();
 }
 private void confirmPage(boolean again){
  screen(CONFIRM,again?"平板系统拒绝了授权":"已配对，核对授权对象",
   "平板  "+tablet+"\n轻触 Glide  ·  studio.glide.touch.debug\n\n"+
   (again?"可结束并手动使用。仅在自己的 OPPO 平板上，若愿意暂时放宽全机限制，可在英文开发者选项的 Autofill 上方临时打开「Disable system optimization」。可能增加耗电。受管理设备请联系管理员。"+
    "\n\n保持手机在本页，再确认一次。无论结果如何，立即把开关关回。":
    "只申请平板主用户的「修改安全系统设置」权限。权限范围较大，重启后仍有效。请先保持系统优化原样。授权后仍需在平板选择要恢复的功能。"+
    "\n\n请在 5 分钟内确认。完成或取消后，在平板忘记 GlidePhone@setup。"),
   again?"再申请一次":"仅授权平板 Glide");
  // A second tap on the pairing button must never submit a grant.
  confirmAfter=SystemClock.elapsedRealtime()+850;
  panel.primaryButton.setEnabled(false);panel.primaryButton.setAlpha(.55f);
  GlideDialog current=panel;
  a.timer.postDelayed(()->{
   if(panel==current&&page==CONFIRM&&task==null&&SystemClock.elapsedRealtime()>=confirmAfter){
    panel.primaryButton.setEnabled(true);panel.primaryButton.setAlpha(1);
   }
  },860);
 }
 private void finish(String outcome){
  stop();
  if(panel==null)return;
  screen(CLEANUP,"检查平板并清理配对",outcome+"。如改过系统优化，请先恢复原状。"+
   "\n\n① 在平板「无线调试 → 已配对的设备」中，只忘记 GlidePhone@setup，保留 Glide@localhost。"+
   "\n\n② 回到平板向导，点「已清理，检查权限」。以平板结果为准，再按需开启恢复选项。","完成");
 }
 private void back(){
  if(!visible())return;
  if(session!=null){finish("已停止等待，已提交的请求可能仍会生效");return;}
  if(page==PAIR)addressPage();
  else if(page==ADDRESS)intro();
  else panel.dismiss();
 }
 private void next(){
  if(!ready()||task!=null)return;
  if(page==INTRO){
   if(a.active())a.endTransport("手机辅助授权期间已暂停直连");
   addressPage();return;
  }
  if(page==CLEANUP){panel.dismiss();return;}
  if(a.active()){a.note("请先暂停直连");return;}
  if(page==ADDRESS){
   tablet=TabletAddress.parse(address.getText().toString(),port.getText().toString());
   if(tablet==null){feedback.setText("请核对主页的局域网 IPv4 地址和连接端口。");return;}
   if(PhoneGrant.network(a,tablet)==null){feedback.setText("请让两端连接同一 Wi-Fi 网段，核对地址并检查 VPN。");return;}
   pairPage();return;
  }
  if(page==PAIR){
   int p=tablet.pairingPort(port.getText().toString());
   if(p==0){feedback.setText("请填弹窗中的配对端口，和主页端口不同。");return;}
   String secret=code.getText().toString();
   if(!TabletAddress.validCode(secret)){feedback.setText("请输入弹窗中的 6 位数字。");return;}
   Network wifi=PhoneGrant.network(a,tablet);
   if(wifi==null){feedback.setText("请检查两端是否在同一 Wi-Fi 网段。");return;}
   code.setText("");code.setEnabled(false);port.setEnabled(false);
   a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(code.getWindowToken(),0);
   session=new PhoneGrant(this,tablet,wifi);
   a.timer.postDelayed(expire,PhoneConsent.LIFETIME);
   launch(session.new Task(p,secret));return;
  }
  if(page==CONFIRM&&session!=null&&SystemClock.elapsedRealtime()>=confirmAfter){
   if(!session.sameNetwork()||!session.consent.confirm(SystemClock.elapsedRealtime())){
    finish("网络已变化或确认已过期");return;
   }
   launch(session.new Task(0,null));
  }
 }
 private void launch(PhoneGrant.Task op){
  task=op;
  panel.primaryButton.setEnabled(false);
  panel.primaryButton.setText(op.pairing()?"正在配对…":"正在请求授权…");
  panel.negativeButton.setText("停止等待");
  a.timer.postDelayed(timeout,op.pairing()?20000:RecoveryPermission.TIMEOUT_MS);
  op.start();
 }
 // The worker waits for the UI thread to recheck consent after connecting.
 boolean allowed(PhoneGrant.Task op){
  if(task!=op||session==null)return false;
  long now=SystemClock.elapsedRealtime();
  if(op.pairing())return page==PAIR&&ready()&&!a.active()&&session.consent.live(now)&&session.sameNetwork();
  return page==CONFIRM&&session.consent.submit(now,visible(),focused(),unlocked(),sender(),!a.active(),session.sameNetwork());
 }
 void finished(PhoneGrant.Task op,Result result){
  if(task!=op||session==null)return;
  task=null;a.timer.removeCallbacks(timeout);
  long now=SystemClock.elapsedRealtime();
  if(!ready()){finish("操作已中断");return;}
  if(result==Result.PAIRED&&session.consent.paired(now)){confirmPage(false);return;}
  if(session.consent.retry(result,now)){confirmPage(true);return;}
  switch(result){
   case FAILED:finish("配对未完成，请核对同一 Wi-Fi、两个端口和有效配对码");break;
   case DISCONNECTED:finish("未连上平板，请核对主页连接端口");break;
   case RESTRICTED:finish("系统仍拒绝授权，可以继续手动使用");break;
   case SENT:finish("请求已发送，请在平板检查权限");break;
   default:finish("未确认授权结果，请在平板核对");break;
  }
 }
}
