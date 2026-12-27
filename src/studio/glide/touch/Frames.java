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
 // Wi-Fi v7 carries a button mask or command, then two signed
 // 12-bit displacements in sixteenths of a dp. USB and Bluetooth still use HID.
 static final int UNIT=16,PAN=4,PAN_END=5,HOME=6,RECENTS=7,PREVIOUS=8,NEXT=9;
 static int dx(int frame){return frame<<8>>20;}
 static int dy(int frame){return frame<<20>>20;}
 static boolean validWifi(int frame){
  int type=frame>>>24;
  return type<=3 || (type==PAN && ((dx(frame)==0)^(dy(frame)==0))) ||
   frame==(PAN_END<<24) || frame==(HOME<<24) || frame==(RECENTS<<24) ||
   frame==(PREVIOUS<<24) || frame==(NEXT<<24);
 }
 boolean wifi(int type,int x,int y){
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
