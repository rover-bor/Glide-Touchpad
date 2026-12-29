package studio.glide.touch;
import android.view.MotionEvent;
import android.bluetooth.BluetoothDevice;

final class RemotePad {
 final Main a;
 final int[] ids=new int[4];
 final float[] sx=new float[4],sy=new float[4],dx=new float[4],dy=new float[4];
 BluetoothDevice host;
 Direct wifi;
 int count,active,x=2400,y=1600,button,axis,heldButton;
 boolean blocked,moved;
 long start;
 RemotePad(Main m){a=m;}
 boolean live(){
  if(a.receive||!a.visible)return false;
  if(wifi!=null)return a.mode==Main.WIFI&&wifi==a.direct&&wifi.macReady();
  return a.mode==Main.BT&&host!=null&&host.equals(a.host)&&a.hid!=null&&a.ready&&!a.boot;
 }
 void send(int n,int u,int v,int keys){
  if(!live())return;
  if(wifi!=null){
   int b=heldButton!=0?heldButton:keys;
   a.wifi(Frames.MAC_PAD+n+4*b,u-2400,v-1600);
   return;
  }
  try{
   if(!a.hid.sendReport(host,3,MacGesture.data(n,u,v,keys)))a.failedReports++;
   else a.sent++;
  }catch(SecurityException ex){blocked=true;}
 }
 void lift(){
  if(active!=0||button!=0){
   if(button!=0&&active!=0)send(active,x,y,0);
   send(0,x,y,0);
  }
  button=active=0;
 }
 void reset(){
  a.timer.removeCallbacks(releaseClick);
  if(heldButton!=0){
   heldButton=0;
   if(active==0&&button==0)send(0,x,y,0);
  }
  lift();count=0;blocked=true;host=null;wifi=null;
 }
 // The optional on-screen buttons share the Wi-Fi digitizer report.
 void buttons(int mask){
  if(!a.wifiMac()||a.direct==null||!a.direct.macReady())return;
  int b=(mask&1)!=0?1:mask&2;
  if(b==heldButton)return;
  wifi=a.direct;heldButton=b;
  send(active,x,y,button);
 }
 void key(int k){
  if(!live()||k==0)return;
  if(wifi!=null)a.wifi(Frames.MAC_KEY,k,0);
  else a.shortcut(k);
 }
 void press(int b){
  button=b;send(0,x,y,b);a.buzz();
 }
 final Runnable releaseClick=()->{if(button!=0&&active==0)lift();};
 void touch(MotionEvent e){
  int n=e.getPointerCount(),act=e.getActionMasked();
  if(act==MotionEvent.ACTION_CANCEL||n>4){reset();return;}
  if(act==MotionEvent.ACTION_DOWN){
   a.timer.removeCallbacks(releaseClick);lift();a.releaseKey();
   blocked=false;host=a.host;wifi=a.wifiMac()?a.direct:null;count=0;start=e.getEventTime();
  }
  if(blocked)return;
  if(!live()){reset();return;}
  if(act==MotionEvent.ACTION_DOWN||act==MotionEvent.ACTION_POINTER_DOWN){
   lift();count=n;moved=false;axis=0;x=2400;y=1600;
   for(int i=0;i<n;i++){ids[i]=e.getPointerId(i);sx[i]=e.getX(i)/a.scale;sy[i]=e.getY(i)/a.scale;}
   return;
  }
  if(n!=count||count==0)return;
  float u=0,v=0;
  for(int i=0;i<n;i++){
   int j=e.findPointerIndex(ids[i]);
   if(j<0){reset();return;}
   dx[i]=e.getX(j)/a.scale-sx[i];dy[i]=e.getY(j)/a.scale-sy[i];
   u+=dx[i]/n;v+=dy[i]/n;
   if(Math.hypot(dx[i],dy[i])>3)moved=true;
  }
  if(act==MotionEvent.ACTION_POINTER_UP||act==MotionEvent.ACTION_UP){
   boolean canceled=(e.getFlags()&MotionEvent.FLAG_CANCELED)!=0;
   lift();blocked=true;
   if(!canceled&&n==4){
    int k=MacGesture.shortcut(4,sx,sy,dx,dy);
    key(k);
   }else if(!canceled&&n<=2&&!moved&&e.getEventTime()-start<360){
    press(n);a.timer.postDelayed(releaseClick,50);
   }
   return;
  }
  if(act!=MotionEvent.ACTION_MOVE||n>=4||!moved)return;
  if(n==2){
   if(axis==0)axis=MacGesture.scrollAxis(dx,dy);
   if(axis==0)return;
   if(axis==1)v=0;else u=0;
  }
  if(n==3&&active==0&&!MacGesture.drag(dx,dy))return;
  float scale=a.speed*.09f;
  int px=2400+Math.round(u*scale),py=1600+Math.round(v*scale);
  int fingers=n==2?2:1;
  int buttons=(n==3||n==1&&active==0&&e.getEventTime()-start>=430)?1:button;
  if(active==0){
   active=fingers;send(fingers,x,y,0);
   if(buttons!=0){button=buttons;send(fingers,x,y,button);a.buzz();}
  }
  px=Math.max(400,Math.min(4400,px));py=Math.max(60,Math.min(3140,py));
  if(px!=x||py!=y){x=px;y=py;send(fingers,x,y,buttons);if(n==2)a.scrollTick();}
 }
}
