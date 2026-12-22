package com.harnessremote.client;
import com.jcraft.jsch.*;
import java.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;import java.util.*;import java.util.concurrent.*;
final class PairSsh implements AutoCloseable {
 final Session session; final ServerSocket local; final String token;
 private final ExecutorService pool=Executors.newFixedThreadPool(8);
 private final Semaphore permits=new Semaphore(8);private final Set<Socket> sockets=Collections.newSetFromMap(new ConcurrentHashMap<Socket,Boolean>());
 private volatile boolean closed=false;
 static Session open(ConnectionConfig c,String type,byte[] key)throws Exception{
  JSch j=new JSch();
  j.setHostKeyRepository(new HostKeyRepository(){
   public int check(String h,byte[] k){try{String p="SHA256:"+Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(k));return MessageDigest.isEqual(p.getBytes(StandardCharsets.US_ASCII),c.pin.getBytes(StandardCharsets.US_ASCII))?OK:CHANGED;}catch(Exception e){return CHANGED;}}
   public void add(HostKey h,UserInfo u){} public void remove(String h,String t){}public void remove(String h,String t,byte[]k){} public String getKnownHostsRepositoryID(){return "pinned";}public HostKey[]getHostKey(){return new HostKey[0];}public HostKey[]getHostKey(String h,String t){return new HostKey[0];}
  });
  j.addIdentity("device",key,null,null);Session s=j.getSession(c.user,c.host,c.sshPort);
  s.setConfig("StrictHostKeyChecking","yes");s.setConfig("PreferredAuthentications","publickey");s.setConfig("server_host_key","RSA".equals(type)?"rsa-sha2-512,rsa-sha2-256":"ecdsa-sha2-nistp256,ecdsa-sha2-nistp384,ecdsa-sha2-nistp521");s.setConfig("PubkeyAcceptedAlgorithms","rsa-sha2-512,rsa-sha2-256");s.setServerAliveInterval(10000);s.setServerAliveCountMax(2);
  try{s.connect(10000);return s;}catch(Exception e){s.disconnect();throw e;}finally{j.removeAllIdentity();}
 }
 static String command(Session s,String name,String input)throws Exception{
  ChannelExec ch=(ChannelExec)s.openChannel("exec");ch.setCommand(name);ch.setPty(false);
  ch.setInputStream(new ByteArrayInputStream(input.getBytes(StandardCharsets.US_ASCII)));InputStream in=ch.getInputStream();
  try{ch.connect(8000);ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[512];long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
   while(true){while(in.available()>0){int n=in.read(buf,0,Math.min(buf.length,in.available()));if(n<0)break;if(out.size()+n>8192)throw new IOException("response too large");out.write(buf,0,n);}
    if(ch.isClosed()&&in.available()==0)break;if(System.nanoTime()>end)throw new IOException("command timeout");Thread.sleep(20);}
   if(ch.getExitStatus()!=0)throw new IOException("restricted command rejected");return new String(out.toByteArray(),StandardCharsets.US_ASCII).trim();
  }finally{ch.disconnect();}
 }
 static void enroll(PairCode p,String devicePublic)throws Exception{
  Session s=open(p.config,p.type,p.key);try{if(!"OK".equals(command(s,"harness-pair",devicePublic+"\n")))throw new IOException("pairing rejected");}finally{s.disconnect();}
 }
 static PairSsh connect(ConnectionConfig c,String type,byte[] key)throws Exception{
  Session s=open(c,type,key);try{String x=command(s,"harness-token","");String token="";
   if(x.startsWith("TOKEN "))token=new String(Base64.getUrlDecoder().decode(x.substring(6)),StandardCharsets.UTF_8);else if(!x.equals("TOKEN"))throw new IOException("invalid token response");
   return new PairSsh(s,token);
  }catch(Exception e){s.disconnect();throw e;}
 }
 private PairSsh(Session s,String token)throws Exception{
  session=s;this.token=token;local=new ServerSocket();local.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),16);
  Thread t=new Thread(()->{while(!closed){try{Socket socket=local.accept();if(!permits.tryAcquire()){socket.close();continue;}sockets.add(socket);try{pool.execute(()->bridge(socket));}catch(Exception e){sockets.remove(socket);socket.close();permits.release();}}catch(IOException e){break;}}},"harness-loopback");t.setDaemon(true);t.start();
 }
 private void bridge(Socket sock){
  ChannelExec ch=null;try{if(closed||!session.isConnected())return;ch=(ChannelExec)session.openChannel("exec");ch.setPty(false);ch.setCommand("harness-proxy");ch.setInputStream(sock.getInputStream(),true);ch.setOutputStream(sock.getOutputStream(),true);ch.connect(8000);while(!closed&&!ch.isClosed()&&session.isConnected()){Thread.sleep(50);}}catch(Exception ignored){}finally{if(ch!=null)ch.disconnect();try{sock.close();}catch(Exception ignored){}sockets.remove(sock);permits.release();}
 }
 int localPort(){return local.getLocalPort();}
 boolean connected(){return !closed&&session.isConnected()&&!local.isClosed();}
 public void close(){closed=true;try{local.close();}catch(Exception ignored){}for(Socket sock:sockets)try{sock.close();}catch(Exception ignored){}pool.shutdownNow();session.disconnect();}
}
