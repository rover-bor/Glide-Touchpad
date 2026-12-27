package studio.glide.touch;

/** One receiver swipe, anchored at the cursor hotspot when the first pan frame arrives. */
final class CursorPan {
 final float startX,startY;
 float x,y;
 boolean ended;

 CursorPan(float cursorX,float cursorY){
  startX=x=cursorX;startY=y=cursorY;
 }

 void move(float dx,float dy,int width,int height){
  x=Math.max(1,Math.min(width-2,x+dx));
  y=Math.max(1,Math.min(height-2,y+dy));
 }

 boolean canStart(float density){
  // A swipe clipped to a few pixels at the edge could otherwise become a tap.
  return Math.hypot(x-startX,y-startY)>=12*density;
 }
}
