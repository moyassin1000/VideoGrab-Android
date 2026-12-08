package com.videograb.android;
import java.util.*;
final class StudioPlan {
 final int start,end,crop,brightness,contrast,saturation,volume,rotation;
 StudioPlan(int start,int end,int crop,int brightness,int contrast,int saturation,int volume,int rotation){
 if(start<0||end-start<100||crop<0||crop>3||rotation<0||rotation>3)throw new IllegalArgumentException("Invalid edit range");for(int v:new int[]{brightness,contrast,saturation,volume})if(v<0||v>100)throw new IllegalArgumentException("Invalid effect");this.start=start;this.end=end;this.crop=crop;this.brightness=brightness;this.contrast=contrast;this.saturation=saturation;this.volume=volume;this.rotation=rotation;}
 static String sec(int ms){return String.format(Locale.US,"%.3f",ms/1000.0);}
 String filter(){ArrayList<String> f=new ArrayList<>();if(rotation==1)f.add("transpose=1");if(rotation==2){f.add("hflip");f.add("vflip");}if(rotation==3)f.add("transpose=2");if(crop>0){String r=crop==1?"1":crop==2?"16/9":"9/16";f.add("crop=trunc(min(iw\\,ih*("+r+"))/2)*2:trunc(min(ih\\,iw/("+r+"))/2)*2");}f.add("scale=trunc(iw/2)*2:trunc(ih/2)*2");f.add(String.format(Locale.US,"eq=brightness=%.3f:contrast=%.3f:saturation=%.3f",(brightness-50)/100.0,0.5+contrast/100.0,saturation/50.0));f.add("setsar=1");return String.join(",",f);}
}