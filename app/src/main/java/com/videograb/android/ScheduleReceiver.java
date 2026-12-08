package com.videograb.android;
import android.app.*;import android.content.*;import android.os.Build;import org.json.*;
public class ScheduleReceiver extends BroadcastReceiver {
 private static final int ALARM=731,NOTICE=732;
 private static PendingIntent alarm(Context c){return PendingIntent.getBroadcast(c,ALARM,new Intent(c,ScheduleReceiver.class).setAction("com.videograb.android.SCHEDULE_DUE"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static void refresh(Context c){long now=System.currentTimeMillis(),next=Long.MAX_VALUE;int due=0;JSONArray a=DownloadService.snapshot(c);
 for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j==null||!"scheduled".equals(j.optString("state")))continue;long at=j.optLong("scheduledAt");if(ScheduleRules.due("scheduled",at,now))due++;else if(at>now)next=Math.min(next,at);}
 AlarmManager am=c.getSystemService(AlarmManager.class);if(am!=null){am.cancel(alarm(c));if(next!=Long.MAX_VALUE)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm(c));}
 NotificationManager nm=c.getSystemService(NotificationManager.class);if(nm==null)return;if(due==0){nm.cancel(NOTICE);return;}if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
 boolean ar=LibraryStore.prefs(c).getBoolean("ar",false);nm.createNotificationChannel(new NotificationChannel("schedule","Scheduled downloads",NotificationManager.IMPORTANCE_DEFAULT));
 PendingIntent open=PendingIntent.getActivity(c,NOTICE,new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 nm.notify(NOTICE,new Notification.Builder(c,"schedule").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("VideoGrab").setContentText(due+(ar?" تحميلات جاهزة · افتح التطبيق للبدء":" downloads due · open app to start")).setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build());
 }
 @Override public void onReceive(Context c,Intent i){String action=i.getAction();if(Intent.ACTION_BOOT_COMPLETED.equals(action)||Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)||"com.videograb.android.SCHEDULE_DUE".equals(action))try{refresh(c);}catch(RuntimeException e){android.util.Log.w("VideoGrabSchedule","Reminder unavailable",e);}}
}