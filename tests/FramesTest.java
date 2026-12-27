package studio.glide.touch;
public final class FramesTest {
 public static void main(String[] args){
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
