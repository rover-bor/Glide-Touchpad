package studio.glide.touch;

import java.util.concurrent.ArrayBlockingQueue;

final class Frames {
 static final int HEARTBEAT=0x7fffffff;
 static final String MOUSE="05010902a1010901a1000509190129031500250195037501810295017505810105010930093109381581257f750895038106c0c0";
 static byte[] descriptor(){
  byte[] bytes=new byte[MOUSE.length()/2];
  for(int i=0;i<bytes.length;i++)bytes[i]=(byte)Integer.parseInt(MOUSE.substring(i*2,i*2+2),16);
  return bytes;
 }
 final ArrayBlockingQueue<Integer> data=new ArrayBlockingQueue<>(128);
 static int clamp(int x){return Math.min(127,Math.max(-127,x));}
 boolean offer(int buttons,int x,int y,int wheel){
  do{
   int a=clamp(x),b=clamp(y),w=clamp(wheel);
   if(!data.offer((buttons&7)<<24 | (a&255)<<16 | (b&255)<<8 | (w&255)))return false;
   x-=a;y-=b;wheel-=w;
  }while(x!=0||y!=0||wheel!=0);
  return true;
 }
 static byte[] bytes(int v){return new byte[]{(byte)(v>>>24),(byte)(v>>>16),(byte)(v>>>8),(byte)v};}
}
