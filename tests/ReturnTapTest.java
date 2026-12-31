package studio.glide.touch;

public final class ReturnTapTest {
 static void check(boolean ok){if(!ok)throw new AssertionError("return tap");}
 static ReturnTap held(){
  ReturnTap tap=new ReturnTap();
  tap.open(1000,"pad","pad");
  check(tap.defer(1120,"pad")&&tap.waiting());
  return tap;
 }
 public static void main(String[] args){
  ReturnTap tap=new ReturnTap();
  check(!tap.defer(100,"pad"));
  tap.open(1000,null,"pad");
  check(!tap.defer(1050,"pad"));
  tap.open(1000,"other","pad");
  check(!tap.defer(1050,"pad"));
  tap.open(1000,"pad","pad");
  check(!tap.defer(1050,"other"));
  tap.open(1000,"pad","pad");
  check(!tap.defer(1601,"pad"));
  tap.open(1000,"pad","pad");
  check(!tap.confirmed(1050,1040,"pad","pad",true));
  check(!tap.defer(1120,"pad")); // Already ready, use the normal click path.
  tap=held();
  check(!tap.confirmed(1125,999,"pad","pad",true)&&tap.waiting());
  check(tap.confirmed(1210,1200,"pad","pad",true));
  check(!tap.confirmed(1211,1201,"pad","pad",true)&&!tap.waiting());
  check(held().confirmed(1440,1439,"pad","pad",true));
  check(!held().confirmed(1441,1440,"pad","pad",true));
  check(!held().confirmed(1250,1240,"other","pad",true));
  check(!held().confirmed(1250,1240,"pad","other",true));
  check(!held().confirmed(1250,1240,"pad",null,true));
  check(!held().confirmed(1250,1240,"pad","pad",false));
  tap=held();tap.clear();
  check(!tap.confirmed(1250,1240,"pad","pad",true));
  tap=held();tap.open(1300,"pad","pad");
  check(!tap.confirmed(1350,1290,"pad","pad",true)&&!tap.waiting());
  System.out.println("Verified single tap, stale reply, timeout, focus loss, trust and target changes");
 }
}
