package studio.glide.touch;

import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;

public final class CursorService extends AccessibilityService {
 static CursorService running;
 WindowManager wm;
 Pointer arrow;
 Direct session;
 int buttons,scroll,generation;
 boolean busy;
 float px,py;
 GestureDescription.StrokeDescription stroke;
 final Handler handler=new Handler(Looper.getMainLooper());
 final Runnable flushScroll=this::pump;
 public void onAccessibilityEvent(AccessibilityEvent e){}
 public void onInterrupt(){terminate();}
 protected void onServiceConnected(){
  running=this;wm=getSystemService(WindowManager.class);
 }
 public void onDestroy(){terminate();if(running==this)running=null;super.onDestroy();}
 void terminate(){if(session!=null)session.end("手势服务已停止");hide();}
 void testMode(boolean testing){
  if(arrow==null)return;
  arrow.setVisibility(testing?View.INVISIBLE:View.VISIBLE);
  buttons=scroll=0;
  if(stroke!=null&&!busy)pump();
 }
 boolean show(Direct d){
  if(session!=null||getSystemService(KeyguardManager.class).isDeviceLocked())return false;
  session=d;
  try{
   arrow=new Pointer(this);
   WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
   p.gravity=Gravity.TOP|Gravity.LEFT;p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
   if(Build.VERSION.SDK_INT>=30)p.setFitInsetsTypes(0);
   wm.addView(arrow,p);
   return true;
  }catch(Exception e){hide();return false;}
 }
 void hide(){
  generation++;handler.removeCallbacksAndMessages(null);
  if(stroke!=null){
   try{Path path=new Path();path.moveTo(px,py);
    dispatchGesture(new GestureDescription.Builder().addStroke(stroke.continueStroke(path,0,1,false)).build(),null,null);
   }catch(Exception ignored){}
  }
  if(arrow!=null)try{wm.removeView(arrow);}catch(Exception ignored){}
  arrow=null;session=null;buttons=scroll=0;busy=false;stroke=null;
 }
 void input(Direct d,int frame){
  if(session!=d||arrow==null)return;
  if(getSystemService(KeyguardManager.class).isDeviceLocked()){terminate();return;}
  int next=frame>>>24;
  arrow.move(frame);
  boolean back=(next&2)!=0&&(buttons&2)==0;
  buttons=next;
  if(back){performGlobalAction(GLOBAL_ACTION_BACK);return;}
  int wheel=(byte)frame;
  if(wheel!=0){
   scroll=Math.max(-10,Math.min(10,scroll+wheel));
   handler.removeCallbacks(flushScroll);handler.postDelayed(flushScroll,24);
  }else pump();
 }
 void pump(){
  if(busy||arrow==null||arrow.getWidth()==0)return;
  float x=arrow.x,y=arrow.y;
  boolean down=(buttons&1)!=0;
  Path path=new Path();
  GestureDescription.StrokeDescription step;
  try{
   if(stroke!=null){
    if(down&&px==x&&py==y)return;
    path.moveTo(px,py);
    if(px!=x||py!=y)path.lineTo(x,y);
    step=stroke.continueStroke(path,0,16,down);
   }else if(down){
    path.moveTo(x,y);
    step=new GestureDescription.StrokeDescription(path,0,16,true);
   }else if(scroll!=0){
    float length=Math.min(arrow.getHeight()*.52f,Math.abs(scroll)*60*arrow.density);
    float middle=Math.max(length/2+3,Math.min(arrow.getHeight()-length/2-3,y));
    float dy=Math.signum(scroll)*length/2;
    path.moveTo(x,middle-dy);path.lineTo(x,middle+dy);scroll=0;
    step=new GestureDescription.StrokeDescription(path,0,115);
   }else return;
   px=x;py=y;stroke=down?step:null;busy=true;
   int token=generation;
   boolean ok=dispatchGesture(new GestureDescription.Builder().addStroke(step).build(),new GestureResultCallback(){
    public void onCompleted(GestureDescription g){if(token==generation){busy=false;pump();}}
    public void onCancelled(GestureDescription g){if(token==generation){busy=false;stroke=null;buttons=0;}}
   },handler);
   if(!ok){busy=false;stroke=null;}
  }catch(Exception err){busy=false;stroke=null;buttons=0;}
 }
 static class Pointer extends View{
  final float density;
  float x,y;
  final MouseIcon icon;
  Pointer(Context c){
   super(c);density=getResources().getDisplayMetrics().density;
   icon=new MouseIcon(c);
   setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }
  protected void onSizeChanged(int w,int h,int oldW,int oldH){
   x=oldW>0?x*w/oldW:w*.5f;y=oldH>0?y*h/oldH:h*.5f;
  }
  void move(int frame){
   float gain=density*1.45f;
   x=Math.max(1,Math.min(getWidth()-2,x+gain*(byte)(frame>>16)));
   y=Math.max(1,Math.min(getHeight()-2,y+gain*(byte)(frame>>8)));
   invalidate();
  }
  protected void onDraw(Canvas c){
   icon.draw(c,x,y);
  }
 }
}
