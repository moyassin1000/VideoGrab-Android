package com.videograb.android;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
public final class MediaIdentity {
 private MediaIdentity(){}
 public static String key(String url,String selector){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest((url+"\n"+selector).getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
}