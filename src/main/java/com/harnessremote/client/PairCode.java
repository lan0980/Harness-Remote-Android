package com.harnessremote.client;
import java.util.*;import java.nio.charset.StandardCharsets;
final class PairCode {
 final ConnectionConfig config;final String type,id;final byte[] key;
 private PairCode(ConnectionConfig c,String t,String id,byte[] k){config=c;type=t;this.id=id;key=k;}
 static PairCode parse(String raw,long now){
  if(raw==null||raw.length()>13000||!raw.trim().startsWith("HR1."))throw new IllegalArgumentException("配对码格式无效");
  try{
   String[] a=new String(Base64.getUrlDecoder().decode(raw.trim().substring(4)),StandardCharsets.UTF_8).split("\n",-1);
   if(a.length!=9||!"ECDSA".equals(a[3])&&!"RSA".equals(a[3])||!a[6].matches("[a-f0-9]{32}")||"root".equals(a[2]))throw new IllegalArgumentException();
   long expires=Long.parseLong(a[7]);if(expires<=now||expires>now+360)throw new IllegalArgumentException();
   ConnectionConfig c=new ConnectionConfig(a[0],a[2],a[1],a[5],a[4]);if("root".equals(c.user))throw new IllegalArgumentException();
   byte[] k=Base64.getUrlDecoder().decode(a[8]);String prefix="-----BEGIN RSA PRIVATE KEY-----";
   String pem=new String(k,StandardCharsets.US_ASCII);if(k.length>6000||!pem.startsWith(prefix)||!pem.trim().endsWith("-----END RSA PRIVATE KEY-----"))throw new IllegalArgumentException();
   return new PairCode(c,a[3],a[6],k);
  }catch(RuntimeException e){throw new IllegalArgumentException("配对码无效或已过期，请从服务器重新生成");}
 }
 void erase(){Arrays.fill(key,(byte)0);}
}
