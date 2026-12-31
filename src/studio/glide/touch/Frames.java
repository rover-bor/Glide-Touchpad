package studio.glide.touch;

import java.util.concurrent.ArrayBlockingQueue;

final class Frames {
 static final int HEARTBEAT=0x7fffffff;
 // Optional v7 extension. Only the receiver may send MAC_READY, in place of
 // a heartbeat echo, and only to a pad that advertised support over TLS.
 static final int MAC_READY=0x7ffffffe,MAC_PAD=64,MAC_KEY=80;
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
 // Wi-Fi v7 carries a button mask or command, then two signed
 // 12-bit displacements in sixteenths of a dp. USB and Bluetooth still use HID.
 static final int UNIT=16,PAN=4,PAN_END=5,HOME=6,RECENTS=7,PREVIOUS=8,NEXT=9;
 // Drop queued movements and send explicit releases even if the discarded
 // frames included an UP. The transport keeps its separate heartbeat.
 void releaseWifi(boolean mac){
  data.clear();
  data.add(PAN_END<<24);
  data.add(0);
  if(mac)data.add(MAC_PAD<<24);
 }
 static int dx(int frame){return frame<<8>>20;}
 static int dy(int frame){return frame<<20>>20;}
 static boolean validWifi(int frame){
  int type=frame>>>24;
  return type<=3 || (type==PAN && ((dx(frame)==0)^(dy(frame)==0))) ||
   frame==(PAN_END<<24) || frame==(HOME<<24) || frame==(RECENTS<<24) ||
   frame==(PREVIOUS<<24) || frame==(NEXT<<24);
 }
 // Absolute touchpad coordinates are relative to (2400,1600). The low
 // two bits of the report type are the contact count, the next two select
 // no button, left or right. Never accept raw keyboard or HID reports.
 static boolean validMac(int frame){
  int type=frame>>>24,x=dx(frame),y=dy(frame);
  if(type==MAC_KEY)return y==0&&(x==MacGesture.LEFT||x==MacGesture.RIGHT||
   x==MacGesture.UP||x==MacGesture.F11);
  return type>=MAC_PAD&&type<=MAC_PAD+10&&(type&3)<=2&&
   Math.abs(x)<=2000&&Math.abs(y)<=1540;
 }
 boolean wifi(int type,int x,int y){
  if(type>=MAC_PAD){
   // Unlike a mouse displacement a digitizer sample cannot be split.
   if(type>MAC_KEY||x< -2000||x>2000||y< -1540||y>1540)return false;
   int frame=type<<24|(x&4095)<<12|(y&4095);
   return validMac(frame)&&data.offer(frame);
  }
  int parts=(Math.max(Math.abs(x),Math.abs(y))+2046)/2047;
  if(parts>data.remainingCapacity())return false;
  for(int i=Math.max(1,parts);i>0;i--){
   int a=x/i,b=y/i;
   if(!data.offer(type<<24 | (a&4095)<<12 | (b&4095)))return false;
   x-=a;y-=b;
  }
  return true;
 }
 static byte[] bytes(int v){return new byte[]{(byte)(v>>>24),(byte)(v>>>16),(byte)(v>>>8),(byte)v};}
}
