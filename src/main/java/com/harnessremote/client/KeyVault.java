package com.harnessremote.client;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import com.jcraft.jsch.*;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class KeyVault {
 private final String ALIAS;
 private final SharedPreferences prefs;
 KeyVault(Context c){this(c,"manual");}
 KeyVault(Context c,String id){if(!id.matches("[a-z0-9]{1,32}"))throw new IllegalArgumentException();ALIAS="harness.remote.device.aes."+id;prefs=c.getSharedPreferences("device_key_"+id,Context.MODE_PRIVATE);}
 synchronized String getOrCreatePublic()throws Exception{
  String pub=prefs.getString("public","");
  if(!pub.isEmpty()){
   byte[] secret=readPrivate();Arrays.fill(secret,(byte)0);return pub;
  }
  if(prefs.contains("cipher"))throw new IllegalStateException("Key record incomplete");
  KeyPair p=KeyPair.genKeyPair(new JSch(),KeyPair.RSA,3072);
  ByteArrayOutputStream privateOut=new ByteArrayOutputStream(),publicOut=new ByteArrayOutputStream();
  try{
   p.writePrivateKey(privateOut);p.writePublicKey(publicOut,"harness-remote");
   byte[] secret=privateOut.toByteArray();
   try{
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE,getKey(true));
    byte[] enc=cipher.doFinal(secret);
    String publicKey=new String(publicOut.toByteArray(),StandardCharsets.US_ASCII).trim();
    if(!prefs.edit().putString("public",publicKey).putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)).putString("cipher",Base64.encodeToString(enc,Base64.NO_WRAP)).commit())throw new IllegalStateException("保存密钥失败");
    return publicKey;
   }finally{Arrays.fill(secret,(byte)0);}
  }finally{p.dispose();}
 }
 synchronized byte[] readPrivate()throws Exception{
  String enc=prefs.getString("cipher",null),iv=prefs.getString("iv",null);
  if(enc==null||iv==null)throw new IllegalStateException("设备密钥不存在");
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(Cipher.DECRYPT_MODE,getKey(false),new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
  return cipher.doFinal(Base64.decode(enc,Base64.NO_WRAP));
 }
 private SecretKey getKey(boolean create)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  SecretKey existing=(SecretKey)ks.getKey(ALIAS,null);
  if(existing!=null)return existing;
  if(!create)throw new IllegalStateException("无法访问原设备密钥");
  KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).setRandomizedEncryptionRequired(true).build());
  return kg.generateKey();
 }
}
