package com.harnessremote.client;
import java.net.*;import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;
public class PairIntegration{
 public static void main(String[]a)throws Exception{
  PairCode p=PairCode.parse(new String(Files.readAllBytes(Paths.get(a[0])),StandardCharsets.UTF_8),System.currentTimeMillis()/1000);
  String pub=new String(Files.readAllBytes(Paths.get(a[1]+".pub")),StandardCharsets.US_ASCII);
  byte[] key=Files.readAllBytes(Paths.get(a[1]));
  PairSsh.enroll(p,pub);System.out.println("PASS actual SSH key enrollment");
  try{PairSsh.enroll(p,pub);throw new AssertionError("replay accepted");}catch(Exception expected){System.out.println("PASS SSH enrollment replay rejected");}
  try(PairSsh t=PairSsh.connect(p.config,p.type,key)){
   boolean real=a.length>2;
   if(!t.token.equals(real?new String(Files.readAllBytes(Paths.get(a[2])),StandardCharsets.UTF_8).trim():"synthetic-token"))throw new AssertionError("wrong token");
   if(real)CookieHandler.setDefault(new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER));
   HttpURLConnection h=(HttpURLConnection)new URL(ConnectionConfig.localUrl(t.localPort(),real?t.token:"")).openConnection();h.setReadTimeout(10000);
   String response=new String(h.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
   if(real){if(h.getResponseCode()!=200||!response.toLowerCase().contains("<html"))throw new AssertionError("DSH login failed");HttpURLConnection again=(HttpURLConnection)new URL(ConnectionConfig.localUrl(t.localPort(),"")).openConnection();again.setReadTimeout(10000);if(again.getResponseCode()!=200)throw new AssertionError("cookie rejected");System.out.println("PASS real DSH token exchange and cookie reuse through restricted proxy");}
   else if(!response.equals("paired-fixed-proxy"))throw new AssertionError("wrong response");
   System.out.println("PASS restricted SSH exec > actual fixed loopback HTTP proxy and token");
   try{PairSsh.command(t.session,"uname -a","");throw new AssertionError("shell allowed");}catch(Exception expected){System.out.println("PASS arbitrary command denied");}
   try{int l=t.session.setPortForwardingL("127.0.0.1",0,"127.0.0.1",9);try{Socket ss=new Socket("127.0.0.1",l);ss.setSoTimeout(3000);if(ss.getInputStream().read()!=-1)throw new AssertionError("direct forwarding accepted");ss.close();}finally{t.session.delPortForwardingL("127.0.0.1",l);}System.out.println("PASS generic forwarding denied");}catch(com.jcraft.jsch.JSchException|IOException expected){System.out.println("PASS generic forwarding denied");}
  }finally{p.erase();}
 }
}

class PairRevokedTest {
 public static void main(String[]a)throws Exception{
  PairCode p=PairCode.parse(new String(Files.readAllBytes(Paths.get(a[0])),StandardCharsets.UTF_8),System.currentTimeMillis()/1000);
  try{PairSsh t=PairSsh.connect(p.config,p.type,Files.readAllBytes(Paths.get(a[1])));t.close();throw new AssertionError("revoked key accepted");}catch(com.jcraft.jsch.JSchException | java.io.IOException expected){System.out.println("PASS revoked device login rejected");}finally{p.erase();}
 }
}

class PairRecoveryTest {
 public static void main(String[]a)throws Exception{
  PairCode p=PairCode.parse(new String(Files.readAllBytes(Paths.get(a[0])),StandardCharsets.UTF_8),System.currentTimeMillis()/1000);
  byte[] key=Files.readAllBytes(Paths.get(a[1]));
  try(PairSsh t=PairSsh.connect(p.config,p.type,key)){
   if(!"synthetic-token-rotated".equals(t.token))throw new AssertionError("new token not fetched with original device key");
   if(RecoveryProbe.check(t.localPort(),"sid=old")!=401)throw new AssertionError("old cookie accepted");
   if(RecoveryProbe.check(t.localPort(),"sid=new")!=200)throw new AssertionError("new cookie failed");
   System.out.println("PASS same paired device fetches rotated token; stale cookie 401, new cookie 200 through actual restricted SSH proxy");
  }finally{p.erase();java.util.Arrays.fill(key,(byte)0);}
 }
}
