package studio.glide.touch;

import static studio.glide.touch.RecoveryPermission.*;

public class RecoveryPermissionTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  for(int mask=0;mask<128;mask++){
   boolean valid=allowed((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,
                         (mask&16)!=0,(mask&32)!=0,(mask&64)!=0);
   check(valid==(mask==31));
   RecoveryPermission click=new RecoveryPermission(5000);
   check(click.consume(5001,valid)==valid);
   check(!click.consume(5002,true));
  }
  RecoveryPermission cancelled=new RecoveryPermission(100);
  cancelled.cancel();
  check(!cancelled.consume(101,true));
  check(!new RecoveryPermission(500).consume(499,true));
  check(!new RecoveryPermission(500).consume(500+TIMEOUT_MS,true));
  check(new RecoveryPermission(500).consume(499+TIMEOUT_MS,true));
  check(result(false,false,false,false)==Result.DISCONNECTED);
  check(result(false,true,false,false)==Result.DENIED);
  check(result(false,true,false,true)==Result.TIMEOUT);
  check(!restricted("permission denied"));
  check(restricted("SecurityException: need android.permission.GRANT_RUNTIME_PERMISSIONS\n"));
  check(result(false,true,true,true)==Result.RESTRICTED);
  check(result(false,true,true,false)==Result.RESTRICTED);
  for(int mask=0;mask<8;mask++)check(result(true,(mask&1)!=0,(mask&2)!=0,(mask&4)!=0)==Result.GRANTED);
  System.out.println("Verified local, single-use recovery permission consent, expiry, cancellation and results");
 }
}
