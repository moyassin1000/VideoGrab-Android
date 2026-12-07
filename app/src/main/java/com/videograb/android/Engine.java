package com.videograb.android;
import android.content.Context;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.ffmpeg.FFmpeg;
final class Engine {
 private static boolean ready,ffmpeg,checked;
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
 // Only update before the first real engine operation of this process; no replacement during concurrent downloads.
 static synchronized void prepareForUse(Context c,boolean merge)throws Exception{
  prepare(c,merge);
  if(checked)return;
  checked=true;
  android.content.SharedPreferences prefs=c.getApplicationContext().getSharedPreferences("engine_update",0);
  long now=System.currentTimeMillis(),last=prefs.getLong("success",0);
  if(last>0&&now>=last&&now-last<86400000L)return;
  try{
   YoutubeDL.INSTANCE.updateYoutubeDL(c.getApplicationContext(),YoutubeDL.UpdateChannel.STABLE.INSTANCE);
   prefs.edit().putLong("success",System.currentTimeMillis()).apply();
  }catch(Exception e){android.util.Log.w("VideoGrabEngine","Stable update unavailable; keeping bundled engine",e);}
 }
 private static final java.util.concurrent.ExecutorService stopper=java.util.concurrent.Executors.newSingleThreadExecutor();
 static void stopAsync(String id){if(id!=null)stopper.execute(()->stop(id));}
 static void stop(String id){try{YoutubeDL.INSTANCE.destroyProcessById(id);}catch(Throwable ignored){}}
}