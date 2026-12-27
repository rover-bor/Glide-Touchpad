package studio.glide.touch;

/** Contact offsets in stable pointer-ID order, measured in dp from the last finger down. */
final class NavigationGesture {
 static final int HOLD_MS=400;
 private static final float MIN_RISE=52,MIN_EACH=28,STILL=7;
 private float anchorX,anchorY,peak;
 private long deadline;
 private boolean active;

 void begin(){active=true;peak=0;deadline=0;}
 void cancel(){active=false;deadline=0;}
 long deadline(){return deadline;}
 void update(float dx,float up0,float up1,float up2,long time){
  if(!active)return;
  float up=(up0+up1+up2)/3;
  peak=Math.max(peak,up);
  // Pulling back or starting sideways abandons navigation for this contact sequence.
  if(peak-up>20||up<-16||(Math.abs(dx)>36&&Math.abs(dx)>up)){
   cancel();return;
  }
  if(up<MIN_RISE||Math.abs(dx)>.7f*up||Math.min(up0,Math.min(up1,up2))<MIN_EACH){
   deadline=0;return;
  }
  // Compare to a fixed anchor so repeated small steps still count as motion.
  if(deadline==0||Math.hypot(dx-anchorX,up-anchorY)>STILL){
   anchorX=dx;anchorY=up;deadline=time+HOLD_MS;
  }
 }
 int four(float[] dx,float[] dy){
  if(!active)return 0;
  cancel();
  float x=(dx[0]+dx[1]+dx[2]+dx[3])*.25f;
  if(Math.abs(x)<56)return 0;
  for(int i=0;i<4;i++){
   if(dx[i]*Math.signum(x)<28||Math.abs(dy[i])>Math.abs(dx[i])*.8f)return 0;
  }
  return x>0?Frames.PREVIOUS:Frames.NEXT;
 }
 int action(long now,boolean lifted){
  if(!active)return 0;
  int result=0;
  if(deadline!=0){
   if(now>=deadline)result=Frames.RECENTS;
   else if(lifted)result=Frames.HOME;
  }
  if(result!=0||lifted)cancel();
  return result;
 }
}
