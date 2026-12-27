package studio.glide.touch;

import android.security.keystore.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import javax.net.ssl.*;

/** The pad initiates TCP but acts as the TLS server. Both endpoints prove
 * possession of their keys before pairing decisions or input are exchanged. */
final class Pairing {
 static final String ALIAS="GlideDirect-v1";
 static final int HELLO=0x474c4407;
 static final int VERIFY=1,ONCE=2,REMEMBER=3;
 static KeyStore identity()throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(!ks.containsAlias(ALIAS)){
   KeyPairGenerator k=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
   k.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
     .setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1"))
     .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512).build());
   k.generateKeyPair();
  }
  return ks;
 }
 static SSLSocket start(Socket tcp,Direct d)throws Exception{
  tcp.setTcpNoDelay(true);tcp.setSoTimeout(12000);
  KeyStore ks=identity();
  byte[] local=ks.getCertificate(ALIAS).getEncoded();
  DataOutputStream output=new DataOutputStream(tcp.getOutputStream());
  output.writeInt(HELLO);output.writeShort(local.length);output.write(local);output.flush();
  DataInputStream input=new DataInputStream(tcp.getInputStream());
  if(input.readInt()!=HELLO){
   d.end("请将两端 Glide 更新到相同版本");throw new IOException("incompatible peer");
  }
  int size=input.readUnsignedShort();if(size<128||size>4096)throw new IOException("bad certificate");
  byte[] raw=new byte[size];input.readFully(raw);
  X509Certificate cert=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(raw));
  cert.checkValidity();cert.verify(cert.getPublicKey());
  d.peerId=PadTrust.fingerprint(cert.getEncoded());
  if(d.target!=null&&!d.target.equals(d.peerId)){
   d.end("设备身份与自动连接目标不符，请手动配对");throw new IOException("unexpected device");
  }
  KeyStore pins=KeyStore.getInstance(KeyStore.getDefaultType());
  pins.load(null);pins.setCertificateEntry("peer",cert);
  TrustManagerFactory trust=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
  trust.init(pins);
  KeyManagerFactory keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
  keys.init(ks,null);
  SSLContext ctx=SSLContext.getInstance("TLS");
  ctx.init(keys.getKeyManagers(),trust.getTrustManagers(),null);
  SSLSocket tls=(SSLSocket)ctx.getSocketFactory().createSocket(tcp,tcp.getInetAddress().getHostAddress(),tcp.getPort(),true);
  try{
   tls.setUseClientMode(d.receiver);
   if(!d.receiver)tls.setNeedClientAuth(true);
   tls.startHandshake();
   if(!cert.equals(tls.getSession().getPeerCertificates()[0]))throw new SSLPeerUnverifiedException("Unexpected peer");
   String localId=PadTrust.fingerprint(local);
   String code=d.receiver?PadTrust.pairCode(d.peerId,localId):PadTrust.pairCode(localId,d.peerId);
   confirm(tls,d,code);
   tls.setSoTimeout(6500);return tls;
  }catch(Exception e){Direct.closeSocket(tls);throw e;}
 }
 static void confirm(SSLSocket tls,Direct d,String code)throws Exception{
  DataOutputStream out=new DataOutputStream(tls.getOutputStream());
  DataInputStream in=new DataInputStream(tls.getInputStream());
  if(d.receiver){
   boolean knownAtPad=in.readBoolean();
   if(!d.approve(code,knownAtPad,out))throw new IOException("not confirmed");
   out.writeByte(d.remember||d.returning?REMEMBER:ONCE);out.flush();
  }else{
   out.writeBoolean(d.peersSaved.contains(d.peerId));out.flush();
   int result=in.readUnsignedByte();
   if(result==VERIFY){
    d.displayCode(code);tls.setSoTimeout(95000);result=in.readUnsignedByte();
   }
   if(result!=REMEMBER&&result!=ONCE)throw new IOException("pairing rejected");
   d.remember=result==REMEMBER;
  }
 }
}
