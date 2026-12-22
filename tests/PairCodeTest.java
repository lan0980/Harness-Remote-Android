package com.harnessremote.client;
import java.util.Base64;import java.nio.charset.StandardCharsets;
public class PairCodeTest {
 static int n;static void check(boolean x){n++;if(!x)throw new AssertionError();}
 static void bad(String data){n++;try{PairCode.parse(data,1000);}catch(IllegalArgumentException e){return;}throw new AssertionError("bad pairing code accepted");}
 static String wrap(String s){return "HR1."+Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
 public static void main(String[]args){
  String key=Base64.getUrlEncoder().withoutPadding().encodeToString("-----BEGIN RSA PRIVATE KEY-----\nfake\n-----END RSA PRIVATE KEY-----\n".getBytes(StandardCharsets.UTF_8));
  String data="example.org\n22\nuser\nRSA\nSHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA\n3080\n0123456789abcdef0123456789abcdef\n1300\n"+key;
  PairCode p=PairCode.parse(wrap(data),1000);check(p.config.remotePort==3080);check(p.id.length()==32);p.erase();check(p.key[0]==0);
  bad(wrap(data.replace("\nuser\n","\nroot\n")));bad(wrap(data.replace("\n1300\n","\n1000\n")));bad(wrap(data.replace("\n1300\n","\n2000\n")));bad(wrap(data.replace("\nRSA\n","\nX\n")));bad(wrap(data.replace("example.org","https://example.org")));bad("HR1.invalid!!");bad(wrap(data.replace(key,"abc")));System.out.println("PASS "+n+" pair code validation checks");
 }
}
