package com.videograb.android;
final class ScheduleRules {
 static long time(long now,int minutes){return minutes<=0?0:now+Math.min(minutes,1440)*60000L;}
 static boolean due(String state,long at,long now){return "scheduled".equals(state)&&at>0&&at<=now;}
 static String subtitleLanguage(int choice){switch(choice){case 1:return "ar.*";case 2:return "en.*";case 3:return "ar.*,en.*";default:return "";}}
 static String safeLanguage(String v){return "ar.*".equals(v)||"en.*".equals(v)||"ar.*,en.*".equals(v)?v:"";}
}