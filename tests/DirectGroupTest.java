package studio.glide.touch;
import static studio.glide.touch.DirectGroup.Action.*;
public class DirectGroupTest {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 static void rotatingGroup(){
  String pad="Example Pad",old="DIRECT-Y2-"+pad,name="DIRECT-sy-"+pad;
  for(String absent:new String[]{null,""}){
   DirectGroup joined=new DirectGroup(false,name,"p2p0",absent,0);
   check(joined.action(false,true,pad,old)==REUSE);
   check(joined.action(false,true,pad,"")==REUSE);
   check(joined.action(false,false,pad,old)==LEAVE);
   check(joined.action(false,true,"Pad",old)==LEAVE);
   check(joined.action(false,true,null,old)==LEAVE);
   check(joined.action(false,true,"",old)==LEAVE);
   check(joined.action(true,true,pad,old)==LEAVE);
   check(!joined.same(new DirectGroup(false,old,"p2p0",absent,0)));
  }
  check(new DirectGroup(false,name,"p2p0","Other",0).action(false,true,pad,old)==LEAVE);
  check(new DirectGroup(false,name,"p2p0",null,2).action(false,true,pad,old)==LEAVE);
  check(new DirectGroup(true,name,"p2p0",null,1).action(true,true,pad,old)==LEAVE);
  for(String malformed:new String[]{name+" Plus","DIRECT-xy-Other "+pad,"DIRECT-xyz-"+pad,
      "DIRECT-!p-"+pad,"DIRECT-Xy"+pad,"not-DIRECT-ab-"+pad,pad,"DIRECT-xx-"}){
   check(new DirectGroup(false,malformed,"p2p0","",0).action(false,true,pad,old)==LEAVE);
  }
  System.out.println("Verified rotating group prefixes, missing owner and exact pinned target routing");
 }
 public static void main(String[] args){
  rotatingGroup();
  DirectGroup empty=new DirectGroup(true,"old","p2p0",null,0);
  DirectGroup one=new DirectGroup(true,"old","p2p0","phone",1);
  DirectGroup many=new DirectGroup(true,"old","p2p0","phone",2);
  DirectGroup joined=new DirectGroup(false,"old","p2p0","pad",0);
  check(one.stillJoinedBy(one,"phone"));
  check(!one.stillJoinedBy(empty,"phone")&&!one.stillJoinedBy(many,"phone"));
  check(!one.stillJoinedBy(joined,"pad")&&!one.stillJoinedBy(null,"phone"));
  check(!one.stillJoinedBy(one,"other")&&!one.stillJoinedBy(one,""));
  check(!one.stillJoinedBy(new DirectGroup(true,"old","p2p0",null,1),"phone"));
  check(!one.stillJoinedBy(new DirectGroup(true,"new","p2p0","phone",1),"phone"));
  check(!one.stillJoinedBy(new DirectGroup(true,"old","p2p1","phone",1),"phone"));
  check(empty.action(true,true,"phone","old")==REUSE);
  check(empty.action(true,true,"phone","different")==ASK);
  check(empty.action(true,false,"phone","old")==ASK);
  check(one.action(true,true,"phone","")==REUSE);
  check(one.action(true,true,"different","old")==LEAVE);
  check(one.action(true,false,"phone","old")==LEAVE);
  check(many.action(true,true,"phone","old")==LEAVE);
  check(joined.action(false,true,"pad","")==REUSE);
  check(joined.action(false,true,"other","old")==LEAVE);
  check(joined.action(false,false,"pad","old")==LEAVE);
  check(joined.action(true,true,"pad","old")==LEAVE);
  check(one.action(false,true,"phone","old")==LEAVE);
  check(new DirectGroup(false,"old","p2p0",null,0).action(false,true,"pad","old")==REUSE);
  check(new DirectGroup(false,"old","p2p0",null,0).action(false,true,"pad","")==LEAVE);
  check(empty.same(one)&&!one.same(joined)&&!one.same(null));
  check(!one.same(new DirectGroup(true,"new","p2p0","phone",1)));
  check(!one.same(new DirectGroup(true,"old","p2p1","phone",1)));
  check(new DirectGroup(true,null,"p2p0",null,0).action(true,true,"phone",null)==LEAVE);
  System.out.println("Verified idle and joined groups, role/peer mismatch, multiple clients and group replacement");
 }
}
