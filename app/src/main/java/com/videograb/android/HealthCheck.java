package com.videograb.android;
import android.app.*;import android.content.*;import android.content.pm.*;import android.os.Build;import android.widget.*;import java.io.*;import java.security.*;import java.util.*;
final class HealthCheck {
 private static final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
 static void open(Activity a,boolean ar){ProgressDialog progress=new ProgressDialog(a);progress.setMessage(ar?"جارٍ فحص التطبيق…":"Checking app…");progress.setCancelable(false);progress.show();Context c=a.getApplicationContext();
 worker.execute(()->{StringBuilder s=new StringBuilder();File dir=null;try{
 PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
 s.append("VideoGrab ").append(p.versionName).append(" / ").append(p.getLongVersionCode()).append("\nAndroid ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT).append("\nABI: ").append(Arrays.toString(Build.SUPPORTED_ABIS)).append("\n");
 if(p.signingInfo!=null){byte[] hash=MessageDigest.getInstance("SHA-256").digest(p.signingInfo.getApkContentsSigners()[0].toByteArray());s.append("SHA-256: ");for(byte b:hash)s.append(String.format(Locale.ROOT,"%02x",b&255));s.append("\n");}
 s.append(ar?"المساحة المتاحة: ":"Free storage: ").append(c.getCacheDir().getUsableSpace()/1048576).append(" MB\n");
 }catch(Exception e){s.append(ErrorDetails.summarize(e,300)).append("\n");}
 try{Engine.prepareForUse(c,false);s.append("yt-dlp: ").append(Engine.currentVersion()).append(" OK\n");}catch(Exception e){s.append("yt-dlp: ").append(ErrorDetails.summarize(e,400)).append("\n");}
 try{dir=new File(c.getCacheDir(),"health-"+UUID.randomUUID());if(!dir.mkdirs())throw new IOException("Temp folder unavailable");String info=ExtraMedia.command(c,dir,Arrays.asList("-version"));s.append("FFmpeg: ").append(info.split("\\r?\\n")[0]).append("\n");}catch(Exception e){s.append("FFmpeg: ").append(ErrorDetails.summarize(e,400)).append("\n");}finally{if(dir!=null)dir.delete();}
 s.append(ar?"اختبار محلي فقط؛ لا يثبت عمل جميع منصات التحميل.":"Local test only; does not verify live platform extraction.");String report=s.toString();a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;progress.dismiss();new AlertDialog.Builder(a).setTitle(ar?"تقرير التشخيص":"Health report").setMessage(report).setPositiveButton(ar?"نسخ التقرير":"Copy report",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("VideoGrab diagnostics",report));}).setNegativeButton(ar?"إغلاق":"Close",null).show();});});}
}