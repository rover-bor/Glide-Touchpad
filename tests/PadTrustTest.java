package studio.glide.touch;

import java.util.HashMap;
import java.util.Map;

public final class PadTrustTest {
 static void check(boolean result,String name){
  if(!result)throw new AssertionError(name);
 }
 public static void main(String[] args)throws Exception{
  Map<String,String> saved=new HashMap<>();
  String pad=PadTrust.fingerprint(new byte[]{1,2,3});
  String other=PadTrust.fingerprint(new byte[]{4,5,6});
  String pair=PadTrust.pairCode(pad,other);
  check(!pair.equals(PadTrust.pairCode(other,pad))&&!pair.equals(PadTrust.pairCode(pad,pad)),"pair binds both roles");
  check(pad.length()==64&&PadTrust.code(pad).equals("0390 58C6 F2C0"),"pairing code compatibility");
  check(!PadTrust.allows(saved,pad,false)&&!PadTrust.allows(saved,pad,true),"first connection");
  saved.put(pad,PadTrust.PREVIEW);
  check(PadTrust.allows(saved,pad,true)&&!PadTrust.allows(saved,pad,false),"preview only");
  saved.put(pad,PadTrust.CONTROL);
  check(PadTrust.allows(saved,pad,false)&&PadTrust.allows(saved,pad,true),"remembered pad");
  check(!PadTrust.allows(saved,other,false),"different pad");
  check(!PadTrust.allows(saved,pad.substring(0,12)+other.substring(12),false),"full fingerprint required");
  saved.put(other,PadTrust.CONTROL);
  saved.remove(pad);
  check(!PadTrust.allows(saved,pad,false)&&PadTrust.allows(saved,other,false),"forget only selected pad");
  saved.put(pad,"unknown");
  check(!PadTrust.allows(saved,pad,true)&&!PadTrust.allows(saved,null,false),"invalid grant");
  System.out.println("Verified remembered pads, preview scope, full identities and revocation");
 }
}
