package studio.glide.touch;

/** One foreground attempt per boot. Never override a later manual change. */
final class BootRecovery {
 enum Step { SKIP, NEED_PERMISSION, UNSUPPORTED, WAIT_FOR_WIFI, ALREADY_ON, REQUEST }
 static Step decide(boolean optedIn,boolean receiver,boolean mac,boolean paired,boolean foreground,
                    boolean unlocked,boolean granted,int boot,int handled,int wireless,boolean wifi){
  if(!optedIn||!receiver||!mac||!paired||!foreground||!unlocked)return Step.SKIP;
  if(!granted)return Step.NEED_PERMISSION;
  if(boot<0||handled<0||boot<handled)return Step.UNSUPPORTED;
  if(boot==handled)return Step.SKIP;
  if(wireless==1)return Step.ALREADY_ON;
  if(wireless!=0)return Step.UNSUPPORTED;
  return wifi?Step.REQUEST:Step.WAIT_FOR_WIFI;
 }
}
