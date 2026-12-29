package studio.glide.touch;

/** One compound HID descriptor for both transports. Only typed reports reach hid(1). */
final class MacHid {
 static final String NAME="Glide WiFi Pad";
 // HID Digitizer / Touch Pad, report 3. Each contact carries three status bits, ID and XY.
 static final String CONTACT="0922a102094709420941150025017501950381027505950181030951257f75088102"+
    "a40501093026c012460004551d651175108102093126800c46aa028102b4c0";
 static final String DESC="050d0905a1018503"+CONTACT+CONTACT+
    "050d0954150025027508950181020509190129022501750195028102750695018103c0";
 static byte[] descriptor(){
  String hex=
   // Full keyboard (ID 1), boot-compatible layout.
   "05010906a1018501050719e029e715002501750195088102950175088101"+
   "95057501050819012905910295017503910195067508150025650507190029658100c0"+
   // Mouse (ID 2): buttons, X/Y, vertical wheel, horizontal AC Pan.
   "05010902a10185020901a10005091901290315002501950375018102950175058101"+
   "05010930093109381581257f750895038106050c0a380295018106c0c0"+DESC;
  byte[] desc=new byte[hex.length()/2];
  for(int i=0;i<desc.length;i++)desc[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
  return desc;
 }
 static String numbers(byte[] bytes){
  StringBuilder result=new StringBuilder();
  for(byte b:bytes){
   if(result.length()!=0)result.append(',');
   result.append(b&255);
  }
  return result.toString();
 }
 static String register(){
  // "bluetooth" is the virtual HID bus type that Android classifies as an
  // external touchpad. Neither the Bluetooth radio nor a paired host is used.
  return "{\"command\":\"register\",\"id\":7,\"name\":\""+NAME+
   "\",\"vid\":65281,\"pid\":11,\"bus\":\"bluetooth\",\"descriptor\":["+numbers(descriptor())+
   "],\"feature_reports\":[{\"id\":4,\"data\":[4,2]}]}\n";
 }
 static String report(int id,byte[] data){
  return "{\"id\":7,\"command\":\"report\",\"report\":["+id+","+numbers(data)+"]}\n";
 }
 static String frame(int f){
  if(!Frames.validMac(f))throw new IllegalArgumentException();
  int type=f>>>24,x=Frames.dx(f),y=Frames.dy(f);
  if(type==Frames.MAC_KEY)return report(1,new byte[]{(byte)(x==MacGesture.F11?0:1),0,(byte)x,0,0,0,0,0});
  return report(3,MacGesture.data(type&3,x+2400,y+1600,(type-Frames.MAC_PAD)>>>2));
 }
 static final String KEY_UP=report(1,new byte[8]);
 static final String RELEASE=frame(Frames.MAC_PAD<<24)+KEY_UP;
 static int port(String input){
  if(!input.matches("[0-9]{4,5}"))return 0;
  int value=Integer.parseInt(input);
  return value>=1024&&value<=65535?value:0;
 }
 // Android may merge the two HID nodes and retain the keyboard node's name.
 static boolean matches(int vendor,int product,String name,boolean touchpad,boolean mouse){
  return vendor==65281&&product==11&&touchpad&&mouse&&
    (NAME.equals(name)||(NAME+" Keyboard").equals(name)||(NAME+" Touchpad").equals(name));
 }
 static boolean desktop(CharSequence pkg,CharSequence activity){
  return pkg!=null&&activity!=null&&"com.oplus.remotecontrol".contentEquals(pkg)&&
   activity.toString().endsWith(".RemoteControlDesktopActivity");
 }
}
