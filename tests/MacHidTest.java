package studio.glide.touch;

public class MacHidTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  check(MacHid.port("65535")==65535&&MacHid.port("1024")==1024);
  for(String invalid:new String[]{"","0","1023","65536","000000","+1234","-2000","12.34","80","abc","1234\n"})
   check(MacHid.port(invalid)==0);
  check(MacHid.desktop("com.oplus.remotecontrol","com.oplus.remotecontrol.view.RemoteControlDesktopActivity"));
  check(!MacHid.desktop("other","com.oplus.remotecontrol.view.RemoteControlDesktopActivity"));
  check(!MacHid.desktop("com.oplus.remotecontrol","android.app.AlertDialog"));
  check(!MacHid.desktop(null,null));
  for(String suffix:new String[]{""," Keyboard"," Touchpad"}){
   String name=MacHid.NAME+suffix;
   check(MacHid.matches(65281,11,name,true,true));
   check(!MacHid.matches(65281,11,name,false,true));
   check(!MacHid.matches(65281,11,name,true,false));
   check(!MacHid.matches(65281,12,name,true,true));
   check(!MacHid.matches(123,11,name,true,true));
  }
  check(!MacHid.matches(65281,11,"Other Keyboard",true,true));
  String reg=MacHid.register();
  check(reg.contains("5,1,9,6,161,1,133,1")&&reg.contains("5,1,9,2,161,1,133,2")&&reg.contains("5,13,9,5,161,1,133,3"));
  for(int type=0;type<256;type++){
   int f=type<<24;
   if(!Frames.validMac(f)){
    try{MacHid.frame(f);throw new AssertionError();}catch(IllegalArgumentException expected){}
   }
  }
  for(int k:new int[]{MacGesture.LEFT,MacGesture.RIGHT,MacGesture.UP,MacGesture.F11}){
   String report=MacHid.frame((Frames.MAC_KEY<<24)|(k<<12));
   check(report.contains("[1,"+(k==MacGesture.F11?0:1)+",0,"+k+",0,0,0,0,0]"));
  }
  for(int c=0;c<3;c++)for(int b=0;b<3;b++)for(int x:new int[]{-2000,0,2000})for(int y:new int[]{-1540,0,1540}){
   int f=((Frames.MAC_PAD+4*b+c)<<24)|((x&4095)<<12)|(y&4095);
   check(MacHid.frame(f).equals(MacHid.report(3,MacGesture.data(c,x+2400,y+1600,b))));
  }
  check(MacHid.RELEASE.endsWith(MacHid.KEY_UP)&&MacHid.RELEASE.split("\n").length==2);
  System.out.println("MacHidTest passed");
 }
}
