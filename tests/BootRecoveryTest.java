package studio.glide.touch;

import static studio.glide.touch.BootRecovery.Step.*;

public class BootRecoveryTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  for(int mask=0;mask<256;mask++){
   BootRecovery.Step action=BootRecovery.decide((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,
     (mask&8)!=0,(mask&16)!=0,(mask&32)!=0,(mask&64)!=0,18,17,0,(mask&128)!=0);
   check((action==REQUEST)==(mask==255));
   if((mask&63)!=63)check(action==SKIP);
   else if((mask&64)==0)check(action==NEED_PERMISSION);
   else if((mask&128)==0)check(action==WAIT_FOR_WIFI);
  }
  check(step(18,18,0)==SKIP); // User turned it off after launch.
  check(step(21,18,1)==ALREADY_ON);
  check(step(21,18,0)==REQUEST);
  check(step(21,18,-1)==UNSUPPORTED);
  check(step(-1,18,0)==UNSUPPORTED);
  check(step(21,-1,0)==UNSUPPORTED);
  check(step(17,18,0)==UNSUPPORTED);
  System.out.println("Verified foreground-only recovery, consent, network, boot and manual-off guards");
 }
 static BootRecovery.Step step(int now,int last,int enabled){
  return BootRecovery.decide(true,true,true,true,true,true,true,now,last,enabled,true);
 }
}
