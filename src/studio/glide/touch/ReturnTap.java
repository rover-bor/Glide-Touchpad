package studio.glide.touch;

/** One unsent primary tap during a warm return to the same Wi-Fi receiver.
 * Only the activity thread accesses this object. Never replay a sent frame. */
final class ReturnTap {
 static final long WINDOW_MS=600, MAX_WAIT_MS=320;
 private String peer;
 private long opened,expires;

 void open(long now,String previous,String selected){
  clear();
  if(previous==null||!previous.equals(selected))return;
  peer=previous;opened=now;
 }
 void clear(){peer=null;expires=0;}
 boolean waiting(){return expires!=0;}
 boolean active(){return peer!=null;}

 boolean defer(long now,String target){
  if(peer==null||!peer.equals(target)||now<opened||now-opened>WINDOW_MS){
   clear();return false;
  }
  if(!waiting())expires=now+MAX_WAIT_MS;
  return true;
 }

 // The reply timestamp is sampled on the socket thread. A callback queued
 // before the activity returned cannot confirm that the link is still live.
 boolean confirmed(long now,long reply,String authenticated,String selected,boolean allowed){
  if(peer==null||reply<opened)return false;
  boolean send=waiting()&&now<=expires&&allowed&&peer.equals(authenticated)&&peer.equals(selected);
  clear();
  return send;
 }
}
