package studio.glide.touch;

/** A single, expiring confirmation. No saved consent or automatic retry. */
final class RecoveryPermission {
 enum Result { GRANTED, DISCONNECTED, DENIED, RESTRICTED, TIMEOUT, CANCELLED }
 static final long TIMEOUT_MS=12000;
 private final long started;
 private boolean consumed;

 RecoveryPermission(long started){this.started=started;}
 static boolean allowed(boolean foreground,boolean focused,boolean unlocked,boolean receiver,
                        boolean paired,boolean active,boolean granted){
  return foreground&&focused&&unlocked&&receiver&&paired&&!active&&!granted;
 }
 // Called once, on the UI thread, after the authenticated local connection.
 synchronized boolean consume(long now,boolean allowed){
  if(consumed)return false;
  consumed=true;
  return allowed&&now>=started&&now-started<TIMEOUT_MS;
 }
 synchronized void cancel(){consumed=true;}
 static boolean restricted(String response){
  return response.contains("android.permission.GRANT_RUNTIME_PERMISSIONS");
 }
 static Result result(boolean granted,boolean submitted,boolean restricted,boolean timedOut){
  if(granted)return Result.GRANTED;
  if(submitted&&restricted)return Result.RESTRICTED;
  if(timedOut)return Result.TIMEOUT;
  return submitted?Result.DENIED:Result.DISCONNECTED;
 }
}
