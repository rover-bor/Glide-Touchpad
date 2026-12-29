package studio.glide.touch;

public class GestureRecoveryTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  for(int mask=0;mask<32;mask++){
   for(int last=-1;last<8;last++)for(int now=-1;now<10;now++){
    boolean result=GestureRecovery.eligible(last,now,(mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0);
    check(result==(mask==31&&last>=0&&now==last+1));
   }
  }
  String full="app/app.Service",shortName="app/.Service";
  check(GestureRecovery.contains("other/.A:"+full+":other/.B",full,shortName));
  check(GestureRecovery.contains(shortName+":other/.B",full,shortName));
  for(String item:new String[]{null,"","other/.Service","other/"+full,"app/app.Service2","app/.ServiceX:"})
   check(!GestureRecovery.contains(item,full,shortName));
  check(GestureRecovery.unchanged("","",full,shortName));
  check(GestureRecovery.unchanged("other/.A","other/.A",full,shortName));
  check(!GestureRecovery.unchanged("other/.A","other/.B",full,shortName));
  check(!GestureRecovery.unchanged("other/.A",null,full,shortName));
  check(!GestureRecovery.unchanged(null,null,full,shortName));
  check(!GestureRecovery.unchanged(full,full,full,shortName));
  check(!GestureRecovery.unchanged(shortName,shortName,full,shortName));
  check(GestureRecovery.matches("pad1","pad1",true));
  check(!GestureRecovery.matches("pad1","pad1",false));
  check(!GestureRecovery.matches("pad1","pad2",true));
  check(!GestureRecovery.matches("pad1",null,true));
  check(!GestureRecovery.matches(null,null,true));
  // A delayed first focus cannot run auto-connect ahead of the request.
  check(GestureRecovery.waitForService(false,true,false,8000,7500));
  check(GestureRecovery.waitForService(false,false,true,7499,7500));
  check(!GestureRecovery.waitForService(false,false,true,7500,7500));
  check(!GestureRecovery.waitForService(true,true,true,1500,7500));
  check(!GestureRecovery.waitForService(false,false,false,100,7500));
  System.out.println("Verified normal shutdown, consent, target changes, boot, binding delays and service list checks");
 }
}
