package studio.glide.touch;

public final class MacGestureTest {
 static void expect(int want,int got){if(want!=got)throw new AssertionError(want+" != "+got);}
 static final float[] x={40,0,-40,0},y={0,40,0,-40},zero={0,0,0,0};
 static float[] all(float d){return new float[]{d,d,d,d};}
 static int nav(int n,float[] dx,float[] dy){return MacGesture.shortcut(n,x,y,dx,dy);}
 public static void main(String[] args){
  expect(2,MacGesture.scrollAxis(zero,all(-12)));
  expect(1,MacGesture.scrollAxis(all(24),zero));
  expect(0,MacGesture.scrollAxis(new float[]{-30,30},zero));
  if(!MacGesture.drag(all(-55),zero)||MacGesture.drag(new float[]{15,15,-1},zero))throw new AssertionError();
  byte[] up=MacGesture.data(0,2400,1600,0);
  expect(14,up.length);expect(1,up[0]);expect(1,up[1]);expect(1,up[6]);expect(2,up[7]);expect(0,up[12]);
  byte[] move=MacGesture.data(2,2400,1500,0);
  expect(3,move[0]);expect(3,move[6]);expect(2,move[12]);
  expect(1500,(move[4]&255)+256*(move[5]&255));
  expect(1,MacGesture.data(1,2400,1600,1)[13]);
  expect(MacGesture.UP,nav(4,zero,all(-55)));
  expect(0,nav(3,zero,all(55)));
  expect(MacGesture.LEFT,nav(4,all(60),zero));
  expect(MacGesture.RIGHT,nav(4,all(-60),zero));
  expect(0,nav(4,all(48),all(48)));
  expect(0,nav(4,new float[]{90,90,0,90},zero));
  expect(MacGesture.F11,nav(4,x,y));
  expect(0,nav(4,new float[]{-28,0,28,0},new float[]{0,-28,0,28}));
  expect(0,nav(4,zero,all(65)));
  expect(0,nav(5,x,y));
  System.out.println("Verified Mac touch reports, release IDs, drag, scroll axes, shortcuts and spread");
 }
}
