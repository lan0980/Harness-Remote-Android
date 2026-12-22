package com.harnessremote.client;
public class CoreTest {
  static int n=0;
  static void check(boolean b,String s){n++;if(!b)throw new AssertionError(s);}
  static void reject(Runnable r){n++;try{r.run();}catch(IllegalArgumentException e){return;}throw new AssertionError("expected rejection");}
  public static void main(String[] a){
    ConnectionConfig c=new ConnectionConfig("example.org","alice","22","3080","SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
    check(c.sshPort==22&&c.remotePort==3080,"ports");
    reject(()->new ConnectionConfig("https://example.org","alice","22","3080",c.pin));
    reject(()->new ConnectionConfig("example.org","alice","0","3080",c.pin));
    reject(()->new ConnectionConfig("example.org","alice","22","65536",c.pin));
    reject(()->new ConnectionConfig("example.org","alice","22","3080","SHA256:fake"));
    reject(()->new ConnectionConfig("example.org","alice\nroot","22","3080",c.pin));
    check(ConnectionConfig.localUrl(43080,"a+b&c").equals("http://127.0.0.1:43080/?token=a%2Bb%26c"),"encoded token");
    check(ConnectionConfig.allowedUrl("http://127.0.0.1:43080/api",43080),"local");
    check(!ConnectionConfig.allowedUrl("http://127.0.0.1:43081/api",43080),"another port");
    check(!ConnectionConfig.allowedUrl("http://127.0.0.1:43080@evil.example/",43080),"userinfo bypass");
    check(!ConnectionConfig.allowedUrl("file:///etc/passwd",43080),"file URL");
    check(!ConnectionConfig.allowedUrl("https://evil.example/",43080),"external URL");
    check(ConnectionConfig.delayMs(0)==1000&&ConnectionConfig.delayMs(9)==30000,"bounded delay");
    System.out.println("PASS "+n+" checks");
  }
}
