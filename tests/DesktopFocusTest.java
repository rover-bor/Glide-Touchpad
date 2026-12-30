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
  System.out.println("Verified desktop-first and connect-first ordering, peer binding, foreground loss and reset");
 }
}
