package studio.glide.touch;

import static studio.glide.touch.TabletAddress.*;

public class TabletAddressTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  TabletAddress pad=parse("192.168.3.129","45678");
  check(pad!=null&&pad.host.equals("192.168.3.129")&&pad.port==45678);
  check(pad.toString().equals("192.168.3.129:45678"));
  check(parse(pad.toString(),"").port==45678);
  check(parse(pad.toString(),"45678").port==45678);
  check(parse(pad.toString(),"45679")==null);
  check(parse("10.0.0.1:1024","")!=null);
  check(parse("172.16.0.1:65535","")!=null);
  check(parse("172.31.255.254:31234","")!=null);
  for(String host:new String[]{null,"","localhost","10.1","0x0a.0.0.1","10.0.0.1.","10.0..1",
   "10.0.0.256","10.0.-1.1","10.0.0.01","10.0.0.１"," 10.0.0.1","10.0.0.1\n","10.0.0.1\0",
   "10.0.0.1:","10.0.0.1::45678","::ffff:10.0.0.1","10.0.0.1@localhost","127.0.0.1","0.0.0.0",
   "8.8.8.8","172.15.0.1","172.32.0.1","192.167.1.1","192.169.1.1","169.254.0.1","224.0.0.1"}){
   check(parse(host,"45678")==null);
   check(!pad.onLink(host,24));
  }
  for(String port:new String[]{null,"","0","1023","65536","4294970000","+4567","01234"," -1",
   "3214\r","４５６７","１２34","1234:5678","1234\0"}){
   check(parse(pad.host,port)==null);
   check(parse(pad.host+":"+port,"")==null);
   check(pad.pairingPort(port)==0);
  }
  check(pad.onLink("192.168.3.130",30));
  check(!pad.onLink(pad.host,24));
  check(!pad.onLink("192.168.3.128",25));
  check(!pad.onLink("192.168.3.127",25));
  check(!pad.onLink("192.168.3.255",25));
  check(pad.onLink("192.168.2.255",23));
  check(!pad.onLink("192.168.2.255",24));
  for(int p:new int[]{-1,0,31,32,33,65})check(!pad.onLink("192.168.3.130",p));
  check(!parse("192.168.3.128","4321").onLink("192.168.3.130",25));
  check(!parse("192.168.3.255","4321").onLink("192.168.3.130",25));
  check(pad.pairingPort("32100")==32100);
  check(pad.pairingPort(pad.host+":32100")==32100);
  check(pad.pairingPort("192.168.3.130:32100")==0);
  check(pad.pairingPort("45678")==0&&pad.pairingPort(pad.toString())==0);
  check(validCode("000001")&&validCode("987654"));
  for(String s:new String[]{null,"","12345","1234567","123456\n"," 12345","12345７","+12345"})
   check(!validCode(s));
  System.out.println("Verified private Wi-Fi addresses, subnet boundaries, distinct ports and pairing codes");
 }
}
