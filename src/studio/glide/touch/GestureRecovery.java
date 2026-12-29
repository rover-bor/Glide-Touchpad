package studio.glide.touch;

/** A saved handoff is valid for the immediately following normal boot only. */
final class GestureRecovery {
 static boolean eligible(int previous,int now,boolean optedIn,boolean localOpen,
                         boolean trustedReceiver,boolean unlocked,boolean permission){
  return previous>=0&&now>0&&previous==now-1&&optedIn&&localOpen&&trustedReceiver&&unlocked&&permission;
 }
 static boolean contains(String services,String full,String shortName){
  if(services!=null)for(String item:services.split(":")){
   if(item.equals(full)||item.equals(shortName))return true;
  }
  return false;
 }
 static boolean unchanged(String before,String after,String full,String shortName){
  return before!=null&&before.equals(after)&&!contains(after,full,shortName);
 }
 static boolean matches(String enrolled,String selected,boolean control){
  return enrolled!=null&&enrolled.equals(selected)&&control;
 }
 static boolean waitForService(boolean running,boolean pending,boolean listed,long now,long deadline){
  return !running&&(pending||listed&&now<deadline);
 }
}
