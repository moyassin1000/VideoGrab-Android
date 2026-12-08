package com.videograb.android;
import java.io.*;import java.util.zip.GZIPInputStream;
final class DeltaPatch {
 static void apply(File base,File patch,File target,long expected)throws IOException{
  if(expected<=0||expected>1024L*1024*1024)throw new IOException("Invalid output size");
  try(RandomAccessFile src=new RandomAccessFile(base,"r");DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(patch))));OutputStream out=new BufferedOutputStream(new FileOutputStream(target))){
   if(in.readInt()!=0x56474431||in.readLong()!=expected)throw new IOException("Invalid patch header");
   long written=0;byte[] buf=new byte[65536];
   while(true){int type=in.readUnsignedByte();if(type==0)break;long offset=type==1?in.readLong():0;if(type!=1&&type!=2)throw new IOException("Invalid patch command");int len=in.readInt();if(len<=0||len>65536||written+len>expected)throw new IOException("Invalid patch size");if(type==1){if(offset<0||offset>src.length()-len)throw new IOException("Invalid source offset");src.seek(offset);src.readFully(buf,0,len);}else in.readFully(buf,0,len);out.write(buf,0,len);written+=len;}
   if(written!=expected||in.read()!=-1)throw new IOException("Incomplete or trailing patch data");
  }catch(IOException e){target.delete();throw e;}
 }
}