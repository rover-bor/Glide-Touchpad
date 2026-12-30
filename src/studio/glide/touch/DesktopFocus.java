package studio.glide.touch;

/** Main-thread state. Window observation can precede both TLS and HID startup.
 * Keep only the foreground match, never a list of apps or window contents. */
final class DesktopFocus {
 private boolean observing,remote,confirmed;
 private long revision;
 long revision(){return revision;}
 // Window events can start the wait for a pinned peer. Only a fresh
 // WindowManager confirmation can enable HID input.
 boolean verified(){return active()&&confirmed;}
 void invalidate(){revision++;confirmed=false;}
 boolean confirm(long ticket,boolean match){
  if(!observing||ticket!=revision)return false;
  boolean changed=remote!=match||confirmed!=match;
  remote=confirmed=match;
  return changed;
 }
 void start(){observing=true;}
 void stop(){invalidate();observing=false;remote=false;}
 boolean active(){return observing&&remote;}
 boolean changed(CharSequence pkg,CharSequence activity){
  boolean next=observing&&MacHid.desktop(pkg,activity);
  revision++;
  if(!next)confirmed=false;
  if(next==remote)return false;
  remote=next;return true;
 }
 boolean mayAccept(String selected,String target,String peer,boolean trusted,boolean returning,
                   boolean macOffered,boolean preview,boolean locked){
  return active()&&selected!=null&&selected.equals(target)&&selected.equals(peer)&&
    trusted&&returning&&macOffered&&!preview&&!locked;
 }
}
