package studio.glide.touch;
import static studio.glide.touch.PhoneConsent.*;

public class PhoneConsentTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 static boolean submit(PhoneConsent c,long now){return c.submit(now,true,true,true,true,true,true);}
 static PhoneConsent ready(){
  PhoneConsent c=new PhoneConsent(100);
  check(!c.confirm(101)&&!submit(c,102));
  check(c.paired(103)&&!c.paired(104)&&!submit(c,105));
  check(c.confirm(106)&&!c.confirm(107));return c;
 }
 public static void main(String[] args){
  for(int m=0;m<64;m++){
   PhoneConsent c=ready();
   check(c.submit(108,(m&1)>0,(m&2)>0,(m&4)>0,(m&8)>0,(m&16)>0,(m&32)>0)==(m==63));
   check(!submit(c,109));
  }
  for(Result result:Result.values()){
   PhoneConsent c=ready();
   check(submit(c,110));
   boolean retry=c.retry(result,112);
   check(retry==(result==Result.RESTRICTED));
   check(!submit(c,113));
   check(c.confirm(114)==retry);
   if(retry){
    check(submit(c,115)&&!submit(c,116));
    check(!c.retry(result,117)&&!c.confirm(118));
   }
  }
  PhoneConsent stopped=ready();stopped.close();
  check(!submit(stopped,108)&&!stopped.confirm(109)&&!stopped.paired(110));
  check(!submit(ready(),106+RecoveryPermission.TIMEOUT_MS));
  check(!submit(ready(),105));
  PhoneConsent late=new PhoneConsent(100);
  check(!late.live(99)&&late.paired(120)&&late.confirm(100+LIFETIME-1));
  check(!submit(late,100+LIFETIME)&&!late.live(100+LIFETIME));
  System.out.println("Verified explicit phone consent, foreground, Wi-Fi, single retry, expiry and cancellation");
 }
}
