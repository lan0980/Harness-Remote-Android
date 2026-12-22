package com.harnessremote.client;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;

/** Read only the current loopback root; never follow redirects or send a launch token. */
final class RecoveryProbe {
 static final long INTERVAL_MS=12000L;
 static int check(int port,String cookie){
  if(port<1||port>65535)return -1;
  HttpURLConnection c=null;
  try{
   c=(HttpURLConnection)new URL("http://127.0.0.1:"+port+"/").openConnection(Proxy.NO_PROXY);
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(3500);c.setUseCaches(false);c.setRequestMethod("GET");
   c.setRequestProperty("Cache-Control","no-cache");c.setRequestProperty("Connection","close");
   if(cookie!=null&&!cookie.isEmpty())c.setRequestProperty("Cookie",cookie);
   return c.getResponseCode();
  }catch(Exception e){return -1;}finally{if(c!=null)c.disconnect();}
 }
 static boolean healthy(int code){return code>=200&&code<300;}
 static boolean shouldRetry(int code){return code==-1||code==401||code>=500&&code<=599;}
}
