package studio.glide.touch;

public final class WifiStandbyTest {
 static void check(boolean ok){if(!ok)throw new AssertionError("Wi-Fi standby");}
 public static void main(String[] args){
  WifiStandby s=new WifiStandby();
  check(!s.begin(100,"pad","other",true,false));
  check(!s.begin(100,"pad",null,true,false));
  check(!s.begin(100,"pad","pad",false,false));
  check(!s.begin(100,"pad","pad",true,true));
  check(s.begin(100,"pad","pad",true,false));
  check(!s.expired(60099)&&s.resume(60099,59500,false));
  check(!s.expired(60100));
  check(s.begin(62000,"pad","pad",true,false));
  check(s.expired(122000)&&!s.resume(122000,121000,false));
  check(s.begin(130000,"pad","pad",true,false)&&!s.resume(140000,130500,false));
  check(s.begin(145000,"pad","pad",true,false)&&!s.resume(145010,145000,true));
  for(boolean mac:new boolean[]{true,false}){
   Frames f=new Frames();
   while(f.data.offer(Frames.HOME<<24)){}
   f.releaseWifi(mac);
   check(f.data.remove()==(Frames.PAN_END<<24));
   check(f.data.remove()==0);
   if(mac)check(f.data.remove()==(Frames.MAC_PAD<<24));
   check(f.data.isEmpty());
  }
  System.out.println("Verified trusted standby, resume, expiry, stale connection, lock and input releases");
 }
}
