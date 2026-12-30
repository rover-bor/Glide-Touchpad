package studio.glide.touch;

/** Main-thread state. Window observation can precede both TLS and HID startup.
 * Keep only the foreground match, never a list of apps or window contents. */
final class DesktopFocus {
 private boolean observing,remote;
 void start(){observing=true;}
 void stop(){observing=false;remote=false;}
 boolean active(){return observing&&remote;}
 boolean changed(CharSequence pkg,CharSequence activity){
  boolean next=observing&&MacHid.desktop(pkg,activity);
  if(next==remote)return false;
  remote=next;return true;
 }
 boolean mayAccept(String selected,String target,String peer,boolean trusted,boolean returning,
                   boolean macOffered,boolean preview,boolean locked){
  return active()&&selected!=null&&selected.equals(target)&&selected.equals(peer)&&
    trusted&&returning&&macOffered&&!preview&&!locked;
 }
}
