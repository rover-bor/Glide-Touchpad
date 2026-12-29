package studio.glide.touch;

/** Tablet instructions only. Never interpret a phone response as a local grant. */
enum TabletHelp {
 NONE, PREPARE, ADDRESS, PAIR, CLEANUP;

 static boolean available(boolean wirelessSupported,boolean owner,boolean granted){
  return wirelessSupported&&owner&&!granted;
 }
 // The user may have opened Settings, paired or even granted permission
 // before returning. Persist only the need for the cleanup instructions.
 boolean needsCleanup(){return this==ADDRESS||this==PAIR||this==CLEANUP;}
 static TabletHelp resume(boolean pending){return pending?CLEANUP:NONE;}
 TabletHelp review(boolean active,boolean granted){
  if(needsCleanup()&&(granted||active))return CLEANUP;
  if(this==PREPARE&&granted)return NONE;
  return this;
 }
 TabletHelp cancel(){return resume(needsCleanup());}
}
