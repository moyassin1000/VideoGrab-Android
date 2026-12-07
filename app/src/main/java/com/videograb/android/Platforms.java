package com.videograb.android;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public final class Platforms {
    private static final Pattern LINK=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE);
    private Platforms(){}
    public static String extract(String text){
        if(text==null)return "";
        Matcher m=LINK.matcher(text.trim()); if(!m.find()) return "";
        String url=m.group().replaceAll("[),.]+$","");
        try { URI u=new URI(url); if(u.getHost()==null||u.getUserInfo()!=null)return ""; return url; }
        catch(Exception e){return "";}
    }
    private static boolean domain(String h,String d){return h.equals(d)||h.endsWith("."+d);}
    public static String detect(String text){
        String url=extract(text); if(url.isEmpty())return "";
        String h=URI.create(url).getHost().toLowerCase(Locale.ROOT);
        if(domain(h,"youtube.com")||domain(h,"youtu.be"))return "YouTube";
        if(domain(h,"instagram.com"))return "Instagram";
        if(domain(h,"tiktok.com"))return "TikTok";
        if(domain(h,"facebook.com")||domain(h,"fb.watch")||domain(h,"fb.com"))return "Facebook";
        if(domain(h,"x.com")||domain(h,"twitter.com"))return "X / Twitter";
        if(domain(h,"vimeo.com"))return "Vimeo";
        if(domain(h,"dailymotion.com")||domain(h,"dai.ly"))return "Dailymotion";
        if(domain(h,"reddit.com")||domain(h,"redd.it"))return "Reddit";
        if(domain(h,"twitch.tv"))return "Twitch";
        return "Web / Direct";
    }
}
