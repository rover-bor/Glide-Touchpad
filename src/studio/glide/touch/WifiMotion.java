package studio.glide.touch;

/** Per-contact tracking in density-independent units. No Android or network state. */
final class WifiMotion {
 private float rawX,rawY,filteredX,filteredY,vx,vy,carryX,carryY;
 private long time;
 private int axis;
 int dx,dy;

 static boolean scrolls(int fingers,boolean singleFingerScroll,boolean dragging){
  if(singleFingerScroll)return fingers==1&&!dragging;
  return fingers==2;
 }

 void reset(float x,float y,long now){
  rawX=filteredX=x;rawY=filteredY=y;time=now;
  vx=vy=carryX=carryY=0;axis=dx=dy=0;
 }

 // First-order low-pass coefficient, with both time constants expressed in seconds.
 private static float alpha(float hz,float dt){
  float k=6.2831853f*hz*dt;
  return k/(1+k);
 }
 void point(float x,float y,long now,int sensitivity){
  float dt=Math.max(1,now-time)*.001f;
  time=now;
  if(dt>.08f)vx=vy=0;
  float a=alpha(12,dt);
  vx+=a*((x-rawX)/dt-vx);vy+=a*((y-rawY)/dt-vy);
  rawX=x;rawY=y;
  // One Euro style adaptive cutoff, shared between axes to preserve diagonals.
  float speed=(float)Math.hypot(vx,vy);
  float smoothing=alpha(9+.10f*speed,dt);
  float mx=(x-filteredX)*smoothing,my=(y-filteredY)*smoothing;
  filteredX+=mx;filteredY+=my;
  // Smooth, bounded gain. Around 3.2x at 250 dp/s with default sensitivity.
  float ratio=speed/210;
  float gain=(.95f+3.85f*ratio*ratio/(1+ratio*ratio))*sensitivity*.01f;
  emit(mx*gain,my*gain);
 }
 void pan(float x,float y){
  float mx=x-rawX,my=y-rawY;
  dx=dy=0;
  if(axis==0){
   if(Math.max(Math.abs(mx),Math.abs(my))<5)return;
   axis=Math.abs(mx)>Math.abs(my)?1:2;
  }
  rawX=x;rawY=y;
  // One finger on the receiver follows the centroid. Never accelerate a swipe.
  emit(axis==1?mx*3:0,axis==2?my*3:0);
 }
 private void emit(float x,float y){
  carryX+=x*Frames.UNIT;carryY+=y*Frames.UNIT;
  dx=Math.round(carryX);dy=Math.round(carryY);
  carryX-=dx;carryY-=dy;
 }
}
