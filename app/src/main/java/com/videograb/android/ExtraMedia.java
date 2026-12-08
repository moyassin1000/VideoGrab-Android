package com.videograb.android;
import android.app.*;import android.content.*;import android.net.Uri;import android.widget.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import org.json.JSONObject;
final class ExtraMedia {
 static String command(Context c,File dir,List<String> args)throws Exception{
  Engine.prepare(c,true);
  File bin=new File(c.getApplicationInfo().nativeLibraryDir,"libffmpeg.so");
  if(!bin.canExecute())throw new IOException("FFmpeg executable unavailable");
  ArrayList<String> cmd=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"-hide_banner","-nostdin","-y"));cmd.addAll(args);
  ProcessBuilder pb=new ProcessBuilder(cmd).directory(dir).redirectErrorStream(true);
  String nativePath=c.getApplicationInfo().nativeLibraryDir;
  File packages=new File(c.getNoBackupFilesDir(),"youtubedl-android/packages");
  pb.environment().put("LD_LIBRARY_PATH",Engine.ffmpegLibDir(c).getAbsolutePath()+":"+nativePath+":"+new File(packages,"python/usr/lib").getAbsolutePath());
  pb.environment().put("TMPDIR",c.getCacheDir().getAbsolutePath());
  Process proc=pb.start();StringBuilder tail=new StringBuilder();
  ExecutorService reader=Executors.newSingleThreadExecutor();
  Future<?> reading=reader.submit(()->{try(BufferedReader in=new BufferedReader(new InputStreamReader(proc.getInputStream()))){String line;while((line=in.readLine())!=null){synchronized(tail){tail.append(line).append('\n');if(tail.length()>12000)tail.delete(0,tail.length()-12000);}}}catch(IOException ignored){}});
  try{if(!proc.waitFor(15,TimeUnit.MINUTES)){proc.destroyForcibly();throw new IOException("FFmpeg processing timed out");}reading.get(10,TimeUnit.SECONDS);if(proc.exitValue()!=0)throw new IOException("FFmpeg exit "+proc.exitValue()+"\n"+tail.toString());}finally{if(proc.isAlive())proc.destroyForcibly();reader.shutdownNow();}
  return tail.toString();
 }
 static void transform(Context c,File dir,List<File> inputs,int mode,File output)throws Exception{
  ArrayList<String> cmd=new ArrayList<>();
  if(mode==4){merge(c,dir,inputs,output);return;}
  if(mode>=5&&mode<=8){studio(c,dir,inputs.get(0),mode,output);return;}
  else{Collections.addAll(cmd,"-i",inputs.get(0).getAbsolutePath());
   if(mode==0)Collections.addAll(cmd,"-map","0:v:0","-map","0:a:0?","-vf","scale=-2:min(720\\,ih)","-c:v","libx264","-pix_fmt","yuv420p","-crf","27","-preset","veryfast","-c:a","aac","-b:a","96k","-movflags","+faststart");
   else if(mode==1)Collections.addAll(cmd,"-map","0:v:0","-map","0:a:0?","-c:v","libx264","-pix_fmt","yuv420p","-preset","veryfast","-c:a","aac","-movflags","+faststart");
   else if(mode==2)Collections.addAll(cmd,"-map","0:v:0","-map","0:a:0?","-c","copy");
   else Collections.addAll(cmd,"-map","0:a:0","-vn","-c:a","libmp3lame","-q:a","2");
  }
  cmd.add(output.getAbsolutePath());command(c,dir,cmd);if(!output.isFile()||output.length()==0)throw new IOException("FFmpeg returned an empty file");
 }
 static void studio(Context c,File dir,File input,int mode,File output)throws Exception{
  ArrayList<String> args=new ArrayList<>(Arrays.asList("-i",input.getAbsolutePath()));
  if(mode==8)Collections.addAll(args,"-t","10","-vf","fps=10,scale=480:-2:flags=lanczos","-an","-loop","0");
  else{
   Collections.addAll(args,"-map","0:v:0","-map","0:a:0?","-c:v","libx264","-pix_fmt","yuv420p","-preset","veryfast","-crf","23","-c:a","aac","-movflags","+faststart");
   if(mode==5)Collections.addAll(args,"-vf","transpose=1");
   else{Collections.addAll(args,"-vf",mode==6?"setpts=0.5*PTS":"setpts=2*PTS");String probe=command(c,dir,Arrays.asList("-i",input.getAbsolutePath(),"-map","0:v:0","-t","0","-f","null","-"));if(java.util.regex.Pattern.compile("(?m)^\\s*Stream #0:[^\\r\\n]*?: Audio:").matcher(probe).find())Collections.addAll(args,"-af",mode==6?"atempo=2":"atempo=0.5");}
  }
  args.add(output.getAbsolutePath());command(c,dir,args);if(!output.isFile()||output.length()==0)throw new IOException("Studio output is empty");
 }
 interface MergeProgress {void update(int current,int total);}
 private static final MergeProgress NO_PROGRESS=(i,n)->{};
 static void merge(Context c,File dir,List<File> inputs,File output)throws Exception{merge(c,dir,inputs,output,NO_PROGRESS);}
 static void merge(Context c,File dir,List<File> inputs,File output,MergeProgress progress)throws Exception{
  if(inputs.size()<2)throw new IOException("Select at least two videos");
  // Use the orientation of the first clip; pad other clips without stretching/cropping.
  int width=1280,height=720;
  android.media.MediaMetadataRetriever meta=new android.media.MediaMetadataRetriever();
  try{meta.setDataSource(inputs.get(0).getAbsolutePath());int w=Integer.parseInt(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)),h=Integer.parseInt(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));String rot=meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);if("90".equals(rot)||"270".equals(rot)){int x=w;w=h;h=x;}if(h>w){width=720;height=1280;}}
  catch(RuntimeException ignored){}finally{try{meta.release();}catch(Exception ignored){}}
  ArrayList<File> normalized=new ArrayList<>();
  try{
   int i=0;
   for(File input:inputs){
    progress.update(i+1,inputs.size());
    if(dir.getUsableSpace()<32L*1024*1024)throw new IOException("Not enough storage for merge");
    String probe=command(c,dir,Arrays.asList("-i",input.getAbsolutePath(),"-map","0:v:0","-t","0","-f","null","-"));
    boolean audio=java.util.regex.Pattern.compile("(?m)^\\s*Stream #0:[^\\r\\n]*?: Audio:").matcher(probe).find();
    File part=new File(dir,"normalized_"+(++i)+".mp4");normalized.add(part);
    ArrayList<String> args=new ArrayList<>(Arrays.asList("-i",input.getAbsolutePath()));
    if(!audio)Collections.addAll(args,"-f","lavfi","-i","anullsrc=r=48000:cl=stereo");
    Collections.addAll(args,"-map","0:v:0","-map",audio?"0:a:0":"1:a:0",
     "-vf","scale="+width+":"+height+":force_original_aspect_ratio=decrease:force_divisible_by=2,pad="+width+":"+height+":(ow-iw)/2:(oh-ih)/2,setsar=1,fps=30,setpts=PTS-STARTPTS",
     "-af","aresample=48000,asetpts=PTS-STARTPTS,apad",
     "-c:v","libx264","-preset","veryfast","-crf","23","-pix_fmt","yuv420p","-threads","2","-video_track_timescale","90000",
     "-c:a","aac","-b:a","128k","-ar","48000","-ac","2","-shortest","-map_metadata","-1","-map_chapters","-1","-metadata:s:v:0","rotate=0",part.getAbsolutePath());
    command(c,dir,args);
    if(part.length()==0)throw new IOException("Empty normalized clip "+i);
   }
   progress.update(inputs.size()+1,inputs.size());
   File list=new File(dir,"concat_normalized.txt");try(PrintWriter w=new PrintWriter(list)){for(File part:normalized)w.println("file '"+part.getName()+"'");if(w.checkError())throw new IOException("Cannot write merge list");}
   command(c,dir,Arrays.asList("-f","concat","-safe","1","-i",list.getAbsolutePath(),"-map","0:v:0","-map","0:a:0","-c","copy","-movflags","+faststart",output.getAbsolutePath()));
   if(output.length()==0)throw new IOException("Merged file is empty");
  }finally{for(File part:normalized)part.delete();new File(dir,"concat_normalized.txt").delete();}
 }
 static void run(Activity a,List<Uri> uris,int mode,boolean ar,Runnable refresh){
  ProgressDialog dialog=new ProgressDialog(a);dialog.setMessage(ar?"جارٍ تجهيز الملف…":"Processing…");dialog.setCancelable(false);dialog.show();
  Context app=a.getApplicationContext();
  LocalTools.worker.execute(()->{File dir=new File(app.getCacheDir(),"media-"+UUID.randomUUID());try{
   if(!dir.mkdirs())throw new IOException("Storage unavailable");
   ArrayList<File> inputs=new ArrayList<>();int i=0;
   for(Uri u:uris){File file=new File(dir,"input"+(++i)+".media");try(InputStream in=app.getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(file)){if(in==null)throw new IOException("File not available");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if(dir.getUsableSpace()<32L*1024*1024)throw new IOException("Not enough free storage");out.write(buf,0,n);}}inputs.add(file);}
   String ext=mode==2?".mkv":mode==3?".mp3":mode==8?".gif":".mp4";File output=new File(dir,"output"+ext);if(mode==4)merge(app,dir,inputs,output,(current,total)->a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())dialog.setMessage(current<=total?(ar?"تجهيز الفيديو ":"Preparing clip ")+current+" / "+total:(ar?"جارٍ دمج الفيديوهات…":"Merging videos…"));}));else transform(app,dir,inputs,mode,output);
   String name="VideoGrab_"+System.currentTimeMillis()+ext;Uri u=LibraryStore.save(app,output,name,()->false);
   LibraryStore.append(app,new JSONObject().put("name",name).put("uri",u.toString()).put("title",name).put("type",LibraryStore.mime(name)).put("source","Local").put("bytes",output.length()));
   a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;dialog.dismiss();refresh.run();Toast.makeText(a,ar?"تم الحفظ":"Saved",Toast.LENGTH_LONG).show();});
  }catch(Throwable ex){String details=ErrorDetails.summarize(ex,800);a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;dialog.dismiss();new AlertDialog.Builder(a).setTitle(ar?"تعذر المعالجة":"Processing failed").setMessage((ar?"سبب الخطأ: ":"Error: ")+details).setPositiveButton("OK",null).show();});}
  finally{File[] files=dir.listFiles();if(files!=null)for(File file:files)file.delete();dir.delete();}});
 }
}