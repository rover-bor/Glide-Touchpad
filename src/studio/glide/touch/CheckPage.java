package studio.glide.touch;

import android.app.Dialog;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** Receives native USB/Bluetooth mouse events, or decoded Wi-Fi commands in an isolated test surface. */
final class CheckPage extends Dialog {
 final Main a;
 final String[] labels={"移动","左键","右键","上滑","下滑","左滑","右滑"};
 final int count;
 final int[] total=new int[labels.length];
 final TextView[] values=new TextView[labels.length], captions=new TextView[labels.length];
 final TextView progress,details;
 final Board board;
 final int slate=0xff1b2931;
 int keys,last=-1,done;
 boolean network;
 float x=-1,y=-1,scrollPosition;
 long flash;
 CheckPage(Main owner){
  super(owner,android.R.style.Theme_Material_NoActionBar);
  a=owner;count=a.mode==Main.WIFI?7:5;
  getWindow().setStatusBarColor(a.bg);getWindow().setNavigationBarColor(a.bg);
  LinearLayout root=a.row(true);root.setBackgroundColor(a.bg);
  int edge=a.dp(14);
  root.setPadding(edge,edge,edge,edge);
  if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
   android.graphics.Insets pad=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(edge+pad.left,a.dp(6)+pad.top,edge+pad.right,a.dp(6)+pad.bottom);return i;});
  LinearLayout top=a.row(false);
  TextView back=a.label("‹  返回",15,a.mint);back.setOnClickListener(v->dismiss());a.add(top,back,64,-1,0);
  progress=a.label("功能测试   0 / "+count,17,a.white);a.add(top,progress,0,-1,1);
  TextView reset=a.label("重置",14,a.mint);reset.setOnClickListener(v->reset());a.add(top,reset,60,-1,0);
  a.add(root,top,-1,44,0);
  LinearLayout indicators=a.row(false);
  for(int i=0;i<count;i++){
   LinearLayout col=a.row(true);
   col.setGravity(Gravity.CENTER);col.setBackground(a.box(slate,14));
   values[i]=a.label("0",17,a.white);captions[i]=a.label(labels[i],12,a.muted);
   a.add(col,values[i],-1,25,0);a.add(col,captions[i],-1,20,0);
   a.add(indicators,col,0,-1,1);if(i<count-1)a.gap(indicators,5);
  }
  a.add(root,indicators,-1,60,0);a.gap(root,9);
  board=new Board();a.add(root,board,-1,0,1);
  details=a.label("",12,a.muted);a.add(root,details,-1,36,0);
  setContentView(root);reset();
  setOnDismissListener(dialog->{
   if(a.check==this)a.check=null;
   if(CursorService.running!=null)CursorService.running.testMode(false);
  });
 }
 void open(){
  show();a.wake(getWindow());getWindow().setLayout(-1,-1);
  if(CursorService.running!=null)CursorService.running.testMode(true);
 }
 String directions(){return count==7?"上下左右滑动":"上下滑动";}
 void reset(){
  for(int i=0;i<count;i++){
   total[i]=0;values[i].setText("0");values[i].setTextColor(a.white);
   captions[i].setText(labels[i]);captions[i].setTextColor(a.muted);
   ((View)values[i].getParent()).setBackground(a.box(slate,14));
  }
  done=keys=0;last=-1;flash=0;scrollPosition=0;x=y=-1;
  board.length=0;
  progress.setText("功能测试   0 / "+count);
  details.setText(a.modesList[a.mode]+"  ·  在点阵区移动，双指"+directions());
  board.invalidate();
 }
 void mark(int i,int amount){
  if(amount<1)return;
  if(total[i]==0){
   done++;progress.setText((done==count?"全部通过":"功能测试")+"   "+done+" / "+count);
   values[i].setTextColor(a.mint);captions[i].setTextColor(a.mint);if(count==5)captions[i].setText("✓ "+labels[i]);
   ((View)values[i].getParent()).setBackground(a.box(0xff193e39,14));
  }
  total[i]+=amount;
  values[i].setText(String.valueOf(total[i]));
  if(i!=0){flash=SystemClock.uptimeMillis();last=i;}
  board.invalidate();
 }
 void position(float u,float v,boolean moved){
  if(board.getWidth()<2)return;
  float nx=Math.max(0,Math.min(board.getWidth()-1,u)),ny=Math.max(0,Math.min(board.getHeight()-1,v));
  if(moved&&(x!=nx||y!=ny)){
   mark(0,1);
   int k=board.length++%board.xs.length;board.xs[k]=nx;board.ys[k]=ny;
  }
  x=nx;y=ny;
  details.setText((network?"Wi-Fi Direct":a.mode==Main.USB?"USB 鼠标":"系统鼠标")+"    X "+(int)x+"    Y "+(int)y+"    滚动 "+(int)scrollPosition);
  board.invalidate();
 }
 void buttons(int b){
  int pressed=b&~keys;
  if((pressed&1)!=0)mark(1,1);
  if((pressed&2)!=0)mark(2,1);
  keys=b;
 }
 void wheel(float w){
  if(w==0)return;
  int count=Math.max(1,Math.round(Math.abs(w)));scrollPosition+=Math.signum(w)*count;
  mark(w<0?3:4,count);
 }
 void receive(int frame){
  if(!isShowing())return;
  network=true;
  if(x<0){x=board.getWidth()*.5f;y=board.getHeight()*.5f;}
  int type=frame>>>24,dx=Frames.dx(frame),dy=Frames.dy(frame);
  if(type==Frames.PREVIOUS||type==Frames.NEXT){
   details.setText(type==Frames.PREVIOUS?"已收到四指右滑 · 上一个应用":"已收到四指左滑 · 下一个应用");
   return;
  }
  if(type==Frames.HOME||type==Frames.RECENTS){
   details.setText(type==Frames.HOME?"已收到三指上滑 · 返回桌面":"已收到三指悬停 · 最近任务");
   return;
  }
  if(type==Frames.PAN_END)return;
  if(type==Frames.PAN){
   if(dx!=0)mark(dx<0?5:6,1);
   else wheel(Math.signum(dy));
   position(x,y,false);
  }else{
   buttons(type);
   position(x+dx*a.scale/Frames.UNIT,y+dy*a.scale/Frames.UNIT,dx!=0||dy!=0);
  }
 }
 boolean handle(MotionEvent e){
  if(!e.isFromSource(InputDevice.SOURCE_MOUSE))return false;
  int[] p=new int[2];board.getLocationOnScreen(p);
  float u=e.getRawX()-p[0],v=e.getRawY()-p[1];
  int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)keys=0;
  if(u<0||v<0||u>=board.getWidth()||v>=board.getHeight())return false;
  network=false;
  int b=e.getButtonState()&3;
  if(action==MotionEvent.ACTION_BUTTON_PRESS)b|=e.getActionButton()&3;
  if(action==MotionEvent.ACTION_BUTTON_RELEASE)b&=~e.getActionButton();
  if(action==MotionEvent.ACTION_DOWN&&b==0)b=1;
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)b=0;
  buttons(b);
  if(action==MotionEvent.ACTION_SCROLL)wheel(e.getAxisValue(MotionEvent.AXIS_VSCROLL));
  position(u,v,action==MotionEvent.ACTION_HOVER_MOVE||action==MotionEvent.ACTION_MOVE);
  return true;
 }
 public boolean dispatchKeyEvent(KeyEvent e){
  if(e.getKeyCode()==KeyEvent.KEYCODE_BACK&&e.isFromSource(InputDevice.SOURCE_MOUSE)){
   if(e.getAction()==KeyEvent.ACTION_DOWN&&(keys&2)==0&&SystemClock.uptimeMillis()-flash>120)mark(2,1);
   return true;
  }
  return super.dispatchKeyEvent(e);
 }
 public boolean dispatchTouchEvent(MotionEvent e){return handle(e)||super.dispatchTouchEvent(e);}
 public boolean dispatchGenericMotionEvent(MotionEvent e){return handle(e)||super.dispatchGenericMotionEvent(e);}
 class Board extends View{
  final MouseIcon icon=new MouseIcon(a);
  final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
  final float[] xs=new float[80],ys=new float[80];int length;
  Board(){super(a);setBackground(a.box(0xff142229,22));setClipToOutline(true);setContentDescription("测试区");}
  protected void onSizeChanged(int w,int h,int oldW,int oldH){
   if(x>=0&&oldW>0&&oldH>0){x*=w/(float)oldW;y*=h/(float)oldH;}length=0;
  }
  protected void onDraw(Canvas c){
   int w=getWidth(),h=getHeight();float d=a.scale;
   ink.setStyle(Paint.Style.FILL);ink.setColor(0xff344650);
   for(float u=10*d;u<w;u+=20*d)for(float v=10*d;v<h;v+=20*d)c.drawCircle(u,v,d,ink);
   ink.setTextAlign(Paint.Align.CENTER);ink.setTextSize(14*d);
   if(x<0){
    ink.setColor(a.white);c.drawText("把光标移入点阵区",w/2,h/2-4*d,ink);
    ink.setTextSize(12*d);ink.setColor(a.muted);
    c.drawText("左右键分别点击，双指"+directions(),w/2,h/2+19*d,ink);
   }
   ink.setStrokeWidth(2*d);ink.setStrokeCap(Paint.Cap.ROUND);
   for(int j=1;j<Math.min(length,xs.length);j++){
    int k=(length-j)%xs.length,o=(k+xs.length-1)%xs.length;
    ink.setColor(a.mint);ink.setAlpha(200-2*j);c.drawLine(xs[k],ys[k],xs[o],ys[o],ink);
   }
   if(x>=0){
    ink.setColor(0x5068f8c4);ink.setStrokeWidth(d*.6f);
    c.drawLine(x,0,x,h,ink);c.drawLine(0,y,w,y,ink);
    ink.setColor(a.mint);c.drawCircle(x,y,4*d,ink);
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2*d);c.drawCircle(x,y,(keys==0?12:18)*d,ink);
    ink.setStyle(Paint.Style.FILL);
    if(network)icon.draw(c,x,y);
   }
   ink.setColor(0xff64818a);
   for(int i=0;i<9;i++)c.drawCircle(w-16*d,h*(i+1)/10f,2*d,ink);
   ink.setColor(a.mint);c.drawCircle(w-16*d,h*(.5f+.38f*(float)Math.tanh(scrollPosition*.15)),4*d,ink);
   if(last>0&&SystemClock.uptimeMillis()-flash<640){
    ink.setTextSize(16*d);c.drawText(last==3?"↑ 上滑":last==4?"↓ 下滑":last==5?"← 左滑":last==6?"→ 右滑":labels[last]+"点击",w/2,27*d,ink);
    postInvalidateDelayed(650);
   }
  }
 }
}
