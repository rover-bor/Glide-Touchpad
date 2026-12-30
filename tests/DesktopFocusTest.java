package studio.glide.touch;
public final class DesktopFocusTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  String pkg="com.oplus.remotecontrol", screen=pkg+".feature.desktop.activity.RemoteControlDesktopActivity";
  DesktopFocus f=new DesktopFocus();
  check(!f.changed(pkg,screen)&&!f.active());
  f.start();
  check(f.changed(pkg,screen)&&f.active());
  f.start(); // Device registration and TLS completion must preserve an earlier event.
  check(f.active()&&!f.changed(pkg,screen));
  for(int bits=0;bits<128;bits++){
   boolean ok=f.mayAccept("selected",(bits&1)==0?"selected":"changed",(bits&2)==0?"selected":"other",
     (bits&4)==0,(bits&8)==0,(bits&16)==0,(bits&32)!=0,(bits&64)!=0);
   check(ok==(bits==0));
  }
  check(!f.mayAccept(null,null,null,true,true,true,false,false));
  check(f.changed(pkg,"android.app.AlertDialog")&&!f.active());
  check(!f.mayAccept("id","id","id",true,true,true,false,false));
  check(!f.changed("other",screen)&&!f.active());
  check(f.changed(pkg,screen)&&f.active());
  check(f.changed(null,null)&&!f.active());
  check(f.changed(pkg,screen));
  f.stop();
  check(!f.active()&&!f.changed(pkg,screen));
  f.start();
  check(!f.active());
  check(f.changed(pkg,screen));
  // A noisy window event pauses immediately. No second enter event is
  // required when WindowManager still reports the remote desktop.
  long first=f.revision();
  check(!f.verified()&&f.confirm(first,true)&&f.verified());
  check(f.changed(pkg,"android.widget.FrameLayout")&&!f.verified());
  check(!f.confirm(first,true)&&!f.active());
  check(f.confirm(f.revision(),true)&&f.verified());
  long beforeSwitch=f.revision();
  check(f.changed("other","OtherActivity")&&!f.verified());
  check(!f.confirm(beforeSwitch,true)&&!f.verified());
  check(!f.confirm(f.revision(),false)&&!f.active());
  check(f.changed(pkg,screen)&&!f.verified());
  check(f.confirm(f.revision(),false)&&!f.active()); // real dialog
  check(f.confirm(f.revision(),true)&&f.verified()); // event missed
  long beforeTimeout=f.revision();
  f.invalidate();
  check(!f.verified()&&!f.confirm(beforeTimeout,true));
  check(f.confirm(f.revision(),true)&&f.verified());
  long beforeStop=f.revision();
  f.stop();f.start();
  check(!f.confirm(beforeStop,true)&&!f.verified()&&!f.active());
  System.out.println("Verified desktop recheck, transient events, stale callbacks, lockout and missing notifications");
  System.out.println("Verified desktop-first and connect-first ordering, peer binding, foreground loss and reset");
 }
}
