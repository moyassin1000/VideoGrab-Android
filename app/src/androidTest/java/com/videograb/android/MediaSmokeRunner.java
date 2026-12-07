package com.videograb.android;
import android.app.Instrumentation;import android.app.Activity;import android.content.Context;import android.os.Bundle;import android.media.MediaMetadataRetriever;import java.io.File;import java.util.*;
public class MediaSmokeRunner extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){Bundle result=new Bundle();File dir=null;try{
 Context c=getTargetContext();dir=new File(c.getCacheDir(),"media-smoke-"+System.currentTimeMillis());if(!dir.mkdirs())throw new Exception("temp dir");
 ExtraMedia.command(c,dir,Arrays.asList("-version"));
 File input=new File(dir,"input.mp4");ExtraMedia.command(c,dir,Arrays.asList("-f","lavfi","-i","color=c=blue:s=160x120:r=15","-f","lavfi","-i","sine=frequency=440:sample_rate=44100","-t","1","-c:v","libx264","-pix_fmt","yuv420p","-c:a","aac",input.getAbsolutePath()));
 if(input.length()==0)throw new Exception("fixture empty");
 for(int mode=0;mode<=4;mode++){File out=new File(dir,"result"+mode+(mode==2?".mkv":mode==3?".mp3":".mp4"));ExtraMedia.transform(c,dir,mode==4?Arrays.asList(input,input):Collections.singletonList(input),mode,out);if(out.length()==0)throw new Exception("empty result "+mode);}
 result.putString("stream","\nMEDIA_SMOKE_PASS: FFmpeg startup, compression, MP4, MKV, MP3 and compatible merge\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable ex){result.putString("stream","\nMEDIA_SMOKE_FAIL: "+android.util.Log.getStackTraceString(ex));finish(Activity.RESULT_CANCELED,result);}finally{if(dir!=null){File[] files=dir.listFiles();if(files!=null)for(File file:files)file.delete();dir.delete();}}}
}