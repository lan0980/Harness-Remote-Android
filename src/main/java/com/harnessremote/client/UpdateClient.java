package com.harnessremote.client;
import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import org.json.JSONObject;
/** Read a small, fixed HTTPS release manifest. Never trusts a download URL supplied by the JSON. */
final class UpdateClient {
 static UpdatePolicy.Info check()throws Exception{
  HttpURLConnection conn=(HttpURLConnection)new URL(UpdatePolicy.MANIFEST).openConnection();
  conn.setConnectTimeout(6500);conn.setReadTimeout(6500);conn.setInstanceFollowRedirects(false);
  conn.setRequestProperty("Accept","application/json");conn.setRequestProperty("User-Agent","Harness-Remote-Android");
  try{
   if(conn.getResponseCode()!=200)throw new IOException("Update metadata unavailable");
   try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[2048];int n;while((n=in.read(b))!=-1){if(n==0)continue;if(out.size()+n>16384)throw new IOException("Update metadata too large");out.write(b,0,n);}
    JSONObject j=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
    return UpdatePolicy.parse(j.getString("versionName"),j.getInt("versionCode"),j.getString("tag"),j.getString("packageName"),j.getString("certificateSha256"),j.getString("sha256"));
   }
  }finally{conn.disconnect();}
 }
}
