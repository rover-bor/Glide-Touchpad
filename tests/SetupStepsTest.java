package studio.glide.touch;

import static studio.glide.touch.SetupSteps.Step.*;

public class SetupStepsTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  SetupSteps s=new SetupSteps();
  check(s.basic()==WIFI&&s.mac()==UNSUPPORTED);
  s.wifi=true;
  check(s.basic()==LOCATION);
  s.location=true;
  check(s.basic()==NEARBY);
  s.nearby=true;
  check(s.basic()==ACCESSIBILITY);
  s.accessibility=true;
  check(s.basic()==START);
  s.active=true;check(s.basic()==WAIT);
  s.linked=true;s.preview=true;check(s.basic()==PREVIEW);
  s.preview=false;check(s.basic()==CONNECTED);
  s.supported=true;check(s.mac()==UPDATE);
  s.offered=true;check(s.mac()==NETWORK);
  s.network=true;check(s.mac()==PAIR);
  s.wireless=0;check(s.mac()==DEBUG);
  s.wireless=1;check(s.mac()==PAIR);
  s.busy=true;check(s.mac()==STARTING);
  s.paired=true;s.busy=false;check(s.mac()==ENABLE);
  s.enabled=true;check(s.mac()==TRUST);
  s.trusted=true;check(s.mac()==STARTING);
  s.ready=true;s.busy=true;check(s.mac()==READY);
  s.linked=s.ready=s.active=s.busy=false;
  s.wireless=0;check(s.mac()==DEBUG);
  s.wireless=1;check(s.mac()==START);
  s.accessibility=false;check(s.mac()==ACCESSIBILITY);
  s.error=true;check(s.mac()==FIX);
  // Neither missing privileged settings access nor a reboot forces pairing again.
  s.wireless=-1;s.error=false;check(s.mac()==ACCESSIBILITY);
  s.accessibility=true;
  for(int mask=0;mask<64;mask++){
   s.paired=(mask&1)!=0;s.enabled=(mask&2)!=0;s.ready=(mask&4)!=0;
   s.linked=(mask&8)!=0;s.preview=(mask&16)!=0;s.trusted=(mask&32)!=0;
   if(s.paired)check(s.mac()!=PAIR);
   if(s.mac()==READY)check(s.linked&&s.trusted&&!s.preview&&s.enabled&&s.ready);
  }
  System.out.println("Verified setup guide, manual access, unknown settings, preview, pairing and reboot paths");
 }
}
