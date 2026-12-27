package studio.glide.touch;

import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import java.util.ArrayDeque;

public final class CursorService extends AccessibilityService {
 static CursorService running;
 WindowManager wm;
 Pointer arrow;
 Direct session;
 int buttons,generation;
 static class Pan {
  float dx,dy;
  boolean ended;
 }
 // Coalesce motion only within a single swipe while Android completes the previous segment.
 final ArrayDeque<Pan> pans=new ArrayDeque<>();
 boolean swiping;
 boolean busy;
 float px,py;
 GestureDescription.StrokeDescription stroke;
 final Handler handler=new Handler(Looper.getMainLooper());
 final Runnable idlePan=()->{
  Pan last=pans.peekLast();
  if(last!=null){last.ended=true;pump();}
 };
 void resetInput(){
  handler.removeCallbacks(idlePan);buttons=0;pans.clear();
 }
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
  resetInput();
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
  arrow=null;session=null;resetInput();busy=swiping=false;stroke=null;
 }
 void input(Direct d,int frame){
  if(session!=d||arrow==null)return;
  if(getSystemService(KeyguardManager.class).isDeviceLocked()){terminate();return;}
  int type=frame>>>24;
  if(type==Frames.PREVIOUS||type==Frames.NEXT){
   switchApp(type==Frames.PREVIOUS);return;
  }
  if(type==Frames.HOME||type==Frames.RECENTS){
   resetInput();
   if(stroke!=null&&!busy)pump();
   performGlobalAction(type==Frames.HOME?GLOBAL_ACTION_HOME:GLOBAL_ACTION_RECENTS);
   return;
  }
  if(type==Frames.PAN_END){
   handler.removeCallbacks(idlePan);idlePan.run();return;
  }
  if(type==Frames.PAN){
   if((buttons&1)!=0)return;
   Pan pan=pans.peekLast();
   if(pan==null||pan.ended){
    if(pans.size()>=8)return;
    pan=new Pan();pans.addLast(pan);
   }
   pan.dx+=Frames.dx(frame)*arrow.density/Frames.UNIT;
   pan.dy+=Frames.dy(frame)*arrow.density/Frames.UNIT;
   // A pause must not turn into a long press in the target app.
   handler.removeCallbacks(idlePan);handler.postDelayed(idlePan,180);
  }else{
   arrow.move(frame);
   boolean back=(type&2)!=0&&(buttons&2)==0;
   buttons=type;
   if(back){performGlobalAction(GLOBAL_ACTION_BACK);return;}
  }
  pump();
 }
 // Use Android's bottom-edge quick switch. The system owns the task order.
 void switchApp(boolean previous){
  if(Build.VERSION.SDK_INT<29||busy||stroke!=null||buttons!=0)return;
  WindowInsets insets=arrow.getRootWindowInsets();
  if(insets==null||insets.getSystemGestureInsets().left==0||insets.getSystemGestureInsets().right==0)return;
  int w=arrow.getWidth(),h=arrow.getHeight();
  if(w<2||h<2)return;
  float y=h-2*arrow.density;
  Path path=new Path();
  path.moveTo(w*(previous?.46f:.54f),y);
  path.lineTo(w*(previous?.83f:.17f),y);
  GestureDescription.StrokeDescription swipe=new GestureDescription.StrokeDescription(path,0,210);
  dispatchGesture(new GestureDescription.Builder().addStroke(swipe).build(),null,handler);
 }
 static float limit(float v,float min,float max){return Math.max(min,Math.min(max,v));}
 // Keep the target row/column under the pointer, leaving room for a page turn.
 float start(float at,float delta,int size){
  if(delta==0)return limit(at,1,size-2);
  return delta<0?limit(at,size*.60f,size*.90f):limit(at,size*.10f,size*.40f);
 }
 void pump(){
  if(busy||arrow==null||arrow.getWidth()==0)return;
  Pan pan=pans.peekFirst();
  boolean continuing=stroke!=null;
  boolean swipe=continuing?swiping:pan!=null;
  boolean down;
  float x,y;
  Path path=new Path();
  try{
   if(swipe){
    if(!continuing){
     // Ignore sub-slop deltas after idle or a quick reversal, never synthesize a tap.
     if(Math.hypot(pan.dx,pan.dy)<12*arrow.density){
      if(pan.ended){pans.removeFirst();pump();}
      return;
     }
     px=start(arrow.x,pan.dx,arrow.getWidth());
     py=start(arrow.y,pan.dy,arrow.getHeight());
    }
    down=pan!=null&&!pan.ended;
    x=px;y=py;
    if(pan!=null){
     x=limit(px+pan.dx,1,arrow.getWidth()-2);
     y=limit(py+pan.dy,1,arrow.getHeight()-2);
     pan.dx=pan.dy=0;
     if(!down)pans.removeFirst();
    }
   }else{
    down=(buttons&1)!=0;
    if(!continuing&&!down)return;
    x=arrow.x;y=arrow.y;
    if(!continuing){px=x;py=y;}
   }
   if(continuing&&down&&px==x&&py==y)return;
   path.moveTo(px,py);
   if(px!=x||py!=y)path.lineTo(x,y);
   int duration=swipe?12:16;
   GestureDescription.StrokeDescription step=continuing?
    stroke.continueStroke(path,0,duration,down):
    new GestureDescription.StrokeDescription(path,0,duration,down);
   px=x;py=y;stroke=down?step:null;swiping=swipe&&down;busy=true;
   int token=generation;
   boolean ok=dispatchGesture(new GestureDescription.Builder().addStroke(step).build(),new GestureResultCallback(){
    public void onCompleted(GestureDescription g){if(token==generation){busy=false;pump();}}
    public void onCancelled(GestureDescription g){if(token==generation)abortGesture();}
   },handler);
   if(!ok)abortGesture();
  }catch(Exception err){abortGesture();}
 }
 void abortGesture(){
  busy=swiping=false;stroke=null;resetInput();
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
   if((frame>>>24)>3)return;
   float gain=density/Frames.UNIT;
   x=Math.max(1,Math.min(getWidth()-2,x+gain*Frames.dx(frame)));
   y=Math.max(1,Math.min(getHeight()-2,y+gain*Frames.dy(frame)));
   invalidate();
  }
  protected void onDraw(Canvas c){
   icon.draw(c,x,y);
  }
 }
}
