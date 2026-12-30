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
 BroadcastReceiver shutdown;
 WindowManager wm;
 Pointer arrow;
 Direct session;
 int buttons,generation;
 // Coalesce motion only within a single swipe while Android completes the previous segment.
 final ArrayDeque<CursorPan> pans=new ArrayDeque<>();
 boolean swiping;
 boolean busy;
 float px,py;
 GestureDescription.StrokeDescription stroke;
 final Handler handler=new Handler(Looper.getMainLooper());
 final Runnable idlePan=()->{
  CursorPan last=pans.peekLast();
  if(last!=null){last.ended=true;pump();}
 };
 void resetInput(){
  handler.removeCallbacks(idlePan);buttons=0;pans.clear();
 }
 WifiMac observer;
 boolean desktop(){return observer!=null&&observer.focus.verified();}
 void watchDesktop(WifiMac next){
  if(observer==next)return; // Never erase an earlier OPPO event when HID becomes ready.
  if(observer!=null){observer.reset();observer.focus.stop();}
  observer=next;
  if(next!=null)next.focus.start();
  if(arrow!=null)arrow.setVisibility(View.VISIBLE);
  AccessibilityServiceInfo info=getServiceInfo();
  if(info!=null){
   info.eventTypes=next!=null?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:0;
   info.notificationTimeout=next!=null?0:100;
   setServiceInfo(info);
  }
 }
 public void onAccessibilityEvent(AccessibilityEvent e){
  if(observer==null||e.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
  boolean changed=observer.focus.changed(e.getPackageName(),e.getClassName());
  if(changed)applyFocus();
  observer.recheck();
 }
 void applyFocus(){
  if(!desktop()){
   observer.reset();
   if(session!=null)session.updateMac(false);
  }
  if(arrow!=null)arrow.setVisibility(desktop()?View.INVISIBLE:View.VISIBLE);
  observer.focusChanged();
 }
 public void onInterrupt(){terminate();}
 protected void onServiceConnected(){
  running=this;wm=getSystemService(WindowManager.class);
  GestureStartup.bound(this);
  if(shutdown==null)shutdown=GestureStartup.watchShutdown(this);
 }
 public void onDestroy(){
  if(shutdown!=null){unregisterReceiver(shutdown);shutdown=null;}
  terminate();if(running==this)running=null;super.onDestroy();
 }
 void terminate(){watchDesktop(null);if(session!=null)session.end("手势服务已停止");hide();}
 void testMode(boolean testing){
  if(arrow==null)return;
  arrow.setVisibility(testing||desktop()?View.INVISIBLE:View.VISIBLE);
  resetInput();
  if(stroke!=null&&!busy)pump();
 }
 boolean show(Direct d){
  if(session!=null||getSystemService(KeyguardManager.class).isDeviceLocked())return false;
  session=d;
  try{
   arrow=new Pointer(this);
   if(desktop())arrow.setVisibility(View.INVISIBLE);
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
  if(session!=d||arrow==null||desktop())return;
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
   if((buttons&1)!=0||arrow.getWidth()<3||arrow.getHeight()<3)return;
   CursorPan pan=pans.peekLast();
   if(pan==null||pan.ended){
    if(pans.size()>=8)return;
    pan=new CursorPan(arrow.x,arrow.y);pans.addLast(pan);
   }
   float unit=arrow.density/Frames.UNIT;
   pan.move(Frames.dx(frame)*unit,Frames.dy(frame)*unit,arrow.getWidth(),arrow.getHeight());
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
 void pump(){
  if(busy||arrow==null||arrow.getWidth()==0)return;
  CursorPan pan=pans.peekFirst();
  boolean continuing=stroke!=null;
  boolean swipe=continuing?swiping:pan!=null;
  boolean down;
  float x,y;
  Path path=new Path();
  try{
   if(swipe){
    if(!continuing){
     if(!pan.canStart(arrow.density)){
      if(pan.ended){pans.removeFirst();pump();}
      return;
     }
     px=pan.startX;py=pan.startY;
    }
    down=pan!=null&&!pan.ended;
    x=px;y=py;
    if(pan!=null){
     x=pan.x;y=pan.y;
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
