package studio.glide.touch;

import android.security.keystore.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import javax.net.ssl.*;
import java.util.Locale;

/** The pad is the TLS server even though it initiates the TCP connection.
 * The receiving user must verify its certificate fingerprint out of band.
 * No control frame is processed until the resulting pinned handshake succeeds. */
final class Pairing {
 static final String ALIAS="GlideDirect-v1";
 static final int HELLO=0x474c4403;
 static String code(byte[] der)throws Exception{
  byte[] hash=MessageDigest.getInstance("SHA-256").digest(der);
  StringBuilder s=new StringBuilder();
  for(int i=0;i<6;i++){if(i==2||i==4)s.append(' ');s.append(String.format(Locale.US,"%02X",hash[i]&255));}
  return s.toString();
 }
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
  DataInputStream input=new DataInputStream(tcp.getInputStream());
  DataOutputStream output=new DataOutputStream(tcp.getOutputStream());
  SSLContext ctx=SSLContext.getInstance("TLS");
  if(!d.receiver){
   KeyStore ks=identity();
   X509Certificate cert=(X509Certificate)ks.getCertificate(ALIAS);
   byte[] raw=cert.getEncoded();
   KeyManagerFactory factory=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
   factory.init(ks,null);
   ctx.init(factory.getKeyManagers(),null,null);
   d.displayCode(code(raw));
   output.writeInt(HELLO);output.writeShort(raw.length);output.write(raw);output.flush();
   tcp.setSoTimeout(65000);
   if(input.readInt()!=HELLO)throw new IOException("pairing rejected");
  }else{
   if(input.readInt()!=HELLO)throw new IOException("wrong peer");
   int size=input.readUnsignedShort();if(size<128||size>4096)throw new IOException("bad certificate");
   byte[] raw=new byte[size];input.readFully(raw);
   X509Certificate cert=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(raw));
   cert.checkValidity();cert.verify(cert.getPublicKey());
   if(!d.approve(code(cert.getEncoded())))throw new IOException("not confirmed");
   KeyStore pins=KeyStore.getInstance(KeyStore.getDefaultType());pins.load(null);pins.setCertificateEntry("pad",cert);
   TrustManagerFactory factory=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());factory.init(pins);
   ctx.init(null,factory.getTrustManagers(),null);
   output.writeInt(HELLO);output.flush();
  }
  tcp.setSoTimeout(10000);
  SSLSocket tls=(SSLSocket)ctx.getSocketFactory().createSocket(tcp,tcp.getInetAddress().getHostAddress(),tcp.getPort(),true);
  tls.setUseClientMode(d.receiver);tls.startHandshake();tls.setSoTimeout(6500);return tls;
 }
}
