package studio.glide.touch;
public final class FramesTest {
 static void check(boolean ok){if(!ok)throw new AssertionError("Wi-Fi Mac report");}
 static void mac(){
  Frames f=new Frames();
  for(int b=0;b<=2;b++)for(int n=0;n<=2;n++){
   for(int x:new int[]{-2000,0,2000})for(int y:new int[]{-1540,0,1540}){
    int type=Frames.MAC_PAD+n+4*b;
    check(f.wifi(type,x,y)&&f.data.size()==1);
    int frame=f.data.remove();
    check(Frames.validMac(frame)&&!Frames.validWifi(frame));
    check((frame>>>24)==type&&Frames.dx(frame)==x&&Frames.dy(frame)==y);
    byte[] hid=MacGesture.data(type&3,Frames.dx(frame)+2400,Frames.dy(frame)+1600,(type-64)>>>2);
    check(hid[12]==n&&hid[13]==b);
   }
  }
  for(int type=0;type<256;type++){
   boolean contact=type>=64&&type<=74&&(type&3)!=3;
   check(Frames.validMac(type<<24)==contact);
  }
  for(int k=-2048;k<=2047;k++){
   boolean shortcut=k==79||k==80||k==82||k==68;
   int frame=Frames.MAC_KEY<<24|(k&4095)<<12;
   check(Frames.validMac(frame)==shortcut&&!Frames.validMac(frame|1));
   check(f.wifi(Frames.MAC_KEY,k,0)==shortcut);
   if(shortcut)check(f.data.remove()==frame&&!Frames.validWifi(frame));
  }
  for(int n:new int[]{-2048,-2001,2001,2047}){
   check(!Frames.validMac(Frames.MAC_PAD<<24|(n&4095)<<12));
   check(!f.wifi(Frames.MAC_PAD,n,0));
  }
  for(int n:new int[]{-2048,-1541,1541,2047}){
   check(!Frames.validMac(Frames.MAC_PAD<<24|(n&4095)));
   check(!f.wifi(Frames.MAC_PAD,0,n));
  }
  check(!f.wifi(Frames.MAC_KEY,4096+79,0)&&!f.wifi(Frames.MAC_PAD,0,4096));
  check(!f.wifi(Frames.MAC_PAD+3,0,0)&&!f.wifi(Frames.MAC_PAD+12,0,0)&&f.data.isEmpty());
  check(!Frames.validMac(Frames.HEARTBEAT)&&!Frames.validMac(Frames.MAC_READY));
  check(!Frames.validWifi(Frames.MAC_READY));
  System.out.println("Verified Wi-Fi Mac reports, coordinate bounds, four allowed shortcuts and v7 separation");
 }
 public static void main(String[] args){
  mac();
  Frames f=new Frames();
  int n=0;
  for(int b=0;b<4;b++)for(int x=-980;x<=980;x+=13)for(int y=-500;y<=500;y+=11){
   int w=y/2;
   if(!f.offer(b,x,y,w))throw new AssertionError("queue");
   int sx=0,sy=0,sw=0;
   while(!f.data.isEmpty()){
    int bits=f.data.remove();
    if(bits==Frames.HEARTBEAT)throw new AssertionError("identity");
    byte[] h=Frames.bytes(bits);
    if(h[0]!=b||h[1]==-128||h[2]==-128||h[3]==-128)throw new AssertionError("bounds");
    sx+=h[1];sy+=h[2];sw+=h[3];n++;
   }
   if(x!=sx||y!=sy||w!=sw)throw new AssertionError("position");
  }
  if(Frames.descriptor().length>64||!f.offer(1,0,0,0)||!f.offer(0,0,0,0)||f.data.remove()!=1<<24||f.data.remove()!=0)throw new AssertionError("USB");
  System.out.println("Verified "+n+" mouse packets and press/release, descriptor "+Frames.descriptor().length+" bytes");
 }
}
