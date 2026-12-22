package com.harnessremote.client;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class ConnectionConfig {
 public final String host,user,pin;
 public final int sshPort,remotePort;
 public ConnectionConfig(String host,String user,String sshPort,String remotePort,String pin){
   this.host=host.trim(); this.user=user.trim(); this.pin=pin.trim();
   if(!this.host.matches("[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?")||this.host.contains(".."))throw new IllegalArgumentException("请输入域名或 IPv4 地址，不含协议或端口");
   if(!this.user.matches("[A-Za-z0-9_.-]{1,64}"))throw new IllegalArgumentException("SSH 用户名无效");
   this.sshPort=port(sshPort);this.remotePort=port(remotePort);
   if(!this.pin.matches("SHA256:[A-Za-z0-9+/]{43}"))throw new IllegalArgumentException("请输入可信渠道核对的 SHA256 指纹");
   try{if(Base64.getDecoder().decode(this.pin.substring(7)).length!=32)throw new IllegalArgumentException("指纹不完整");}catch(IllegalArgumentException e){throw new IllegalArgumentException("指纹格式不正确");}
 }
 static int port(String s){try{int p=Integer.parseInt(s.trim());if(p<1||p>65535)throw new Exception();return p;}catch(Exception e){throw new IllegalArgumentException("端口必须在 1–65535");}}
 public static String localUrl(int port,String token){String root="http://127.0.0.1:"+port+"/";if(token==null||token.isEmpty())return root;try{return root+"?token="+URLEncoder.encode(token,"UTF-8");}catch(Exception impossible){throw new IllegalStateException(impossible);}}
 public static boolean allowedUrl(String url,int port){try{URI u=new URI(url);return "http".equals(u.getScheme())&&"127.0.0.1".equals(u.getHost())&&u.getPort()==port&&u.getUserInfo()==null;}catch(Exception e){return false;}}
 public static long delayMs(int attempt){return Math.min(30000L,1000L<<Math.min(5,Math.max(0,attempt)));}
}
