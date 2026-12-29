package studio.glide.touch;

import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import io.github.muntashirakon.adb.AdbStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static studio.glide.touch.PhoneConsent.Result;

/** A short-lived, user-initiated Android wireless debugging session.
 * The tablet address comes only from the local form, never a Glide peer or intent. */
final class PhoneGrant {
 private static final String NAME="GlidePhone@setup";
 private static final String ALIAS="GlidePhoneSetup-v1";
 private static final String COMMAND="exec:/system/bin/pm grant --user 0 studio.glide.touch.debug android.permission.WRITE_SECURE_SETTINGS";
 private static PhoneGrant holder;
 final TabletAddress address;
 final PhoneConsent consent=new PhoneConsent(SystemClock.elapsedRealtime());
 private final Network wifi;
 private volatile LocalPad.Identity identity;
 private volatile boolean closed;
 private final PhoneSetup ui;

 PhoneGrant(PhoneSetup ui,TabletAddress address,Network wifi){
  this.ui=ui;this.address=address;this.wifi=wifi;
 }
 static Network network(Main a,TabletAddress address){
  try{
   ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
   Network active=cm.getActiveNetwork();
   if(active==null)return null;
   NetworkCapabilities caps=cm.getNetworkCapabilities(active);
   if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||
      !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))return null;
   LinkProperties links=cm.getLinkProperties(active);
   if(links!=null)for(LinkAddress local:links.getLinkAddresses())
    if(address.onLink(local.getAddress().getHostAddress(),local.getPrefixLength()))return active;
  }catch(RuntimeException ignored){}
  return null;
 }
 boolean sameNetwork(){return wifi.equals(network(ui.a,address));}

 // Serialized with generation so a delayed cleanup can never delete a newer key.
 private static void deleteKey()throws Exception{
  KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
  if(store.containsAlias(ALIAS))store.deleteEntry(ALIAS);
 }
 static synchronized void discardOrphan(){
  if(holder==null)try{deleteKey();}catch(Exception ignored){}
 }
 private void create()throws Exception{
  synchronized(PhoneGrant.class){
   if(closed)return;
   deleteKey();
   holder=this;
   identity=new LocalPad.Identity(ALIAS,NAME);
  }
 }
 // A disconnect can destroy the provider's key handle. Reopen the same
 // Keystore entry for a separately confirmed attempt, never an old pairing.
 private boolean reconnect()throws Exception{
  synchronized(PhoneGrant.class){
   if(closed||holder!=this)return false;
   identity=new LocalPad.Identity(ALIAS,NAME);
  }
  return !closed&&sameNetwork()&&identity.connect(address.host,address.port);
 }
 void close(){
  if(closed)return;
  closed=true;consent.close();
  new Thread(()->{
   synchronized(PhoneGrant.class){
    if(holder==this){
     holder=null;
     try{deleteKey();}catch(Exception ignored){}
    }
   }
   if(identity!=null)LocalPad.disconnect(identity);
  },"Glide phone cleanup").start();
 }

 /** Each task performs exactly one step. Pairing never grants anything. */
 final class Task extends Thread {
  private final int port;
  private String secret;
  private final CountDownLatch checked=new CountDownLatch(1);
  private volatile boolean proceed;
  Task(int port,String code){super("Glide phone setup");this.port=port;secret=code;}
  boolean pairing(){return port!=0;}
  void cancel(){interrupt();checked.countDown();}
  private boolean authorizeStep()throws InterruptedException{
   if(closed)return false;
   ui.a.timer.post(()->{
    try{proceed=!closed&&ui.allowed(this);}finally{checked.countDown();}
   });
   return checked.await(RecoveryPermission.TIMEOUT_MS,TimeUnit.MILLISECONDS)&&proceed&&!closed;
  }
  @Override public void run(){
   Result state=pairing()?Result.FAILED:Result.DISCONNECTED;
   try{
    if(pairing()){
     create();
     if(!authorizeStep())state=Result.CANCELLED;
     else if(identity.pair(address.host,port,secret))state=Result.PAIRED;
    }else if(reconnect()){
     if(!authorizeStep())state=Result.CANCELLED;
     else{
      // Do not interpret empty output or a closed stream as a successful grant.
      state=Result.UNKNOWN;
      try(AdbStream stream=identity.openStream(COMMAND)){
       state=readReply(stream);
      }
     }
    }
   }catch(Exception|LinkageError ignored){
    // Never persist pairing credentials, addresses, ADB output or exception messages.
   }finally{
    secret=null;
    if(identity!=null)LocalPad.disconnect(identity);
    Result result=state;
    if(!closed)ui.a.timer.post(()->ui.finished(this,result));
   }
  }
  private Result readReply(AdbStream stream)throws Exception{
   byte[] data=new byte[4096];
   int count=0;
   long deadline=SystemClock.elapsedRealtime()+4000;
   while(!closed&&!stream.isClosed()&&count<data.length&&SystemClock.elapsedRealtime()<deadline){
    if(stream.available()==0){sleep(40);continue;}
    int n=stream.read(data,count,data.length-count);
    if(n<=0)break;
    count+=n;
    if(RecoveryPermission.restricted(new String(data,0,count,StandardCharsets.UTF_8)))return Result.RESTRICTED;
   }
   return count==0?Result.SENT:Result.UNKNOWN;
  }
 }
}
