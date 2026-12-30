package studio.glide.touch;

import android.os.Build;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.view.InputDevice;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.security.auth.x500.X500Principal;

/** The receiver's address and HID service are fixed locally. Never pass a command,
 * address, path or raw HID report across the Wi-Fi Direct connection. */
final class LocalPad extends Thread {
 private static final String LOCAL="127.0.0.1";
 private static final int RESET=-1;
 static final class Identity extends AbsAdbConnectionManager {
  private static final String LOCAL_ALIAS="GlideLocalPad-v1";
  private final String deviceName;
  final PrivateKey key;
  final Certificate cert;
  Identity()throws Exception{this(LOCAL_ALIAS,"Glide@localhost");}
  // The optional phone wizard supplies a fresh, separate Android Keystore alias.
  Identity(String alias,String name)throws Exception{
   deviceName=name;
   KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
   if(!store.containsAlias(alias)){
    KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
    generator.initialize(new KeyGenParameterSpec.Builder(alias,
      KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY|KeyProperties.PURPOSE_DECRYPT)
     .setCertificateSubject(new X500Principal(alias.equals(LOCAL_ALIAS)?"CN=Glide Local Pad":"CN=Glide Phone Setup"))
     .setKeySize(2048)
     .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,
       KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
     .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
     .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PSS,
       KeyProperties.SIGNATURE_PADDING_RSA_PKCS1).build());
    generator.generateKeyPair();
   }
   key=(PrivateKey)store.getKey(alias,null);
   cert=store.getCertificate(alias);
   setApi(Build.VERSION.SDK_INT);
   setThrowOnUnauthorised(true);
   setTimeout(5,TimeUnit.SECONDS);
  }
  protected String getDeviceName(){return deviceName;}
  boolean connectLocal(int port)throws Exception{
   return port>=1024&&port<=65535&&connect(LOCAL,port);
  }
  protected PrivateKey getPrivateKey(){return key;}
  protected Certificate getCertificate(){return cert;}
 }
 // Match both the input window and focused activity. A dialog above the
 // desktop or a different foreground task must not receive remote gestures.
 // Fixed, local-only command. Only one bit leaves the shell, never window titles.
 static final String FOCUS_QUERY="exec:/system/bin/dumpsys -t 1 window displays 2>/dev/null | "+
  "/system/bin/awk '"+
  "/^[ ]*mCurrentFocus=/{n++; w=($1 ~ /^mCurrentFocus=Window[{]/ && $3 ~ /^com[.]oplus[.]remotecontrol\\/com[.]oplus[.]remotecontrol[.][A-Za-z0-9_.]*[.]RemoteControlDesktopActivity[}]$/)} "+
  "/^[ ]*mFocusedApp=/{m++; a=($1 ~ /^mFocusedApp=ActivityRecord[{]/ && $3 ~ /^com[.]oplus[.]remotecontrol\\/(com[.]oplus[.]remotecontrol)?[.][A-Za-z0-9_.]*[.]RemoteControlDesktopActivity$/)} "+
  "END{printf \"%d\", (n==1 && m==1 && w && a)}'";
 private final ExecutorService checks=Executors.newSingleThreadExecutor(r->new Thread(r,"Glide desktop focus"));
 void checkFocus(long ticket){
  checks.execute(()->{
   boolean matched=false;
   try(AdbStream probe=client.openStream(FOCUS_QUERY)){
    byte[] answer=new byte[1];
    matched=probe.read(answer,0,1)==1&&answer[0]=='1';
   }catch(Exception ignored){matched=false;}
   boolean result=matched;
   if(!stopped)owner.post(this,()->owner.checked(ticket,result));
  });
 }
 final WifiMac owner;
 private String code;
 final int pairingPort,connectionPort;
 private final ArrayBlockingQueue<Integer> reports=new ArrayBlockingQueue<>(96);
 private volatile boolean stopped;
 private volatile int epoch;
 private volatile Identity client;
 LocalPad(WifiMac owner,int pair,String code,int port){
  super("Glide local touchpad");
  this.owner=owner;pairingPort=pair;this.code=code;connectionPort=port;
 }
 void input(int frame){
  if(!stopped&&Frames.validMac(frame)&&!reports.offer(frame))resetInput();
 }
 void resetInput(){epoch++;reports.clear();reports.offer(RESET);}
 void finish(){
  stopped=true;checks.shutdownNow();resetInput();interrupt();
  // Disconnect off the UI thread, including when a write is waiting for ADB.
  Identity current=client;
  if(current!=null)new Thread(()->disconnect(current),"Glide release").start();
 }
 static void disconnect(Identity adb){
  try{adb.disconnect();}catch(Exception ignored){}
 }
 static boolean present(){
  for(int id:InputDevice.getDeviceIds()){
   InputDevice device=InputDevice.getDevice(id);
   if(device!=null&&MacHid.matches(device.getVendorId(),device.getProductId(),device.getName(),
     device.supportsSource(InputDevice.SOURCE_TOUCHPAD),device.supportsSource(InputDevice.SOURCE_MOUSE)))return true;
  }
  return false;
 }
 static void write(AdbStream stream,String report)throws IOException{
  byte[] bytes=report.getBytes(StandardCharsets.US_ASCII);
  stream.write(bytes,0,bytes.length);stream.flush();
 }
 public void run(){
  String step="无法创建本机配对身份";
  try{
   Identity adb=new Identity();client=adb;
   if(stopped)return;
   if(pairingPort!=0){
    step="配对失败，请保持系统配对码窗口打开并核对端口";
    boolean paired=adb.pair(LOCAL,pairingPort,code);
    code=null;
    if(stopped||!paired)return;
    owner.post(this,()->owner.paired(this));
    return;
   }
   step="本机连接失败，请检查无线调试的连接端口或重新配对";
   if(!adb.connectLocal(connectionPort)||stopped)return;
   step="系统未识别触控板，请检查本机是否支持 hid";
   try(AdbStream stream=adb.openStream("exec:/system/bin/hid -")){
    if(stopped||present())return;
    write(stream,MacHid.register());
    long end=SystemClock.elapsedRealtime()+4500;
    while(!stopped&&!stream.isClosed()&&!present()&&SystemClock.elapsedRealtime()<end)sleep(80);
    if(stopped||stream.isClosed()||!present())return;
    owner.post(this,()->owner.started());
    step="触控板已断开，请检查本机无线调试";
    long check=SystemClock.elapsedRealtime()+1000;
    while(!stopped&&!stream.isClosed()&&adb.isConnected()){
     int token=epoch;
     Integer f=reports.poll(350,TimeUnit.MILLISECONDS);
     if(stopped)break;
     if(f!=null){
      if(f==RESET||token!=epoch)write(stream,MacHid.RELEASE);
      else{
       write(stream,MacHid.frame(f));
       if((f>>>24)==Frames.MAC_KEY){
        for(int i=0;i<8&&token==epoch&&!stopped;i++)sleep(10);
        write(stream,MacHid.KEY_UP);
       }
      }
     }
     if(SystemClock.elapsedRealtime()>=check){
      check=SystemClock.elapsedRealtime()+1000;
      if(!present())break;
     }
    }
   }
  }catch(Exception|LinkageError e){
   if(!stopped)android.util.Log.w("GlideLocalPad",step+" · "+e.getClass().getSimpleName());
  }finally{
   code=null;
   if(client!=null)disconnect(client);
   String failure=step;
   if(!stopped)owner.post(this,()->owner.failed(failure));
  }
 }
}
