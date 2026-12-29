package studio.glide.touch;

import static studio.glide.touch.TabletHelp.*;

public class TabletHelpTest {
 static void check(boolean condition){if(!condition)throw new AssertionError();}
 public static void main(String[] args){
  for(int flags=0;flags<8;flags++){
   boolean supported=(flags&1)!=0,owner=(flags&2)!=0,granted=(flags&4)!=0;
   check(available(supported,owner,granted)==(flags==3));
  }
  check(resume(false)==NONE&&resume(true)==CLEANUP);
  check(PREPARE.review(true,false)==PREPARE);
  check(PREPARE.review(false,true)==NONE);
  check(PREPARE.cancel()==NONE);
  for(TabletHelp step:new TabletHelp[]{ADDRESS,PAIR,CLEANUP}){
   check(step.needsCleanup());
   check(step.review(false,false)==step);
   check(step.review(false,true)==CLEANUP);
   check(step.review(true,false)==CLEANUP);
   check(step.review(true,true)==CLEANUP);
   check(step.cancel()==CLEANUP);
   check(resume(step.needsCleanup())==CLEANUP);
  }
  check(!NONE.needsCleanup()&&!PREPARE.needsCleanup());
  System.out.println("Verified tablet setup eligibility, cancellation, grant and cleanup reminders");
 }
}
