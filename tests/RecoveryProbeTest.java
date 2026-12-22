package com.harnessremote.client;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
public final class RecoveryProbeTest {
 static int n=0;
 static void check(boolean b){if(!b)throw new AssertionError("case "+(n+1));n++;}
 public static void main(String[] args)throws Exception{
  AtomicInteger calls=new AtomicInteger();HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",e->{calls.incrementAndGet();String c=e.getRequestHeaders().getFirst("Cookie");int code="sid=new".equals(c)?200:"sid=redirect".equals(c)?302:"sid=unavailable".equals(c)?503:"sid=forbidden".equals(c)?403:401;if(code==302)e.getResponseHeaders().add("Location","/trap");e.sendResponseHeaders(code,-1);e.close();});
  server.createContext("/trap",e->{calls.addAndGet(100);e.sendResponseHeaders(200,-1);e.close();});server.start();int port=server.getAddress().getPort();
  try{
   check(RecoveryProbe.check(port,"sid=old")==401);check(RecoveryProbe.shouldRetry(401));check(RecoveryProbe.check(port,"sid=new")==200);check(RecoveryProbe.healthy(200));check(!RecoveryProbe.shouldRetry(200));
   check(RecoveryProbe.check(port,"sid=redirect")==302);check(calls.get()==3);check(!RecoveryProbe.healthy(302));
   check(RecoveryProbe.check(port,"sid=unavailable")==503);check(RecoveryProbe.shouldRetry(503));check(RecoveryProbe.check(port,"sid=forbidden")==403);check(!RecoveryProbe.shouldRetry(403));check(!RecoveryProbe.shouldRetry(404));
   check(RecoveryProbe.check(0,"sid=new")==-1);check(RecoveryProbe.shouldRetry(-1));
  }finally{server.stop(0);}
  check(RecoveryProbe.check(port,"sid=new")==-1);System.out.println("PASS "+n+" recovery probe checks");
 }
}
