package studio.glide.touch;

/** Numeric, private IPv4 endpoints only. No DNS lookup or shorthand address parsing. */
final class TabletAddress {
 final String host;
 final int port;
 private final int address;

 private TabletAddress(String host,int port,int address){
  this.host=host;this.port=port;this.address=address;
 }
 @Override public String toString(){return host+":"+port;}

 private static int number(String text,int max){
  if(text.isEmpty()||text.length()>5||text.length()>1&&text.charAt(0)=='0')return -1;
  int n=0;
  for(int i=0;i<text.length();i++){
   char c=text.charAt(i);
   if(c<'0'||c>'9')return -1;
   n=n*10+c-'0';
  }
  return n<=max?n:-1;
 }
 private static int privateIp(String text){
  if(text==null||text.length()>15)return 0;
  String[] parts=text.split("\\.",-1);
  if(parts.length!=4)return 0;
  int ip=0;
  for(String part:parts){
   int n=number(part,255);
   if(n<0)return 0;
   ip=(ip<<8)|n;
  }
  if((ip>>>24)==10||(ip>>>20)==0xac1||(ip>>>16)==0xc0a8)return ip;
  return 0;
 }
 static TabletAddress parse(String hostOrEndpoint,String port){
  if(hostOrEndpoint==null||port==null||hostOrEndpoint.length()>21)return null;
  String host=hostOrEndpoint;
  int colon=host.indexOf(':');
  if(colon>=0){
   String pasted=host.substring(colon+1);
   if(!port.isEmpty()&&!port.equals(pasted))return null;
   port=pasted;
   host=host.substring(0,colon);
  }
  int ip=privateIp(host),p=number(port,65535);
  return ip==0||p<1024?null:new TabletAddress(host,p,ip);
 }
 boolean onLink(String phoneIp,int prefixLength){
  int phone=privateIp(phoneIp);
  if(phone==0||phone==address||prefixLength<1||prefixLength>30)return false;
  int mask=-1<<(32-prefixLength);
  int network=phone&mask,broadcast=network|~mask;
  return (address&mask)==network&&address!=network&&address!=broadcast&&
   phone!=network&&phone!=broadcast;
 }
 int pairingPort(String text){
  if(text==null)return 0;
  TabletAddress pair=text.indexOf(':')<0?parse(host,text):parse(text,"");
  return pair==null||!host.equals(pair.host)||pair.port==port?0:pair.port;
 }
 static boolean validCode(String code){
  return code!=null&&code.matches("[0-9]{6}");
 }
}
