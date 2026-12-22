package com.harnessremote.client;
import java.io.*;import java.nio.charset.StandardCharsets;
public class FullscreenFileTest{
 static int n;
 static void good(String txt,String exp)throws Exception{n++;String result=PairFile.read(new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8)));if(!result.equals(exp))throw new AssertionError(result);}
 static void bad(String txt){n++;try{PairFile.read(new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8)));throw new AssertionError("invalid accepted");}catch(IOException expected){}}
 public static void main(String[]a)throws Exception{
  good("HR1.abc_DEF-123\n","HR1.abc_DEF-123");good("\ufeffHR1.abc\r\n","HR1.abc");
  bad("Pair ID: 123");bad("HR1.abc\nother");bad("HR1.abc/");bad("HR1.abc\0");
  StringBuilder big=new StringBuilder("HR1.");for(int i=0;i<14000;i++)big.append("a");bad(big.toString());
  System.out.println("PASS "+n+" pairing TXT import checks");
 }
}
