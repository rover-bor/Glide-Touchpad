package studio.glide.touch;

/** One temporary pairing. A retry needs both a policy rejection and a fresh tap. */
final class PhoneConsent {
 static final long LIFETIME=5*60*1000L;
 enum Result { PAIRED, FAILED, DISCONNECTED, RESTRICTED, SENT, UNKNOWN, CANCELLED }
 private final long start;
 private boolean paired,closed;
 private int requests;
 private RecoveryPermission pending;
 PhoneConsent(long now){start=now;}
 boolean live(long now){return !closed&&now>=start&&now-start<LIFETIME;}
 boolean paired(long now){
  if(!live(now)||paired)return false;
  paired=true;
  return true;
 }
 boolean confirm(long now){
  if(!live(now)||!paired||pending!=null||requests>=2)return false;
  pending=new RecoveryPermission(now);return true;
 }
 boolean submit(long now,boolean visible,boolean focused,boolean unlocked,boolean sender,boolean idle,boolean sameNetwork){
  if(pending==null)return false;
  boolean ok=pending.consume(now,live(now)&&visible&&focused&&unlocked&&sender&&idle&&sameNetwork);
  if(ok)requests++;
  return ok;
 }
 boolean retry(Result result,long now){
  if(!live(now)||pending==null||requests!=1||result!=Result.RESTRICTED){
   close();return false;
  }
  pending.cancel();pending=null;return true;
 }
 void close(){closed=true;if(pending!=null)pending.cancel();pending=null;}
}
