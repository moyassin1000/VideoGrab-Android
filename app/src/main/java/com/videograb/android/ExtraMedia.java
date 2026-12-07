package com.videograb.android;
import android.app.*;import android.content.*;import android.net.Uri;import android.widget.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import org.json.JSONObject;
final class ExtraMedia {
 static void command(Context c,File dir,List<String> args)throws Exception{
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
 }
 static void transform(Context c,File dir,List<File> inputs,int mode,File output)throws Exception{
  ArrayList<String> cmd=new ArrayList<>();
  if(mode==4){File list=new File(dir,"concat.txt");try(PrintWriter w=new PrintWriter(list)){for(File file:inputs)w.println("file '"+file.getName()+"'");}Collections.addAll(cmd,"-f","concat","-safe","1","-i",list.getAbsolutePath(),"-c","copy");}
  else{Collections.addAll(cmd,"-i",inputs.get(0).getAbsolutePath());
   if(mode==0)Collections.addAll(cmd,"-map","0:v:0","-map","0:a:0?","-vf","scale=-2:min(720\\,ih)","-c:v","libx264","-pix_fmt","yuv420p","-crf","27","-preset","veryfast","-c:a","aac","-b:a","96k","-movflags","+faststart");
   else if(mode==1)Collections.addAll(cmd,"-map","0:v:0","-map","0:a:0?","-c:v","libx264","-pix_fmt","yuv420p","-preset","veryfast","-c:a","aac","-movflags","+faststart");
   else if(mode==2)Collections.addAll(cmd,"-map","0:v:0","-map","0:a:0?","-c","copy");
   else Collections.addAll(cmd,"-map","0:a:0","-vn","-c:a","libmp3lame","-q:a","2");
  }
  cmd.add(output.getAbsolutePath());command(c,dir,cmd);if(!output.isFile()||output.length()==0)throw new IOException("FFmpeg returned an empty file");
 }
 static void run(Activity a,List<Uri> uris,int mode,boolean ar,Runnable refresh){
  ProgressDialog dialog=new ProgressDialog(a);dialog.setMessage(ar?"جارٍ تجهيز الملف…":"Processing…");dialog.setCancelable(false);dialog.show();
  Context app=a.getApplicationContext();
  LocalTools.worker.execute(()->{File dir=new File(app.getCacheDir(),"media-"+UUID.randomUUID());try{
   if(!dir.mkdirs())throw new IOException("Storage unavailable");
   ArrayList<File> inputs=new ArrayList<>();int i=0;
   for(Uri u:uris){File file=new File(dir,"input"+(++i)+".media");try(InputStream in=app.getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(file)){if(in==null)throw new IOException("File not available");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if(dir.getUsableSpace()<32L*1024*1024)throw new IOException("Not enough free storage");out.write(buf,0,n);}}inputs.add(file);}
   String ext=mode==2?".mkv":mode==3?".mp3":".mp4";File output=new File(dir,"output"+ext);transform(app,dir,inputs,mode,output);
   String name="VideoGrab_"+System.currentTimeMillis()+ext;Uri u=LibraryStore.save(app,output,name,()->false);
   LibraryStore.append(app,new JSONObject().put("name",name).put("uri",u.toString()).put("title",name).put("type",LibraryStore.mime(name)).put("source","Local").put("bytes",output.length()));
   a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;dialog.dismiss();refresh.run();Toast.makeText(a,ar?"تم الحفظ":"Saved",Toast.LENGTH_LONG).show();});
  }catch(Throwable ex){String details=ErrorDetails.summarize(ex,800);a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;dialog.dismiss();new AlertDialog.Builder(a).setTitle(ar?"تعذر المعالجة":"Processing failed").setMessage((ar?"سبب الخطأ: ":"Error: ")+details+(mode==4?(ar?"\nالدمج يتطلب ملفات بنفس الترميز والأبعاد.":"\nMerge requires matching codecs and dimensions."):"")).setPositiveButton("OK",null).show();});}
  finally{File[] files=dir.listFiles();if(files!=null)for(File file:files)file.delete();dir.delete();}});
 }
}