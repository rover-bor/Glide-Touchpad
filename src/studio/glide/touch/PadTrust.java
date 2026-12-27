package studio.glide.touch;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Map;

/** Only the complete fingerprint identifies a pad. The short code is for the UI. */
final class PadTrust {
 static final String CONTROL="control", PREVIEW="preview";
 static String fingerprint(byte[] certificate)throws NoSuchAlgorithmException{
  byte[] hash=MessageDigest.getInstance("SHA-256").digest(certificate);
  StringBuilder s=new StringBuilder(64);
  for(byte b:hash)s.append(String.format(Locale.US,"%02X",b&255));
  return s.toString();
 }
 static String pairCode(String pad,String receiver)throws NoSuchAlgorithmException{
  return code(fingerprint((pad+receiver).getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
 }
 static String code(String fingerprint){
  return fingerprint.substring(0,4)+" "+fingerprint.substring(4,8)+" "+fingerprint.substring(8,12);
 }
 static boolean allows(Map<String,?> trusted,String fingerprint,boolean preview){
  if(fingerprint==null||fingerprint.length()!=64)return false;
  Object grant=trusted.get(fingerprint);
  return CONTROL.equals(grant)||(preview&&PREVIEW.equals(grant));
 }
}
