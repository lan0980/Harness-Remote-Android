package com.harnessremote.client;
import java.io.*;import java.nio.ByteBuffer;import java.nio.charset.*;
final class PairFile{
 static String read(InputStream in)throws IOException{
  if(in==null)throw new IOException("无法读取配对文件");
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[2048];
  try{int n;while((n=in.read(b))!=-1){if(n==0)continue;if(out.size()+n>13000)throw new IOException("配对文件过大");out.write(b,0,n);}
   String s=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(out.toByteArray())).toString();
   if(s.startsWith("\ufeff"))s=s.substring(1);for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c<32&&c!=10&&c!=13&&c!=9)throw new IOException("配对文件包含控制字符");}s=s.trim();
   if(!s.matches("HR1\\.[A-Za-z0-9_-]+"))throw new IOException("请选择仅包含配对码的 TXT 文件");return s;
  }catch(CharacterCodingException e){throw new IOException("配对文件不是有效 UTF-8");}finally{java.util.Arrays.fill(b,(byte)0);}
 }
}
