package studio.glide.touch;

import android.app.KeyguardManager;
import android.os.SystemClock;
import android.widget.TextView;
import android.view.View;

/** A single, locally confirmed drag on the current Wi-Fi pointer. */
final class DragCheck implements Runnable {
 final Main a;
 final Direct link;
 final GlideDialog prompt;
 final TextView move;
 boolean down;
 long started;
 int steps;
 DragCheck(Main owner){
  a=owner;link=a.direct;
  move=a.label("仅移动指针",15,a.mint);move.setMinimumHeight(a.dp(44));
  prompt=new GlideDialog(a,"测试指针")
   .message("请先把平板光标放在测试窗口空白处。拖动测试会在当前位置按住 2 秒，再向右移动一小段并松开。请避开文件和按钮。")
   .extra(move)
   .negative("取消",null).submit("按住再拖动",v->start());
  move.setOnClickListener(v->{
   prompt.dismiss();
   if(link==a.direct&&a.linked())a.movePointer();
  });
  prompt.afterDismiss=this::stop;
  prompt.open();
 }
 void start(){
  if(a.dragCheck!=null)return;
  if(link!=a.direct||!a.linked()||!link.remember||link.closed||a.wifiMac()){
   a.note("请先建立已信任的普通 Wi-Fi 直连");prompt.dismiss();return;
  }
  a.dragCheck=this;prompt.primaryButton.setEnabled(false);
  move.setVisibility(View.GONE);
  prompt.primaryButton.setText("按住中…");started=SystemClock.uptimeMillis();
  down=true;a.wifi(1,0,0);
  if(a.dragCheck==this)a.timer.postDelayed(this,2000);
 }
 public void run(){
  if(a.dragCheck!=this)return;
  if(!prompt.isShowing()||!prompt.getWindow().getDecorView().hasWindowFocus()||
     !a.visible||a.direct!=link||link.closed||!a.linked()||a.wifiMac()||
     a.getSystemService(KeyguardManager.class).isDeviceLocked()||SystemClock.uptimeMillis()-started>4000){
   stop();return;
  }
  if(steps==24){stop();a.note("已松开，请核对 Mac 测试窗口");return;}
  if(steps++==0)prompt.primaryButton.setText("向右拖动…");
  a.wifi(1,3*Frames.UNIT,0);
  if(a.dragCheck==this)a.timer.postDelayed(this,32);
 }
 void stop(){
  a.timer.removeCallbacks(this);
  if(a.dragCheck==this)a.dragCheck=null;
  boolean release=down;down=false;
  if(release&&link==a.direct&&link.connected&&!link.closed)a.wifi(0,0,0);
  if(prompt.isShowing())prompt.dismiss();
 }
}
