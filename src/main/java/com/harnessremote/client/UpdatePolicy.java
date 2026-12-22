package com.harnessremote.client;

final class UpdatePolicy {
 static final String PACKAGE="com.harnessremote.fullscreen";
 static final String CERT="b85343431515fee9f518ac685a1cc5602e5292500b176771f89d9d9d115911d9";
 static final String MANIFEST="https://raw.githubusercontent.com/lan0980/Harness-Remote-Android/main/releases/latest.json";
 static final String RELEASE_BASE="https://github.com/lan0980/Harness-Remote-Android/releases/tag/";
 static final long CHECK_INTERVAL=6L*60*60*1000, PROMPT_INTERVAL=24L*60*60*1000;
 static final class Info {
  final String name,tag,sha;final int code;
  Info(String name,int code,String tag,String sha){this.name=name;this.code=code;this.tag=tag;this.sha=sha;}
  boolean newerThan(long installed){return code>installed;}
  String releaseUrl(){return RELEASE_BASE+tag;}
 }
 static Info parse(String name,int code,String tag,String pkg,String cert,String sha){
  if(name==null||!name.matches("[0-9]{1,4}\\.[0-9]{1,4}\\.[0-9]{1,4}")||code<1||!PKG.equals(pkg)||!CERT.equals(cert)||! ("v"+name).equals(tag)||sha==null||!sha.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Untrusted update metadata");
  return new Info(name,code,tag,sha);
 }
 private static final String PKG=PACKAGE;
 static boolean shouldCheck(long now,long previous,boolean manual){return manual||previous<=0||now<previous||now-previous>=CHECK_INTERVAL;}
 static boolean shouldPrompt(int version,int previous,long now,long last,boolean manual){return manual||version!=previous||last<=0||now<last||now-last>=PROMPT_INTERVAL;}
}
