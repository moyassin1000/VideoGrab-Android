package com.videograb.android;
final class ErrorDetails {
 static String summarize(Throwable e,int limit){
  String raw=e.getMessage();if(raw==null||raw.trim().isEmpty())raw=e.getClass().getSimpleName();
  String selected="",fallback="";
  for(String s:raw.split("\\r?\\n")){
   String line=s.trim();if(line.isEmpty())continue;
   String lower=line.toLowerCase(java.util.Locale.ROOT);
   if(lower.startsWith("error:")||lower.contains("fatal error:"))selected=line;
   else if(!lower.startsWith("warning:")&&!lower.startsWith("deprecationwarning")&&!lower.startsWith("to suppress")&&!lower.startsWith("run 'yt-dlp")&&!lower.contains("older than 90 days"))fallback=line;
  }
  String msg=!selected.isEmpty()?selected:!fallback.isEmpty()?fallback:"Download failed; no specific error reported. Try again or update the app.";
  msg=msg.replaceAll("(?i)https?://[^\\s]+","[URL]").replaceAll("[\\r\\n]+"," ");
  return msg.length()>limit?msg.substring(0,limit)+"…":msg;
 }
}