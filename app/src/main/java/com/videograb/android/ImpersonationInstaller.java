package com.videograb.android;
import android.content.Context;import android.os.Build;import java.io.*;import java.security.MessageDigest;import java.util.*;import java.util.regex.*;import java.util.zip.*;
/** Installs the arm64 CPython 3.12 curl_cffi bundle before yt-dlp's first request. */
final class ImpersonationInstaller {
 private static final String ZIP="impersonate/sieve-impersonate.zip", VERSION="impersonate/VERSION", MARKER=".videograb-impersonation";
 private ImpersonationInstaller(){}
 static boolean install(Context c)throws Exception{
  if(Build.SUPPORTED_ABIS.length==0||!"arm64-v8a".equals(Build.SUPPORTED_ABIS[0]))return false;
  File py=new File(c.getNoBackupFilesDir(),"youtubedl-android/packages/python/usr/lib/python3.12");if(!py.isDirectory())return false;
  String version=readText(c,VERSION).trim();Matcher hash=Pattern.compile("sha256-([0-9a-fA-F]{12})$").matcher(version);if(!hash.find())throw new IOException("Invalid impersonation bundle version");
  byte[] bundle=readAsset(c,ZIP);if(!sha256(bundle).startsWith(hash.group(1).toLowerCase(Locale.ROOT)))throw new IOException("Impersonation bundle checksum mismatch");
  File site=new File(py,"site-packages");if(!site.exists()&&!site.mkdirs())throw new IOException("Cannot create Python site-packages");File marker=new File(site,MARKER);if(marker.isFile()&&version.equals(readTextFile(marker).trim()))return true;
  Set<String> owned=new LinkedHashSet<>();try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(bundle))){ZipEntry e;while((e=z.getNextEntry())!=null){String name=e.getName().replace('\\','/');validateName(name);int slash=name.indexOf('/');owned.add(slash<0?name:name.substring(0,slash));}}
  marker.delete();File root=site.getCanonicalFile();for(String name:owned)deleteTree(resolve(root,name));Set<String> distributions=new HashSet<>();for(String name:owned){String d=distribution(name);if(d!=null)distributions.add(d);}
  File[] old=site.listFiles();if(old!=null)for(File child:old){String d=distribution(child.getName());if(d!=null&&distributions.contains(d))deleteTree(resolve(root,child.getName()));}
  try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(bundle))){ZipEntry e;while((e=z.getNextEntry())!=null){String name=e.getName().replace('\\','/');validateName(name);File out=resolve(root,name);if(e.isDirectory()){if(!out.isDirectory()&&!out.mkdirs())throw new IOException("Cannot create "+name);continue;}File p=out.getParentFile();if(p!=null&&!p.isDirectory()&&!p.mkdirs())throw new IOException("Cannot create package directory");try(OutputStream stream=new BufferedOutputStream(new FileOutputStream(out))){byte[] buf=new byte[65536];int n;while((n=z.read(buf))!=-1)stream.write(buf,0,n);}}}
  File temp=new File(site,MARKER+".tmp");try(FileOutputStream out=new FileOutputStream(temp)){out.write((version+"\n").getBytes("UTF-8"));out.getFD().sync();}if(!temp.renameTo(marker)){temp.delete();throw new IOException("Cannot finalize impersonation install");}return true;
 }
 private static String readText(Context c,String name)throws IOException{try(InputStream in=c.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
 private static String readTextFile(File f)throws IOException{try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
 private static byte[] readAsset(Context c,String name)throws IOException{try(InputStream in=c.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}}
 private static String sha256(byte[] bytes)throws Exception{byte[] h=MessageDigest.getInstance("SHA-256").digest(bytes);StringBuilder s=new StringBuilder();for(byte b:h)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
 private static void validateName(String name)throws IOException{if(name.isEmpty()||name.startsWith("/")||name.contains(":"))throw new IOException("Unsafe archive entry: "+name);for(String p:name.split("/"))if(p.isEmpty()||".".equals(p)||"..".equals(p))throw new IOException("Unsafe archive entry: "+name);}
 private static File resolve(File root,String name)throws IOException{File f=new File(root,name).getCanonicalFile();if(f.equals(root)||!f.getPath().startsWith(root.getPath()+File.separator))throw new IOException("Archive path escapes site-packages");return f;}
 private static String distribution(String name){String suffix=name.endsWith(".dist-info")?".dist-info":name.endsWith(".egg-info")?".egg-info":null;if(suffix==null)return null;String base=name.substring(0,name.length()-suffix.length());int dash=base.indexOf('-');if(dash>0)base=base.substring(0,dash);return base.toLowerCase(Locale.ROOT).replace('.','_');}
 private static void deleteTree(File f){if(f.isDirectory()){File[] children=f.listFiles();if(children!=null)for(File child:children)deleteTree(child);}f.delete();}
}