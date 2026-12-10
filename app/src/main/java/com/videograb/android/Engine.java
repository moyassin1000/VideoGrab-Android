package com.videograb.android;
import android.content.Context;
import com.yausername.youtubedl_android.YoutubeDL;\nimport com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
final class Engine {
 private static boolean ready,ffmpeg,checked; private static volatile boolean impersonationAvailable=false; static final String VERSION="2026.12.06"; private static final String SHA256="72dc239eb5d7706361f166198753981d5353ef2d44672d0a5034a57ce595b26d";
 static synchronized void prepare(Context c,boolean merge)throws Exception{if(!ready){YoutubeDL.INSTANCE.init(c.getApplicationContext());ready=true;}if(merge&&!ffmpeg){FFmpeg.INSTANCE.init(c.getApplicationContext());installCppRuntime(c);ffmpeg=true;}}
 static java.io.File ffmpegLibDir(Context c){return new java.io.File(c.getNoBackupFilesDir(),"youtubedl-android/packages/ffmpeg/usr/lib");}
 private static void installCppRuntime(Context c)throws java.io.IOException{
  java.io.File source=new java.io.File(c.getApplicationInfo().nativeLibraryDir,"libc++_shared.so"),target=new java.io.File(ffmpegLibDir(c),"libc++_shared.so");
  if(!source.isFile()){if(target.isFile())return;throw new java.io.IOException("FFmpeg C++ runtime missing from APK");}
  if(target.isFile()&&target.length()==source.length())return;
  java.io.File tmp=new java.io.File(target.getParentFile(),"libc++_shared.so.tmp");
  try(java.io.InputStream in=new java.io.FileInputStream(source);java.io.OutputStream out=new java.io.FileOutputStream(tmp)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
  if(!tmp.renameTo(target)){tmp.delete();throw new java.io.IOException("Could not install FFmpeg C++ runtime");}
 }
 // Install only the verified, APK-bundled release; never fetch executable updates at runtime.
 static synchronized void prepareForUse(Context c,boolean merge)throws Exception{
  prepare(c,merge);
  if(checked)return;
  java.io.File target=new java.io.File(c.getNoBackupFilesDir(),"youtubedl-android/yt-dlp/yt-dlp");
  if(!target.isFile()||!SHA256.equals(digest(target))){
   java.io.File tmp=new java.io.File(target.getParentFile(),"yt-dlp.verified.tmp");
   try{
    try(java.io.InputStream in=c.getAssets().open("engine/yt-dlp");java.io.OutputStream out=new java.io.FileOutputStream(tmp)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
    if(!SHA256.equals(digest(tmp)))throw new java.io.IOException("Bundled engine checksum mismatch");
    android.system.Os.rename(tmp.getAbsolutePath(),target.getAbsolutePath());
   }finally{tmp.delete();}
  }
  com.yausername.youtubedl_android.YoutubeDLRequest check=new com.yausername.youtubedl_android.YoutubeDLRequest(java.util.Collections.<String>emptyList());
  check.addOption("--version");
  String actual=YoutubeDL.INSTANCE.execute(check).getOut().trim();
  if(!VERSION.equals(actual))throw new java.io.IOException("Engine version mismatch: "+actual);
  try{if(ImpersonationInstaller.install(c)){YoutubeDLRequest targets=new YoutubeDLRequest(java.util.Collections.<String>emptyList());targets.addOption("--list-impersonate-targets");String report=YoutubeDL.INSTANCE.execute(targets).getOut();for(String line:report.split("\\r?\\n")){String lower=line.toLowerCase(java.util.Locale.ROOT);if(lower.contains("chrome")&&lower.contains("curl_cffi")&&!lower.contains("unavailable")){impersonationAvailable=true;break;}}}}catch(Throwable ex){android.util.Log.w("VideoGrabEngine","Browser impersonation unavailable",ex);}
  android.util.Log.i("VideoGrabEngine","Facebook browser impersonation: "+impersonationAvailable);
  checked=true;
 }
 static boolean isImpersonationAvailable(){return impersonationAvailable;}
 static boolean addFacebookImpersonation(YoutubeDLRequest request,String url){if(!FacebookRequestPolicy.shouldImpersonate(url,impersonationAvailable))return false;request.addOption("--impersonate","chrome");return true;}
 static String currentVersion(){return checked?VERSION:"not verified";}
 private static String digest(java.io.File file)throws Exception{
  java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");
  try(java.io.InputStream in=new java.io.FileInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
  StringBuilder s=new StringBuilder();for(byte b:d.digest())s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();
 }
 private static final java.util.concurrent.ExecutorService stopper=java.util.concurrent.Executors.newSingleThreadExecutor();
 static void stopAsync(String id){if(id!=null)stopper.execute(()->stop(id));}
 static void stop(String id){try{YoutubeDL.INSTANCE.destroyProcessById(id);}catch(Throwable ignored){}}
}