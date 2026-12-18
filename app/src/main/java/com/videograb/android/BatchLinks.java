package com.videograb.android;
import java.util.*;import java.util.regex.*;
final class BatchLinks {
 static List<String> parse(String text){LinkedHashSet<String> out=new LinkedHashSet<>();Matcher m=Pattern.compile("https://[^\\s<>]+",Pattern.CASE_INSENSITIVE).matcher(text==null?"":text);while(m.find()&&out.size()<20){String u=Platforms.normalize(m.group());if(!u.isEmpty()&&u.toLowerCase(Locale.ROOT).startsWith("https://"))out.add(u);}return new ArrayList<>(out);}
 static int concurrency(int n){return Math.max(1,Math.min(3,n));}
 static int rate(int n){return Math.max(0,Math.min(8192,n));}
}