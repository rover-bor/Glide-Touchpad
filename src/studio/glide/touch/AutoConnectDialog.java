package studio.glide.touch;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

final class AutoConnectDialog extends Dialog {
 final Main a;
 final LinearLayout body;
 final List<String> ids;
 String selected,last;
 boolean editing;

 AutoConnectDialog(Main activity){
  super(activity);a=activity;
  requestWindowFeature(Window.FEATURE_NO_TITLE);
  setCanceledOnTouchOutside(true);
  body=a.row(true);
  body.setPadding(a.dp(20),a.dp(14),a.dp(20),a.dp(20));
  ScrollView scroll=new ScrollView(a);scroll.addView(body,-1,-2);
  setContentView(scroll);
  Window w=getWindow();w.setBackgroundDrawable(a.box(a.bg,26));
  w.setLayout(Math.min(a.dp(396),a.dp(a.getResources().getConfiguration().screenWidthDp-28)),-2);
  a.wake(w);
  ids=new ArrayList<>(a.savedPeers().getAll().keySet());
  ids.sort(Comparator.comparing(a::peerName));
  last=selected=a.autoTarget();
  render();
 }
 TextView left(String value,int size,int color){
  TextView t=a.label(value,size,color);
  t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  t.setEllipsize(TextUtils.TruncateAt.END);return t;
 }
 void help(String text){
  TextView sub=left(text,13,a.muted);sub.setSingleLine(false);sub.setLineSpacing(a.dp(3),1);
  a.add(body,sub,-1,-2,0);
 }
 TextView action(String text,int color,int fill){
  TextView button=a.label(text,15,color);
  button.setBackground(a.box(fill,22));return button;
 }
 void render(){
  body.removeAllViews();
  Switch enabled=a.styledSwitch("自动连接",selected!=null);
  enabled.setTextSize(20);enabled.setPadding(0,0,0,0);enabled.setEnabled(!ids.isEmpty());
  enabled.setOnCheckedChangeListener((v,on)->{
   selected=on?(last!=null?last:ids.get(0)):null;
   render();
  });
  a.add(body,enabled,-1,44,0);
  if(ids.isEmpty()){
   help("还没有配对设备。首次手动连接时，请在接收端核对配对码并勾选「记住设备」。");
  }else{
   help(a.receive?"打开接收端时，自动等待选中的触控板。":"打开触控板时，自动连接选中的接收端。");
   a.gap(body,10);
   LinearLayout header=a.row(false);
   a.add(header,left(a.receive?"已配对的触控板":"已配对的接收端",13,a.muted),0,40,1);
   TextView manage=a.label(editing?"取消管理":"管理",13,a.mint);
   manage.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
   manage.setOnClickListener(v->{editing=!editing;render();});
   a.add(header,manage,72,40,0);a.add(body,header,-1,-2,0);
   for(String id:ids){device(id);a.gap(body,6);}
  }
  a.gap(body,12);
  TextView done=action("完成",a.bg,a.mint);
  done.setOnClickListener(v->{
   if(!Objects.equals(selected,a.autoTarget()))a.selectTarget(selected==null?"":selected);
   dismiss();
  });
  a.add(body,done,-1,46,0);
 }
 void device(String id){
  boolean chosen=id.equals(selected);
  LinearLayout item=a.row(false);
  item.setPadding(a.dp(14),0,a.dp(10),0);
  GradientDrawable fill=a.box(chosen?0xff1b3534:a.panel,18);
  if(chosen)fill.setStroke(a.dp(1),0xff418675);
  item.setBackground(fill);
  TextView icon=a.label("",1,a.mint);
  GradientDrawable outline=a.box(Color.TRANSPARENT,a.receive?5:4);
  outline.setStroke(a.dp(2),chosen?a.mint:a.muted);icon.setBackground(outline);
  icon.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
  icon.setText("━");icon.setTextSize(8);icon.setTextColor(chosen?a.mint:a.muted);
  a.add(item,icon,a.receive?17:28,a.receive?28:21,0);a.gap(item,13);
  LinearLayout text=a.row(true);
  String name=a.peerName(id);
  a.add(text,left(name.isEmpty()?(a.receive?"触控板":"接收端"):name,16,a.white),-1,25,0);
  boolean current=a.direct!=null&&a.direct.connected&&id.equals(a.direct.peerId);
  String status=current?"已连接":chosen?"自动连接":"已配对";
  if(a.receive&&PadTrust.PREVIEW.equals(a.trustedPads.getString(id,"")))status+=" · 仅预览";
  a.add(text,left(status+"  ·  "+id.substring(0,6),12,chosen?a.mint:a.muted),-1,20,0);
  a.add(item,text,0,-2,1);
  if(editing){
   TextView forget=a.label("忘记",14,0xffffaaa4);forget.setOnClickListener(v->confirmForget(id));
   a.add(item,forget,54,48,0);
  }else{
   RadioButton radio=new RadioButton(a);radio.setChecked(chosen);
   radio.setButtonTintList(android.content.res.ColorStateList.valueOf(chosen?a.mint:a.muted));
   radio.setClickable(false);radio.setFocusable(false);a.add(item,radio,36,48,0);
   item.setSelected(chosen);
   item.setOnClickListener(v->{selected=last=id;render();});
  }
  a.add(body,item,-1,72,0);
 }
 void confirmForget(String id){
  body.removeAllViews();
  a.add(body,left("忘记设备？",20,a.white),-1,46,0);
  help("将断开与「"+a.peerLabel(id)+"」的连接。下次使用时需重新核对配对码。");
  a.gap(body,22);LinearLayout bar=a.row(false);
  TextView no=action("取消",a.white,a.panel),yes=action("忘记",0xffffb1a9,0xff452a2b);
  no.setOnClickListener(v->render());
  yes.setOnClickListener(v->{
   a.forgetPeer(id);ids.remove(id);
   if(id.equals(last))last=null;
   if(id.equals(selected))selected=null;
   editing=false;render();
  });
  a.add(bar,no,0,46,1);a.gap(bar,10);a.add(bar,yes,0,46,1);a.add(body,bar,-1,-2,0);
 }
}
