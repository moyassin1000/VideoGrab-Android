package com.videograb.android;
import android.content.Context;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.ffmpeg.FFmpeg;
final class Engine {
 private static boolean ready,ffmpeg;
 static synchronized void prepare(Context c,boolean merge)throws Exception{if(!ready){YoutubeDL.INSTANCE.init(c.getApplicationContext());ready=true;}if(merge&&!ffmpeg){FFmpeg.INSTANCE.init(c.getApplicationContext());ffmpeg=true;}}
 private static final java.util.concurrent.ExecutorService stopper=java.util.concurrent.Executors.newSingleThreadExecutor();
 static void stopAsync(String id){if(id!=null)stopper.execute(()->stop(id));}
 static void stop(String id){try{YoutubeDL.INSTANCE.destroyProcessById(id);}catch(Throwable ignored){}}
}