package com.harnessremote.client;
public class UpdatePolicyTest{
 static int n;
 static final String CERT="b85343431515fee9f518ac685a1cc5602e5292500b176771f89d9d9d115911d9";
 static final String HASH="0ae98dfd423c18426a9013f0bc1e269eabd3a5ba126f77b2656ce64606ad9f05";
 static final String PKG="com.harnessremote.fullscreen";
 static void good(boolean v){n++;if(!v)throw new AssertionError("expected true");}
 static void bad(Runnable r){n++;try{r.run();throw new AssertionError("unsafe update accepted");}catch(IllegalArgumentException expected){}}
 public static void main(String[]a){
  UpdatePolicy.Info u=UpdatePolicy.parse("0.5.0",5,"v0.5.0",PKG,CERT,HASH);
  good(u.newerThan(4));good(!u.newerThan(5));good(u.releaseUrl().equals("https://github.com/lan0980/Harness-Remote-Android/releases/tag/v0.5.0"));
  bad(()->UpdatePolicy.parse("0.5.0",5,"https://evil.example",PKG,CERT,HASH));
  bad(()->UpdatePolicy.parse("0.5.0",5,"v0.5.0","com.evil",CERT,HASH));
  bad(()->UpdatePolicy.parse("0.5.0",5,"v0.5.0",PKG,HASH,HASH));
  bad(()->UpdatePolicy.parse("0.5.0",5,"v0.5.0",PKG,CERT,"invalid"));
  bad(()->UpdatePolicy.parse("0.5.0",0,"v0.5.0",PKG,CERT,HASH));
  bad(()->UpdatePolicy.parse("0.5.0",5,"v0.4.0",PKG,CERT,HASH));
  good(UpdatePolicy.shouldCheck(1000,0,false));good(!UpdatePolicy.shouldCheck(1000,999,false));good(UpdatePolicy.shouldCheck(1000,999,true));
  good(UpdatePolicy.shouldPrompt(5,4,1000,999,false));good(!UpdatePolicy.shouldPrompt(5,5,1000,999,false));good(UpdatePolicy.shouldPrompt(5,5,1000,999,true));
  System.out.println("PASS "+n+" update metadata, URL, throttle and prompt checks");
 }
}
