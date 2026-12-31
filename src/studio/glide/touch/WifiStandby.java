package studio.glide.touch;

/** A short, input-free pause for the current authenticated sender only. */
final class WifiStandby {
 static final long LIMIT_MS=60000;
 private long deadline;

 boolean begin(long now,String peer,String selected,boolean remembered,boolean locked){
  if(locked||!remembered||peer==null||!peer.equals(selected))return false;
  deadline=now+LIMIT_MS;
  return true;
 }
 boolean expired(long now){return deadline!=0&&now>=deadline;}
 boolean resume(long now,long lastReply,boolean locked){
  // The process may have been frozen while the peer timed out.
  boolean live=deadline!=0&&!locked&&!expired(now)&&now-lastReply<6500;
  deadline=0;
  return live;
 }
}
