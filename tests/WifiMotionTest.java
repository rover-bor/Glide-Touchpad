package studio.glide.touch;

public final class WifiMotionTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static float track(int period,int speed,int sensitivity){
  WifiMotion m=new WifiMotion();
  m.reset(0,0,0);
  int sum=0;
  for(int i=period;i<=960;i+=period){
   m.point(i*speed*.001f,0,i,sensitivity);
   check(m.dx>=0&&m.dy==0);sum+=m.dx;
  }
  return sum/(.96f*speed*Frames.UNIT);
 }
 static void navigation(){
  NavigationGesture g=new NavigationGesture();
  Frames f=new Frames();
  for(int type:new int[]{Frames.HOME,Frames.RECENTS,Frames.PREVIOUS,Frames.NEXT}){
   check(f.wifi(type,0,0));
   int frame=f.data.remove();
   check(Frames.validWifi(frame)&&!Frames.validWifi(frame|1));
  }
  check(!Frames.validWifi(10<<24));
  float[] small={5,-3,1,4};
  for(int d:new int[]{-1,1}){
   g.begin();float[] dx={80*d,74*d,83*d,71*d};
   check(g.four(dx,small)==(d==1?Frames.PREVIOUS:Frames.NEXT));
   check(g.four(dx,small)==0);
   g.begin();check(g.four(small,dx)==0);
   g.begin();check(g.four(dx,dx)==0);
   dx[2]=0;g.begin();check(g.four(dx,small)==0);
  }
  g.begin();g.update(3,60,62,65,100);
  check(g.action(200,true)==Frames.HOME&&g.action(800,false)==0);
  g.begin();g.update(0,60,60,60,100);g.update(2,61,62,62,400);
  check(g.action(499,false)==0&&g.action(500,false)==Frames.RECENTS&&g.action(530,true)==0);
  g.begin();g.update(0,60,60,60,100);
  for(int i=1;i<=20;i++){
   int y=60+3*i;g.update(0,y,y,y,100+i*50);
   check(g.action(100+i*50,false)==0);
  }
  check(g.action(1110,true)==Frames.HOME);
  for(int[] v:new int[][]{{0,20,20,20},{0,0,100,100},{100,60,60,60},{0,-70,-70,-70}}){
   g.begin();g.update(v[0],v[1],v[2],v[3],100);
   check(g.action(650,true)==0);
  }
  g.begin();g.update(0,90,90,90,10);g.update(0,60,60,60,20);
  check(g.action(500,true)==0);
  g.begin();g.update(0,60,60,60,30);g.cancel();
  check(g.action(600,false)==0&&g.action(700,true)==0);
  System.out.println("Verified four-finger app switching, three-finger Home, Recents, hold, reversal and cancellation");
 }
 static void cursorPan(){
  for(float x:new float[]{18.5f,500,963})for(float y:new float[]{20,300,581.5f}){
   for(int[] delta:new int[][]{{80,0},{-80,0},{0,80},{0,-80}}){
    CursorPan pan=new CursorPan(x,y);
    pan.move(delta[0],delta[1],1000,600);
    check(pan.startX==x&&pan.startY==y&&pan.canStart(1));
    check(pan.x==Math.max(1,Math.min(998,x+delta[0])));
    check(pan.y==Math.max(1,Math.min(598,y+delta[1])));
   }
  }
  CursorPan edge=new CursorPan(5,595);
  edge.move(-100,0,1000,600);check(!edge.canStart(1));
  edge.move(40,0,1000,600);check(edge.canStart(1)&&edge.x==41&&edge.startX==5);
  CursorPan shortSwipe=new CursorPan(350,579);
  shortSwipe.move(0,120,1000,600);check(!shortSwipe.canStart(2));
  System.out.println("Verified cursor anchors, clipped endpoints, edge reversal and tap prevention");
 }
 public static void main(String[] args){
  for(boolean swapped:new boolean[]{false,true}){
   check(WifiMotion.scrolls(1,swapped,false)==swapped);
   check(WifiMotion.scrolls(2,swapped,false)!=swapped);
   check(!WifiMotion.scrolls(1,swapped,true));
   check(!WifiMotion.scrolls(3,swapped,false)&&!WifiMotion.scrolls(4,swapped,false));
  }
  cursorPan();
  navigation();
  Frames f=new Frames();
  for(int b=0;b<=3;b++)for(int x=-5000;x<=5000;x+=37)for(int y=-4500;y<=4500;y+=311){
   check(f.wifi(b,x,y));
   int sx=0,sy=0;
   do{
    int frame=f.data.remove();
    check(Frames.validWifi(frame)&&(frame>>>24)==b);
    sx+=Frames.dx(frame);sy+=Frames.dy(frame);
   }while(!f.data.isEmpty());
   check(x==sx&&y==sy);
  }
  check(!Frames.validWifi(Frames.HEARTBEAT)&&!Frames.validWifi(Frames.PAN<<24));
  check(!Frames.validWifi((Frames.PAN<<24)|4097)&&!Frames.validWifi((Frames.PAN_END<<24)|1));
  check(Frames.validWifi(Frames.PAN_END<<24));
  WifiMotion m=new WifiMotion();
  for(int d:new int[]{1,-1}){
   m.reset(20,30,0);m.pan(24,28);check(m.dx==0&&m.dy==0);
   m.pan(20+d*6,31);check(m.dx==d*18*Frames.UNIT&&m.dy==0);
   m.pan(20+d*90,45);check(m.dx==d*252*Frames.UNIT&&m.dy==0);
   check(f.wifi(Frames.PAN,m.dx,m.dy));
   while(!f.data.isEmpty())check(Frames.validWifi(f.data.remove()));
   m.pan(20+d*80,60);check(m.dx==-d*30*Frames.UNIT&&m.dy==0);
   m.reset(0,0,0);m.pan(1,d*10);check(m.dx==0&&m.dy==d*30*Frames.UNIT);
  }
  float slow=track(8,20,100),mid=track(8,250,100),fast=track(8,800,100);
  check(slow>.8f&&slow<1.2f&&mid>2.9f&&mid<3.5f&&fast>4&&fast<4.8f);
  check(Math.abs(track(16,250,100)-mid)<.08f&&Math.abs(track(8,250,50)*2-mid)<.01f);
  m.reset(0,0,0);
  for(int i=1;i<=100;i++){
   m.point(i*.25f,(i%2==0?.2f:-.2f),8*i,100);
   check(Math.abs(m.dy)<4);
  }
  System.out.println("Verified Wi-Fi frames, pan axis, reversal, jitter and speed gain "+slow+" / "+mid+" / "+fast);
 }
}
