package com.videograb.android;
import android.app.Instrumentation;import android.app.Activity;import android.content.Context;import android.os.Bundle;import android.media.MediaMetadataRetriever;import java.io.File;import java.util.*;
public class MediaSmokeRunner extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){Bundle result=new Bundle();File dir=null;try{
 Context c=getTargetContext();dir=new File(c.getCacheDir(),"media-smoke-"+System.currentTimeMillis());if(!dir.mkdirs())throw new Exception("temp dir");
 Engine.prepareForUse(c,false);if(!Engine.VERSION.equals(Engine.currentVersion()))throw new Exception("Engine verification failed");if(android.os.Build.SUPPORTED_ABIS.length>0&&"arm64-v8a".equals(android.os.Build.SUPPORTED_ABIS[0])&&!Engine.isImpersonationAvailable())throw new Exception("arm64 browser impersonation bundle was not installed or Chrome target is missing");android.util.Log.i("VideoGrabSmoke","Pinned yt-dlp engine verified: "+Engine.currentVersion()+"; Facebook impersonation="+Engine.isImpersonationAvailable());
 ExtraMedia.command(c,dir,Arrays.asList("-version"));
 File input=new File(dir,"input.mp4");ExtraMedia.command(c,dir,Arrays.asList("-f","lavfi","-i","color=c=blue:s=160x120:r=15","-f","lavfi","-i","sine=frequency=440:sample_rate=44100","-t","1","-c:v","libx264","-pix_fmt","yuv420p","-c:a","aac",input.getAbsolutePath()));
 if(input.length()==0)throw new Exception("fixture empty");
 for(int mode=0;mode<=4;mode++){File out=new File(dir,"result"+mode+(mode==2?".mkv":mode==3?".mp3":".mp4"));ExtraMedia.transform(c,dir,mode==4?Arrays.asList(input,input):Collections.singletonList(input),mode,out);if(out.length()==0)throw new Exception("empty result "+mode);}
 File portrait=new File(dir,"portrait.webm");
 ExtraMedia.command(c,dir,Arrays.asList("-f","lavfi","-i","color=c=red:s=120x160:r=24","-t","1","-c:v","libvpx","-an",portrait.getAbsolutePath()));
 File mixed=new File(dir,"mixed.mp4");
 ExtraMedia.transform(c,dir,Arrays.asList(input,portrait),4,mixed);
 ExtraMedia.command(c,dir,Arrays.asList("-v","error","-xerror","-i",mixed.getAbsolutePath(),"-map","0:v:0","-map","0:a:0","-f","null","-"));
 MediaMetadataRetriever meta=new MediaMetadataRetriever();
 try{meta.setDataSource(mixed.getAbsolutePath());long duration=Long.parseLong(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));if(duration<1800||duration>2600)throw new Exception("Merged duration wrong: "+duration);if(!"1280".equals(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))||!"720".equals(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)))throw new Exception("Merged dimensions wrong");if(!"yes".equals(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)))throw new Exception("Merged audio missing");}finally{meta.release();}
 for(int mode=5;mode<=8;mode++){File out=new File(dir,"studio"+mode+(mode==8?".gif":".mp4"));ExtraMedia.transform(c,dir,Collections.singletonList(input),mode,out);ExtraMedia.command(c,dir,Arrays.asList("-v","error","-xerror","-i",out.getAbsolutePath(),"-map","0:v:0","-f","null","-"));if(out.length()==0)throw new Exception("Studio result empty "+mode);}
 File edited=new File(dir,"edited.mp4");TimelineStudio.render(c,dir,input,edited,new StudioPlan(100,900,1,55,60,40,50,1));ExtraMedia.command(c,dir,Arrays.asList("-v","error","-xerror","-i",edited.getAbsolutePath(),"-map","0:v:0","-map","0:a:0","-f","null","-"));File silent=new File(dir,"silent-edit.mp4");TimelineStudio.render(c,dir,portrait,silent,new StudioPlan(0,800,0,50,50,50,0,0));ExtraMedia.command(c,dir,Arrays.asList("-v","error","-xerror","-i",silent.getAbsolutePath(),"-map","0:v:0","-f","null","-"));
 result.putString("stream","\nMEDIA_SMOKE_PASS: timeline export, studio rotate/speed/GIF, pinned yt-dlp engine verified, FFmpeg startup, compression, MP4, MKV, MP3, compatible merge and mixed orientation/codec/frame-rate/silent merge with decode and duration validation\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable ex){result.putString("stream","\nMEDIA_SMOKE_FAIL: "+android.util.Log.getStackTraceString(ex));finish(Activity.RESULT_CANCELED,result);}finally{if(dir!=null){File[] files=dir.listFiles();if(files!=null)for(File file:files)file.delete();dir.delete();}}}
}