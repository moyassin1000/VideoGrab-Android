package com.videograb.android;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.appcompat.widget.SwitchCompat;
import androidx.activity.OnBackPressedCallback;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import kotlin.Unit;

public class MainActivity extends ComponentActivity {
 private int BG=0xff0b1220, CARD=0xff162238, INPUT=0xff0c1729, WHITE=0xfff4f7ff, MUTED=0xffb1bed5; private final int ACC=0xff5369e8; private Premium premium; private int extraMode=0; private String seenClipboard=""; private String canonicalKey=""; private boolean clipboardEnabled=true; private volatile boolean destroyed=false; private final ArrayList<Long> estimatedSizes=new ArrayList<>(); private FrameLayout shell; private ScrollView page; private boolean turbo=true; private Button stopAnalysis;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ExecutorService queueWorker=Executors.newSingleThreadExecutor();
 private boolean queueRefreshPending=false,libraryDirty=true;
 private JSONArray displayedJobs=new JSONArray();
 private DownloadScreenModel.Summary displayedSummary=DownloadScreenModel.summarize(displayedJobs);
 private final int[] queuePages=new int[3];
 private FormatPicker formatPicker;
 private JSONObject formatInfo;
 private String formatUrl="";
 private final class FormatPicker {
  final LinearLayout view=row();
  final Button video,audio;
  DownloadFormat mode=DownloadFormat.VIDEO;
  FormatPicker(java.util.function.Consumer<DownloadFormat> changed){
   video=button(t("▶ Video\nMP4","▶ فيديو\nMP4"),INPUT,()->{select(DownloadFormat.VIDEO);changed.accept(mode);});
   audio=button(t("♫ Audio\nMP3","♫ صوتي\nMP3"),INPUT,()->{select(DownloadFormat.AUDIO);changed.accept(mode);});
   for(Button b:new Button[]{video,audio}){b.setTextSize(15);b.setMinHeight(dp(64));b.setSingleLine(false);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);view.addView(b,lp);}
   select(DownloadFormat.VIDEO);
  }
  void select(DownloadFormat choice){
   mode=choice;
   for(Button b:new Button[]{video,audio}){boolean selected=(b==video)==(choice==DownloadFormat.VIDEO);b.setSelected(selected);b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30ffffff),shape(selected?ACC:INPUT,14),null));b.setTextColor(selected?WHITE:MUTED);}
  }
  void enabled(boolean enabled){video.setEnabled(enabled);audio.setEnabled(enabled);}
 }
 private LinearLayout content,history; private TextView analysisStatus; private LinearLayout recoveryActions; private String lastAnalysisError="", failedLink=""; private AccessIssue.Kind lastIssue=AccessIssue.Kind.OTHER; private ProgressBar analysisProgress; private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper()); private volatile String analysisId=null; private volatile boolean analysisTimeout=false; private volatile int analysisAttempts=0; private EditText link; private TextView platform,status,preview;
 private Button analyze,download,cancel; private Spinner quality; private ProgressBar progress; private CheckBox rights;
 private boolean ar, busy=false; private volatile boolean canceled=false; private volatile String processId=null;
 private String analyzedUrl="",resolvedAnalysisUrl="",videoTitle=""; private JSONArray records=new JSONArray();
 private final ArrayList<String> formatSelectors=new ArrayList<>(); private ImageView thumbnail; private TextView metadata,qualityHeading; private LinearLayout optionsCard,sourceCard; private int analysisStage=0; private LinearLayout qualityChoices,historyItems; private TextView historyCount; private String historyFilter=""; private int libraryFilter=0,librarySort=0; private long libraryRenderGeneration=0; private final ArrayList<Button> qualityButtons=new ArrayList<>(); private final ExecutorService artworkWorker=Executors.newSingleThreadExecutor(); private final ExecutorService libraryArtworkWorker=Executors.newFixedThreadPool(2); private final android.util.LruCache<String,android.graphics.Bitmap> libraryThumbCache=new android.util.LruCache<>(24); private long previewGeneration=0; private LinearLayout queueCard,queueItems,toolsCard; private DownloadSpeedGraph speedGraph; private TextView dashboard; private String queueFingerprint="",libraryFingerprint=""; private boolean wifiOnly=false; private int tab=0; private LinearLayout heroCard; private Button[] tabs;
 private boolean libraryFavoritesOnly=false;
 private int libraryPage=0;
 private void resetFormats(){formatInfo=null;formatUrl="";if(formatPicker!=null){formatPicker.select(DownloadFormat.VIDEO);formatPicker.enabled(false);}if(download!=null)download.setText(t("↓ Download MP4","↓ تحميل MP4"));formatSelectors.clear();estimatedSizes.clear();qualityButtons.clear();qualityChoices.removeAllViews();ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{t("Analyze the link first","حلل الرابط أولاً")});a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);quality.setAdapter(a);quality.setEnabled(false);}
 private void configureFormats(JSONObject info,String url){
  formatInfo=info;formatUrl=url;formatPicker.select(DownloadFormat.VIDEO);formatPicker.enabled(!busy);rebuildFormats();
 }
 private void rebuildFormats(){
  if(formatInfo==null)return;
  JSONObject info=formatInfo;String url=formatUrl;DownloadFormat mode=formatPicker.mode;
  formatSelectors.clear();estimatedSizes.clear();ArrayList<String> names=new ArrayList<>();boolean youtube=Platforms.detect(url).equals("YouTube");JSONArray fs=info.optJSONArray("formats");TreeSet<Integer> heights=new TreeSet<>(Collections.reverseOrder());boolean audioAvailable=false,hasSeparateAudio=false;
 if(fs!=null)for(int i=0;i<fs.length();i++){JSONObject f=fs.optJSONObject(i);if(f==null||f.optBoolean("has_drm",false))continue;String vc=f.optString("vcodec","none"),ac=f.optString("acodec","none");boolean video=!vc.equals("none")&&!vc.isEmpty(),audio=!ac.equals("none")&&!ac.isEmpty();if(audio)audioAvailable=true;if(audio&&!video)hasSeparateAudio=true;int h=f.optInt("height",0);if(video&&h>0&&(audio||hasSeparateAudio))heights.add(h);}
 if(hasSeparateAudio&&fs!=null)for(int i=0;i<fs.length();i++){JSONObject f=fs.optJSONObject(i);if(f!=null&&!f.optBoolean("has_drm",false)&&!f.optString("vcodec","none").equals("none")&&f.optInt("height",0)>0)heights.add(f.optInt("height"));}
 if(mode==DownloadFormat.AUDIO){estimatedSizes.add(0L);names.add(t("MP3 · Best available audio","MP3 · أفضل جودة صوت متاحة"));formatSelectors.add(mode.selector);}
 else if(youtube){for(int h:heights){long estimate=estimateHeight(fs,h);estimatedSizes.add(estimate);names.add(h+"p"+(h>=2160?" · 4K":h==1440?" · QHD":h==1080?" · Full HD":h==720?" · HD":"")+(estimate>0?"\n~ "+sizeLabel(estimate):""));formatSelectors.add("bestvideo[height="+h+"]+bestaudio/best[height="+h+"]");}if(names.isEmpty()){estimatedSizes.add(0L);names.add(t("Best available","أفضل جودة متاحة"));formatSelectors.add("bestvideo+bestaudio/best");}}
 else{int h=info.optInt("height",0);String original=t("Original quality","الجودة الأصلية");long estimate=info.optLong("filesize",info.optLong("filesize_approx",0));estimatedSizes.add(Math.max(0,estimate));names.add(original+(h>0?" · "+h+"p":"")+(estimate>0?"\n~ "+sizeLabel(estimate):""));formatSelectors.add("bestvideo+bestaudio/best");}
 ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);quality.setAdapter(a);qualityHeading.setText(mode==DownloadFormat.AUDIO?t("MP3 · Best available audio","MP3 · أفضل جودة صوت متاحة"):t("Video quality · MP4","جودة الفيديو · MP4"));quality.setVisibility(View.GONE);quality.setEnabled(false);quality.setSelection(0);renderQualityButtons(names);qualityChoices.setVisibility(mode==DownloadFormat.AUDIO?View.GONE:View.VISIBLE);download.setText(t("↓ Download ","↓ تحميل ")+mode.extension);
 }
 private long estimateHeight(JSONArray fs,int h){if(fs==null)return 0;long muxed=0,video=0,audio=0;for(int i=0;i<fs.length();i++){JSONObject f=fs.optJSONObject(i);if(f==null||f.optBoolean("has_drm",false))continue;long size=f.optLong("filesize",f.optLong("filesize_approx",0));if(size<=0)continue;boolean v=!f.optString("vcodec","none").equals("none"),a=!f.optString("acodec","none").equals("none");if(v&&f.optInt("height")==h){if(a)muxed=Math.max(muxed,size);else video=Math.max(video,size);}if(a&&!v)audio=Math.max(audio,size);}return video>0&&audio>0?Math.max(muxed,video+audio):muxed;}
 private void renderQualityButtons(ArrayList<String> names){qualityChoices.removeAllViews();qualityButtons.clear();LinearLayout line=null;for(int i=0;i<names.size();i++){if(i%2==0){line=row();add(qualityChoices,line,6);}final int index=i;Button chip=button(names.get(i),INPUT,()->{if(!busy){quality.setSelection(index);updateQualityButtons(index);}});chip.setTextSize(13);chip.setMinHeight(dp(50));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);line.addView(chip,p);qualityButtons.add(chip);if(i==names.size()-1&&i%2==0)line.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));}updateQualityButtons(0);}
 private void updateQualityButtons(int index){for(int i=0;i<qualityButtons.size();i++){Button chip=qualityButtons.get(i);boolean selected=i==index;chip.setSelected(selected);chip.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30ffffff),shape(selected?ACC:INPUT,14),null));chip.setTextColor(selected?WHITE:MUTED);}}
 private String sizeLabel(long bytes){if(bytes<=0)return "";if(bytes>=1073741824L)return String.format(Locale.ROOT,"%.2f GB",bytes/1073741824.0);if(bytes>=1048576)return String.format(Locale.ROOT,"%.1f MB",bytes/1048576.0);return String.format(Locale.ROOT,"%.0f KB",bytes/1024.0);}
 private String durationLabel(double seconds){if(seconds<=0)return "";long s=(long)seconds;return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
 private void stage(String id,int pct,String en,String arabic){runOnUiThread(()->{if(!destroyed&&id.equals(analysisId)&&!canceled){if(pct<analysisStage)return;analysisStage=pct;analysisProgress.setProgress(analysisStage,true);analysisStatus.setText(analysisStage+"%  ·  "+t(en,arabic));}});}
 private void clearResult(){lastAnalysisError="";failedLink="";lastIssue=AccessIssue.Kind.OTHER;if(recoveryActions!=null)recoveryActions.setVisibility(View.GONE);previewGeneration++;canonicalKey="";analyzedUrl="";resolvedAnalysisUrl="";videoTitle="";preview.setText(t("Ready for a link","جاهز لاستقبال الرابط"));metadata.setText("");thumbnail.setImageDrawable(null);thumbnail.setVisibility(View.GONE);optionsCard.setVisibility(View.GONE);sourceCard.setVisibility(tab==0?View.VISIBLE:View.GONE);resetFormats();download.setEnabled(false);rights.setChecked(false);progress.setProgress(0);status.setText(t("Idle","في الانتظار"));}
 private android.graphics.Bitmap getThumbnail(String url){if(url==null||!url.startsWith("https://"))return null;java.net.HttpURLConnection conn=null;try{conn=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();conn.setConnectTimeout(3500);conn.setReadTimeout(4000);conn.setInstanceFollowRedirects(false);if(conn.getResponseCode()!=200)return null;String type=conn.getContentType();if(type==null||!type.startsWith("image/"))return null;try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>4*1024*1024)return null;out.write(buf,0,n);}byte[] bytes=out.toByteArray();android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(o.outWidth<=0||o.outHeight<=0)return null;int scale=1;while(o.outWidth/scale>1280||o.outHeight/scale>1280)scale*=2;o.inJustDecodeBounds=false;o.inSampleSize=scale;return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);}}catch(Exception e){return null;}finally{if(conn!=null)conn.disconnect();}}

 private String t(String en,String arabic){return ar?arabic:en;}
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  android.app.ActivityManager memoryManager=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
  if(memoryManager!=null){int memoryMb=memoryManager.getMemoryClass();int cacheEntries=memoryMb<96?8:memoryMb<160?12:24;libraryThumbCache.trimToSize(cacheEntries);}
  getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){if(busy){new AlertDialog.Builder(MainActivity.this).setMessage(t("A task is active. Stay on this screen?","هناك عملية جارية. ابق في الشاشة؟")).setPositiveButton(t("Stay","البقاء"),null).setNegativeButton(t("Leave","خروج"),(d,w)->{canceled=true;if(processId!=null)Engine.stopAsync(processId);finish();}).show();}else finish();}});
  ar=getPreferences(0).getBoolean("ar",Locale.getDefault().getLanguage().equals("ar"));
  try{records=new JSONArray(getPreferences(0).getString("records","[]"));}catch(Exception ignored){}
  turbo=getPreferences(0).getBoolean("turbo",true);wifiOnly=getPreferences(0).getBoolean("wifiOnly",false);clipboardEnabled=getPreferences(0).getBoolean("clipboard",true);libraryFilter=Math.max(0,Math.min(9,getPreferences(0).getInt("libraryFilter",0)));librarySort=Math.max(0,Math.min(2,getPreferences(0).getInt("librarySort",0))); build(); receive(getIntent()); if(b==null)showIntro(); worker.execute(()->{try{initEngine();}catch(Throwable ignored){}});
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(!busy)receive(i);}
 private void receive(Intent i){if(Intent.ACTION_SEND.equals(i.getAction())){String s=Platforms.extract(i.getStringExtra(Intent.EXTRA_TEXT)); if(!s.isEmpty())link.setText(s);}}
 private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private TextView label(String s,int size,int color,boolean bold){TextView v=new AppCompatTextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private void add(LinearLayout parent,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(v,p);}
 private Button button(String s,int c,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(c==ACC?0xfff4f7ff:WHITE);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30ffffff),shape(c,14),null));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setMinHeight(dp(48));b.setStateListAnimator(null);b.setOnClickListener(v->r.run());return b;}
 private LinearLayout card(){LinearLayout l=col();l.setPadding(dp(17),dp(17),dp(17),dp(17));GradientDrawable d=shape(CARD,22);d.setStroke(dp(1),0xff293953);l.setBackground(d);return l;}
 private GradientDrawable gradient(int a,int b,int r){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(r));return d;}
 private ImageView logo(int size){ImageView v=new ImageView(this);v.setImageResource(R.drawable.ic_logo);v.setContentDescription("VideoGrab");v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return v;}
 private void showIntro(){
  final FrameLayout host=shell;final LinearLayout intro=col();intro.setGravity(Gravity.CENTER);intro.setBackground(gradient(0xff0b1220,0xff233d79,0));intro.setClickable(true);intro.setFocusable(true);
  ImageView mark=logo(104);intro.addView(mark);TextView name=label("VideoGrab",34,WHITE,true);name.setGravity(Gravity.CENTER);add(intro,name,18);TextView tagline=label(t("One link. Endless possibilities.","رابط واحد. إمكانيات بلا حدود."),15,MUTED,false);tagline.setGravity(Gravity.CENTER);add(intro,tagline,8);
  ProgressBar pb=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);pb.setIndeterminate(true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(112),dp(5));p.topMargin=dp(32);intro.addView(pb,p);
  host.addView(intro,new FrameLayout.LayoutParams(-1,-1));mark.setAlpha(0f);mark.setScaleX(.72f);mark.setScaleY(.72f);mark.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(650).start();name.setAlpha(0f);name.animate().alpha(1f).setStartDelay(130).setDuration(450).start();
  ui.postDelayed(()->{if(!isFinishing()&&intro.getParent()==host)intro.animate().alpha(0f).setDuration(240).withEndAction(()->host.removeView(intro)).start();},1250);
 }
 private void sourceTile(LinearLayout row,String icon,String name,int color){LinearLayout tile=col();tile.setGravity(Gravity.CENTER);tile.setPadding(dp(4),dp(8),dp(4),dp(8));TextView m=label(icon,22,WHITE,true);m.setGravity(Gravity.CENTER);m.setBackground(shape(color,13));tile.addView(m,new LinearLayout.LayoutParams(dp(44),dp(44)));TextView n=label(name,11,MUTED,true);n.setGravity(Gravity.CENTER);add(tile,n,6);row.addView(tile,new LinearLayout.LayoutParams(0,-2,1));}
 private String clipName(Uri uri){try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return c.getString(0);}catch(Exception ignored){}return t("Video","فيديو");}
 private void mergeOrder(ArrayList<Uri> uris){LinearLayout panel=col();panel.setPadding(dp(16),dp(6),dp(16),0);ScrollView scroll=new ScrollView(this);scroll.addView(panel);Runnable[] redraw=new Runnable[1];redraw[0]=()->{panel.removeAllViews();for(int i=0;i<uris.size();i++){final int n=i;LinearLayout line=row();TextView name=new AppCompatTextView(this);name.setText((i+1)+". "+clipName(uris.get(i)));name.setMaxLines(2);line.addView(name,new LinearLayout.LayoutParams(0,-2,1));Button up=new Button(this);up.setText("↑");up.setEnabled(i>0);up.setOnClickListener(v->{Collections.swap(uris,n,n-1);redraw[0].run();});line.addView(up,new LinearLayout.LayoutParams(dp(54),-2));Button down=new Button(this);down.setText("↓");down.setEnabled(i<uris.size()-1);down.setOnClickListener(v->{Collections.swap(uris,n,n+1);redraw[0].run();});line.addView(down,new LinearLayout.LayoutParams(dp(54),-2));add(panel,line,4);}};redraw[0].run();new AlertDialog.Builder(this).setTitle(t("Arrange videos before merge","رتب الفيديوهات قبل الدمج")).setView(scroll).setPositiveButton(t("Merge","دمج"),(d,w)->ExtraMedia.run(this,new ArrayList<>(uris),4,ar,this::refreshQueue)).setNegativeButton(t("Cancel","إلغاء"),null).show();}
 private void pickExtra(int mode){extraMode=mode;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE);if(mode==4)i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,503);}
 private void applyPalette(){String mode=getPreferences(0).getString("theme","dark");boolean light=mode.equals("light")||(mode.equals("system")&&(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)!=android.content.res.Configuration.UI_MODE_NIGHT_YES);BG=light?0xfff1f5fb:0xff0b1220;CARD=light?0xffdce5f4:0xff162238;INPUT=light?0xffeff4fb:0xff0c1729;WHITE=light?0xff182b46:0xfff4f7ff;MUTED=light?0xff465773:0xffb1bed5;}
 private void premium(){if(premium==null)premium=new Premium(this,ar);premium.open();}
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(destroyed||!focus||busy||!clipboardEnabled||link==null||!link.getText().toString().isEmpty())return;try{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(!cm.hasPrimaryClip())return;String s=Platforms.extract(cm.getPrimaryClip().getItemAt(0).coerceToText(this).toString());if(s.startsWith("https://")&&!s.equals(seenClipboard)){seenClipboard=s;new AlertDialog.Builder(this).setTitle(t("Copied video link","رابط منسوخ")).setMessage(t("Paste the copied link? Analysis starts only when you press Analyze.","هل تريد لصق الرابط المنسوخ؟ التحليل يبدأ بعد الضغط على تحليل.")).setPositiveButton(t("Paste","لصق"),(d,w)->{selectTab(0);link.setText(s);}).setNegativeButton(t("Not now","ليس الآن"),null).show();}}catch(Exception ignored){}}
 @Override protected void onDestroy(){destroyed=true;canceled=true;previewGeneration++;String id=processId;analysisId=null;processId=null;if(id!=null)Engine.stopAsync(id);ui.removeCallbacksAndMessages(null);if(premium!=null)try{premium.close();}catch(RuntimeException ignored){}artworkWorker.shutdownNow();libraryArtworkWorker.shutdownNow();worker.shutdownNow();queueWorker.shutdown();super.onDestroy();}
 private void chooseFolder(){EditText input=new EditText(this);input.setSingleLine(true);input.setText(getPreferences(0).getString("saveFolder","VideoGrab"));new AlertDialog.Builder(this).setTitle(t("Folder under Downloads","مجلد داخل التنزيلات")).setView(input).setPositiveButton(t("Save","حفظ"),(d,w)->{String n=input.getText().toString().trim();if(n.isEmpty()||n.length()>50||n.contains("/")||n.contains("\\\\")||n.equals(".")||n.equals("..")||n.matches(".*[\\p{Cntrl}].*")){Toast.makeText(this,t("Invalid folder name","اسم المجلد غير صالح"),Toast.LENGTH_SHORT).show();return;}getPreferences(0).edit().putString("saveFolder",n).apply();}).setNegativeButton(t("Cancel","إلغاء"),null).show();}
 private void diagnostics(){boolean configured=!com.google.firebase.FirebaseApp.getApps(this).isEmpty();if(!configured){new AlertDialog.Builder(this).setTitle(t("Diagnostics","التشخيص")).setMessage(t("Firebase is not configured in this build. No analytics or crash reports are sent.","لم يتم إعداد Firebase في هذه النسخة. لا يتم إرسال تحليلات أو تقارير أعطال.")).setPositiveButton("OK",null).show();return;}boolean enabled=getPreferences(0).getBoolean("diagnostics",false);new AlertDialog.Builder(this).setTitle(t("Optional analytics and crash reports","التحليلات وتقارير الأعطال الاختيارية")).setMessage(t("Allow basic usage and crash reports? Video links are not logged by the app.","هل تسمح بإحصاءات الاستخدام وتقارير الأعطال؟ التطبيق لا يسجل روابط الفيديو في التحليلات.")).setPositiveButton(t("Enable","تفعيل"),(d,w)->setDiagnostics(true)).setNegativeButton(t("Disable","تعطيل"),(d,w)->setDiagnostics(false)).setNeutralButton(enabled?t("Enabled","مفعّل"):t("Disabled","معطّل"),null).show();}
 private void setDiagnostics(boolean on){if(com.google.firebase.FirebaseApp.getApps(this).isEmpty())return;getPreferences(0).edit().putBoolean("diagnostics",on).apply();com.google.firebase.analytics.FirebaseAnalytics.getInstance(this).setAnalyticsCollectionEnabled(on);com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(on);}
 private void settings(){
  if(busy){
   Toast.makeText(this,t("Finish the current task first","أنهِ العملية الحالية أولاً"),Toast.LENGTH_SHORT).show();
   return;
  }
  String[] options={
          t("Language · English","اللغة · العربية"),
          turbo?t("Download mode · Fast","وضع التحميل · سريع")
                  :t("Download mode · Balanced","وضع التحميل · متوازن"),
          t("Appearance","المظهر"),
          clipboardEnabled?t("Clipboard suggestions · on","اقتراحات الحافظة · مفعلة")
                  :t("Clipboard suggestions · off","اقتراحات الحافظة · معطلة"),
          "VideoGrab Premium",
          t("Save folder","مجلد الحفظ"),
          t("Privacy & diagnostics","الخصوصية والتشخيص"),
          t("Check for updates","البحث عن تحديث"),
          t("About VideoGrab","عن VideoGrab")
  };
  new AlertDialog.Builder(this).setTitle(t("Settings","الإعدادات"))
          .setItems(options,(dialog,index)->{
           switch(index){
            case 0:
             new AlertDialog.Builder(this).setTitle(t("Choose language","اختر اللغة"))
                     .setSingleChoiceItems(new String[]{"English","العربية"},ar?1:0,(choice,n)->{
                      ar=n==1;
                      getPreferences(0).edit().putBoolean("ar",ar).apply();
                      if(premium!=null){premium.close();premium=null;}
                      choice.dismiss();
                      build();
                     }).setNegativeButton(t("Close","إغلاق"),null).show();
             break;
            case 1:
             turbo=!turbo;
             getPreferences(0).edit().putBoolean("turbo",turbo).apply();
             build();
             break;
            case 2:
             new AlertDialog.Builder(this).setTitle(t("Appearance","المظهر"))
                     .setItems(new String[]{t("Dark","داكن"),t("Light","فاتح"),t("System","تلقائي")},(d,w)->{
                      getPreferences(0).edit().putString("theme",
                              new String[]{"dark","light","system"}[w]).apply();
                      build();
                     }).show();
             break;
            case 3:
             clipboardEnabled=!clipboardEnabled;
             getPreferences(0).edit().putBoolean("clipboard",clipboardEnabled).apply();
             break;
            case 4: premium(); break;
            case 5: chooseFolder(); break;
            case 6: diagnostics(); break;
            case 7: UpdateCenter.open(this,ar); break;
            default:
             new AlertDialog.Builder(this).setTitle("VideoGrab 3.8.0")
                     .setMessage(t("Download only authorized content. Downloads are organized by source.",
                             "حمّل فقط المحتوى المصرح به. يتم تنظيم التنزيلات حسب المصدر."))
                     .setPositiveButton(t("OK","حسناً"),null).show();
           }
          }).setNegativeButton(t("Close","إغلاق"),null).show();
 }
 private void batchDialog(){
  if(busy)return;
  LinearLayout panel=col();panel.setPadding(dp(20),dp(8),dp(20),0);EditText input=new EditText(this);input.setHint(t("Paste up to 20 HTTPS video links","الصق حتى 20 رابط فيديو HTTPS"));input.setMinLines(4);input.setMaxLines(6);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);add(panel,input,0);
  CheckBox allowed=new CheckBox(this);allowed.setText(t("I have permission to save all these videos","لدي إذن بحفظ جميع هذه الفيديوهات"));add(panel,allowed,8);
  Spinner captions=captionPicker();FormatPicker fmt=new FormatPicker(mode->captions.setVisibility(mode==DownloadFormat.AUDIO?View.GONE:View.VISIBLE));add(panel,fmt.view,8);
  Spinner schedule=schedulePicker();add(panel,schedule,8);add(panel,captions,8);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle(t("Batch download","تحميل جماعي")).setView(panel).setPositiveButton(t("Add to queue","إضافة للقائمة"),null).setNegativeButton(t("Cancel","إلغاء"),null).create();dlg.show();
  dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{List<String> urls=BatchLinks.parse(input.getText().toString());if(urls.isEmpty()){input.setError(t("Enter a valid HTTPS link","أدخل رابط HTTPS صالح"));return;}if(!allowed.isChecked()){allowed.setError(t("Permission required","يلزم تأكيد الإذن"));return;}DownloadFormat mode=fmt.mode;String selector=mode.selector,qualityName=mode==DownloadFormat.AUDIO?"MP3":t("MP4 · Best available","MP4 · أفضل جودة");if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},502);boolean fast=turbo;long scheduledAt=ScheduleRules.time(System.currentTimeMillis(),delayMinutes(schedule.getSelectedItemPosition()));String subtitles=mode==DownloadFormat.AUDIO?"":ScheduleRules.subtitleLanguage(captions.getSelectedItemPosition());String batchTitle=t("Batch video","فيديو جماعي");
  dlg.dismiss();queueInBackground(urls.size(),()->{ArrayList<DownloadService.Request> requests=new ArrayList<>();for(String u:urls)requests.add(new DownloadService.Request(u,selector,Platforms.detect(u)+" • "+batchTitle,qualityName,MediaIdentity.key(u,selector),fast,scheduledAt,subtitles));return requests;});});
 }
 private void showPlaylistDialog(YoutubePlaylist.Result playlist){
  if(destroyed||isFinishing()||playlist==null||playlist.items.isEmpty())return;
  LinearLayout panel=col();panel.setPadding(dp(20),dp(8),dp(20),0);
  add(panel,label(playlist.title,17,WHITE,true),0);
  String summary=playlist.items.size()+" "+t("available videos","فيديو متاح");
  if(playlist.skipped>0)summary+=" · "+playlist.skipped+" "+t("unavailable items skipped","عناصر غير متاحة تم تخطيها");
  add(panel,label(summary,13,MUTED,false),6);
  CheckBox allowed=new CheckBox(this);allowed.setText(t("I have permission to save this playlist","لدي إذن بحفظ قائمة التشغيل هذه"));add(panel,allowed,10);
  Spinner captions=captionPicker();FormatPicker fmt=new FormatPicker(mode->captions.setVisibility(mode==DownloadFormat.AUDIO?View.GONE:View.VISIBLE));add(panel,fmt.view,8);
  Spinner schedule=schedulePicker();add(panel,schedule,8);add(panel,captions,8);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle(t("YouTube playlist","قائمة تشغيل YouTube")).setView(panel).setPositiveButton(t("Add all to queue","إضافة الكل للتحميل"),null).setNegativeButton(t("Cancel","إلغاء"),null).create();dlg.show();
  dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(!allowed.isChecked()){allowed.setError(t("Permission required","يلزم تأكيد الإذن"));return;}
   if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},502);
   DownloadFormat mode=fmt.mode;String selector=mode.selector,qualityName=mode==DownloadFormat.AUDIO?"MP3":t("MP4 · Best available","MP4 · أفضل جودة");
   long scheduledAt=ScheduleRules.time(System.currentTimeMillis(),delayMinutes(schedule.getSelectedItemPosition()));String subtitles=mode==DownloadFormat.AUDIO?"":ScheduleRules.subtitleLanguage(captions.getSelectedItemPosition());boolean fast=turbo;
   dlg.dismiss();queueInBackground(playlist.items.size(),()->{
    ArrayList<DownloadService.Request> requests=new ArrayList<>();
    String playlistId=java.util.UUID.randomUUID().toString();
    for(YoutubePlaylist.Item item:playlist.items){DownloadService.Request request=new DownloadService.Request(item.url,selector,item.title,qualityName,MediaIdentity.key(item.url,selector),fast,scheduledAt,subtitles);request.playlistId=playlistId;request.playlistTitle=playlist.title;requests.add(request);}
    return requests;
   });
  });
 }
 // Queue planning, saved-file checks and persistence must never run on the UI thread.
 private void queueInBackground(int count,java.util.function.Supplier<ArrayList<DownloadService.Request>> planner){
  Toast.makeText(this,t("Adding to download queue…","جارٍ الإضافة إلى قائمة التحميل…"),Toast.LENGTH_SHORT).show();
  queueWorker.execute(()->{
   try{
    ArrayList<DownloadService.Request> requests=planner.get();
    HashSet<String> wanted=new HashSet<>(),savedKeys=new HashSet<>();
    for(DownloadService.Request request:requests)wanted.add(request.key);
    JSONArray saved=LibraryStore.read(this);
    for(int i=0;i<saved.length();i++){
     JSONObject item=saved.optJSONObject(i);if(item==null)continue;String key=item.optString("key");
     if(wanted.contains(key)&&!savedKeys.contains(key)&&exists(Uri.parse(item.optString("uri"))))savedKeys.add(key);
    }
    requests.removeIf(request->savedKeys.contains(request.key));
    int added=DownloadService.enqueueAll(getApplicationContext(),requests);
    runOnUiThread(()->{if(destroyed)return;Toast.makeText(this,added+" / "+count+" "+t("queued","تمت إضافتها"),Toast.LENGTH_LONG).show();refreshQueue();});
   }catch(RuntimeException error){
    android.util.Log.e("VideoGrabDownloads","Failed to enqueue batch",error);
    runOnUiThread(()->{if(!destroyed)Toast.makeText(this,t("Unable to add downloads. Check the queue and retry.","تعذرت إضافة التحميلات. راجع القائمة وحاول مجدداً."),Toast.LENGTH_LONG).show();});
   }
  });
 }
 private YoutubePlaylist.Result runPlaylistAttempt(String id,String url,int attempt)throws Exception{
  AnalysisRecovery.checkCanceled(()->canceled||destroyed||!id.equals(analysisId));analysisAttempts=attempt;String activeId=id+"-playlist-"+attempt;processId=activeId;
  try{
   stage(id,35,"Reading YouTube playlist ("+attempt+"/"+AnalysisRecovery.MAX_ATTEMPTS+")","قراءة قائمة YouTube ("+attempt+"/"+AnalysisRecovery.MAX_ATTEMPTS+")");
   YoutubeDLRequest r=new YoutubeDLRequest(url);r.addOption("--yes-playlist");r.addOption("--flat-playlist");r.addOption("--skip-download");r.addOption("--dump-single-json");r.addOption("--ignore-errors");r.addOption("--no-warnings");r.addOption("--socket-timeout",String.valueOf(AnalysisRecovery.SOCKET_TIMEOUT_SECONDS));r.addOption("--retries","0");r.addOption("--extractor-retries","0");
   String output=YoutubeDL.INSTANCE.execute(r,activeId,(p,eta,line)->{if(canceled||destroyed||!id.equals(analysisId))stopEngine(activeId);else stage(id,55,"Collecting playlist videos","جمع فيديوهات قائمة التشغيل");return Unit.INSTANCE;}).getOut();
   AnalysisRecovery.checkCanceled(()->canceled||destroyed||!id.equals(analysisId));JSONObject info;try{info=new JSONObject(output.trim());}catch(JSONException ex){throw new IOException("Invalid playlist metadata from source",ex);}YoutubePlaylist.Result result=YoutubePlaylist.parse(info);if(result.items.isEmpty())throw new IOException("Playlist has no available public videos");stage(id,85,"Preparing "+result.items.size()+" videos","تجهيز "+result.items.size()+" فيديو");return result;
  }finally{if(activeId.equals(processId))processId=null;}
 }
 private void analyzePlaylist(String url){
  clearResult();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(link.getWindowToken(),0);link.clearFocus();String id=UUID.randomUUID().toString();analysisId=id;processId=null;canceled=false;analysisTimeout=false;analysisAttempts=0;state(true,true);analysisStage=10;analysisStatus.setSingleLine(true);analysisStatus.setTextColor(MUTED);analysisStatus.setText("10% · "+t("YouTube playlist detected","تم اكتشاف قائمة تشغيل YouTube"));analysisProgress.setProgress(10);analysisProgress.setVisibility(View.VISIBLE);status.setText(t("Reading playlist…","جارٍ قراءة قائمة التشغيل…"));progress.setProgress(0);
  ui.postDelayed(()->{if(id.equals(analysisId)){analysisTimeout=true;canceled=true;analysisStatus.setText(t("Playlist analysis timed out. Stopping engine…","انتهت مهلة تحليل القائمة. جارٍ إيقاف المحرك…"));stopEngine(processId);}},YoutubePlaylist.ANALYSIS_TIMEOUT_MS);
  worker.execute(()->{try{stage(id,20,"Verifying video engine","التحقق من محرك الفيديو");try{Engine.prepareForUse(this,false);}catch(Exception e){throw new IOException("Video engine initialization failed: "+errorText(e),e);}AnalysisRecovery.Result<YoutubePlaylist.Result> result=AnalysisRecovery.run(url,()->canceled||destroyed||!id.equals(analysisId),(source,attempt)->runPlaylistAttempt(id,source,attempt),(source,stopped)->null,(next,delay,redirected)->analysisRetry(id,next,delay,false),Thread::sleep);runOnUiThread(()->{if(destroyed||!id.equals(analysisId))return;if(canceled){finishAnalysisFailure(id,url,new InterruptedException("Playlist analysis canceled or timed out"));return;}finishAnalysis(id,result.value.items.size()+" "+t("playlist videos ready","فيديو من القائمة جاهز"),true);showPlaylistDialog(result.value);});}catch(Throwable e){runOnUiThread(()->finishAnalysisFailure(id,url,e));}});
 }
 private int delayMinutes(int i){return new int[]{0,15,30,60,120,360,720}[Math.max(0,Math.min(6,i))];}
 private Spinner schedulePicker(){Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{t("Start now","ابدأ الآن"),t("After 15 minutes","بعد 15 دقيقة"),t("After 30 minutes","بعد 30 دقيقة"),t("After 1 hour","بعد ساعة"),t("After 2 hours","بعد ساعتين"),t("After 6 hours","بعد 6 ساعات"),t("After 12 hours","بعد 12 ساعة")}));return s;}
 private Spinner captionPicker(){Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{t("No captions","بدون ترجمة"),t("Arabic captions","ترجمة عربية"),t("English captions","ترجمة إنجليزية"),t("Arabic + English captions","ترجمة عربية وإنجليزية")}));String saved=getPreferences(0).getString("subtitleLanguage","");for(int i=0;i<4;i++)if(ScheduleRules.subtitleLanguage(i).equals(saved))s.setSelection(i);return s;}
 private void downloadLimits(){
  LinearLayout panel=col();panel.setPadding(dp(20),dp(8),dp(20),0);
  add(panel,new AppCompatTextView(this){{setText(t("Concurrent downloads","عدد التحميلات المتزامنة"));}},0);
  Spinner parallel=new Spinner(this);parallel.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"1","2","3"}));parallel.setSelection(BatchLinks.concurrency(getPreferences(0).getInt("parallelJobs",2))-1);add(panel,parallel,4);
  add(panel,new AppCompatTextView(this){{setText(t("Speed limit per download (new jobs)","حد السرعة لكل تحميل (للعمليات الجديدة)"));}},12);
  String[] labels={t("Unlimited","بدون حد"),"256 KB/s","512 KB/s","1 MB/s","2 MB/s","4 MB/s","8 MB/s"};int[] rates={0,256,512,1024,2048,4096,8192};Spinner rate=new Spinner(this);rate.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));int saved=getPreferences(0).getInt("rateKB",0);for(int i=0;i<rates.length;i++)if(saved==rates[i])rate.setSelection(i);add(panel,rate,4);add(panel,new AppCompatTextView(this){{setText(t("Captions for new video jobs","ترجمة التحميلات الجديدة"));}},12);Spinner captions=captionPicker();add(panel,captions,4);
  new AlertDialog.Builder(this).setTitle(t("Download limits","حدود التحميل")).setView(panel).setPositiveButton(t("Save","حفظ"),(dlg,w)->getPreferences(0).edit().putInt("parallelJobs",parallel.getSelectedItemPosition()+1).putInt("rateKB",rates[rate.getSelectedItemPosition()]).putString("subtitleLanguage",ScheduleRules.subtitleLanguage(captions.getSelectedItemPosition())).apply()).setNegativeButton(t("Cancel","إلغاء"),null).show();
 }
 private void build(){
  String old=link==null?"":link.getText().toString();applyPalette();
  LinearLayout root=col();root.setBackgroundColor(BG);root.setLayoutDirection(ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
  root.setPadding(dp(16),dp(12),dp(16),dp(12));
  root.setOnApplyWindowInsetsListener((v,in)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);}else{v.setPadding(dp(16)+in.getSystemWindowInsetLeft(),dp(12)+in.getSystemWindowInsetTop(),dp(16)+in.getSystemWindowInsetRight(),dp(12)+in.getSystemWindowInsetBottom());}return in;});
  shell=new FrameLayout(this);shell.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(shell);
  LinearLayout header=row();header.addView(logo(44));LinearLayout brandBox=col();brandBox.setPadding(dp(10),0,dp(10),0);brandBox.addView(label("VideoGrab 3",24,WHITE,true));brandBox.addView(label(t("SMART MEDIA DOWNLOADER","مُحمّل الوسائط الذكي"),10,MUTED,true));header.addView(brandBox,new LinearLayout.LayoutParams(0,-2,1));
  header.addView(button(ar?"EN":"عربي",CARD,()->{if(!busy){ar=!ar;getPreferences(0).edit().putBoolean("ar",ar).apply();build();}}));add(root,header,0);
  ScrollView scroll=new ScrollView(this);page=scroll;scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  content=col();content.setPadding(0,0,0,dp(12));scroll.addView(content);
  LinearLayout hero=card();heroCard=hero;hero.setBackground(BG==0xfff1f5fb?gradient(0xffd6e2fa,0xffe6edf9,24):gradient(0xff233869,0xff17243d,24));TextView kicker=label(t("●  SMART LINK DETECTION","●  اكتشاف الروابط الذكي"),11,0xffb7c6ff,true);add(hero,kicker,0);add(hero,label(t("One link. All videos.","رابط واحد. كل الفيديوهات."),28,WHITE,true),10);
  add(hero,label(t("Paste a public video link to detect its source.","الصق رابط فيديو عام للتعرف على مصدره تلقائياً."),14,MUTED,false),8);
  LinearLayout inputRow=row();link=new EditText(this);link.setSingleLine();link.setTextColor(WHITE);link.setHintTextColor(MUTED);link.setHint("https://...");link.setTextDirection(View.TEXT_DIRECTION_LTR);link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);link.setPadding(dp(12),dp(12),dp(12),dp(12));link.setBackground(shape(INPUT,12));inputRow.addView(link,new LinearLayout.LayoutParams(0,dp(52),1));
  inputRow.addView(button(t("Paste","لصق"),ACC,()->{if(busy)return;android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c.hasPrimaryClip()){CharSequence s=c.getPrimaryClip().getItemAt(0).coerceToText(this);link.setText(Platforms.extract(s.toString()));}}));add(hero,inputRow,16);add(hero,button(t("× Clear link","× مسح الرابط"),INPUT,()->{if(!busy)link.setText("");}),6);
  platform=label(t("Platform: —","المنصة: —"),15,0xffaebaff,true);add(hero,platform,10);
  analyze=button(t("Analyze link","تحليل الرابط"),ACC,this::analyze);add(hero,analyze,12);analysisProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);analysisProgress.setIndeterminate(false);analysisProgress.setMax(100);analysisProgress.setProgressTintList(ColorStateList.valueOf(0xff8ae9d0));analysisProgress.setVisibility(View.GONE);add(hero,analysisProgress,8);analysisStatus=label(t("Paste a video link to begin","الصق رابط الفيديو للبدء"),13,MUTED,true);analysisStatus.setSingleLine(true);analysisStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);analysisStatus.setOnClickListener(v->showAnalysisDetails());add(hero,analysisStatus,8);recoveryActions=col();add(recoveryActions,button(t("Open original video","فتح الفيديو في المصدر الرسمي"),INPUT,()->openSource(failedLink)),4);add(recoveryActions,button(t("Error details / copy report","تفاصيل الخطأ / نسخ التقرير"),INPUT,this::showAnalysisDetails),4);add(recoveryActions,button(t("Retry analysis","إعادة محاولة التحليل"),INPUT,()->{if(!busy)analyze();}),4);add(recoveryActions,button(t("Import a saved video","اختيار فيديو محفوظ على الهاتف"),INPUT,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,501);}),4);recoveryActions.setVisibility(View.GONE);add(hero,recoveryActions,6);stopAnalysis=button(t("Cancel analysis","إلغاء التحليل"),INPUT,()->{String id=analysisId;if(id!=null){canceled=true;analysisStatus.setText(t("Canceling…","جارٍ الإلغاء…"));stopEngine(processId);}});stopAnalysis.setVisibility(View.GONE);add(hero,stopAnalysis,8);dashboard=label("",13,0xff8ae9d0,true);add(hero,dashboard,12);add(hero,button(t("＋ Batch links","＋ تحميل عدة روابط"),INPUT,this::batchDialog),8);add(content,hero,16);
  LinearLayout sources=card();sourceCard=sources;add(sources,label(t("Automatic detection","التعرف التلقائي"),16,WHITE,true),0);LinearLayout tiles=row();sourceTile(tiles,"▶","YouTube",0xffb91c1c);sourceTile(tiles,"f","Facebook",0xff1d4ed8);sourceTile(tiles,"◎","Instagram",0xffbe185d);sourceTile(tiles,"♪","TikTok",0xff30465d);add(sources,tiles,10);TextView others=label(t("Also: X, Vimeo, Dailymotion, Reddit, Twitch and compatible direct links","أيضاً: X وVimeo وDailymotion وReddit وTwitch والروابط المباشرة المتوافقة"),12,MUTED,false);add(sources,others,4);add(content,sources,12);
  LinearLayout options=card();optionsCard=options;add(options,label(t("VIDEO PREVIEW","معاينة الفيديو"),12,0xff8ae9d0,true),0);thumbnail=new ImageView(this);thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);thumbnail.setBackground(shape(INPUT,14));thumbnail.setClipToOutline(true);thumbnail.setContentDescription(t("Video thumbnail","صورة الفيديو"));LinearLayout.LayoutParams thumbParams=new LinearLayout.LayoutParams(-1,dp(190));thumbParams.topMargin=dp(10);options.addView(thumbnail,thumbParams);thumbnail.setVisibility(View.GONE);preview=label(t("Ready for a link","جاهز لاستقبال الرابط"),19,WHITE,true);preview.setMaxLines(3);add(options,preview,10);metadata=label("",13,MUTED,false);add(options,metadata,6);add(options,button(t("▶ Open original video","▶ فتح الفيديو الأصلي"),INPUT,()->{if(!analyzedUrl.isEmpty())try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(analyzedUrl)));}catch(Exception ignored){}}),10);
  quality=new Spinner(this);add(options,label(t("Download format","صيغة التحميل"),14,WHITE,true),14);formatPicker=new FormatPicker(mode->{if(!busy)rebuildFormats();});add(options,formatPicker.view,6);qualityHeading=label(t("Video quality · MP4","جودة الفيديو · MP4"),14,WHITE,true);add(options,qualityHeading,12);qualityChoices=col();add(options,qualityChoices,4);resetFormats();quality.setBackground(shape(INPUT,12));quality.setPadding(dp(12),dp(10),dp(12),dp(10));add(options,quality,8);quality.setVisibility(View.GONE);SwitchCompat fast=new SwitchCompat(this);fast.setShowText(false);fast.setText(t("Fast download mode","وضع التحميل السريع"));fast.setTextColor(WHITE);fast.setChecked(turbo);fast.setOnCheckedChangeListener((v,on)->{if(busy){v.setChecked(turbo);return;}turbo=on;getPreferences(0).edit().putBoolean("turbo",on).apply();});add(options,fast,12);TextView speedLabel=label(t("Speed adapts to the source and connection.","السرعة حسب المصدر والاتصال."),12,MUTED,false);add(options,speedLabel,4);
  rights=new CheckBox(this);rights.setText(t("I have permission to save this content.","لدي الحق والإذن بحفظ هذا المحتوى."));rights.setTextColor(MUTED);add(options,rights,8);
  download=button(t("↓ Download MP4","↓ تحميل MP4"),ACC,this::download);add(options,download,10);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(ColorStateList.valueOf(ACC));add(options,progress,14);
  status=label(t("Idle","في الانتظار"),13,MUTED,false);status.setMaxLines(4);add(options,status,8);
  cancel=button(t("Cancel","إلغاء"),0xff34425d,()->{canceled=true;String id=processId;if(id!=null)Engine.stopAsync(id);status.setText(t("Cancel requested","جارٍ الإلغاء"));if(analysisId!=null)analysisStatus.setText(t("Canceling…","جارٍ الإلغاء…"));});cancel.setEnabled(false);cancel.setVisibility(View.GONE);add(options,cancel,8);
  add(content,options,12);options.setVisibility(View.GONE);
  queueCard=card();add(queueCard,label(t("Download manager","مدير التحميلات"),20,WHITE,true),0);add(queueCard,label(t("Control parallel jobs and speed · resume where supported","تحكم في عدد التحميلات والسرعة · الاستكمال حسب المصدر"),12,MUTED,false),6);speedGraph=new DownloadSpeedGraph(this);add(queueCard,speedGraph,6);SwitchCompat wifi=new SwitchCompat(this);wifi.setShowText(false);wifi.setText(t("Wi-Fi only","التحميل عبر Wi-Fi فقط"));wifi.setTextColor(WHITE);wifi.setChecked(wifiOnly);wifi.setOnCheckedChangeListener((v,on)->{wifiOnly=on;getPreferences(0).edit().putBoolean("wifiOnly",on).apply();});add(queueCard,wifi,10);SwitchCompat battery=new SwitchCompat(this);battery.setShowText(false);battery.setText(t("Battery saver · one job","توفير البطارية · تحميل واحد"));battery.setTextColor(WHITE);battery.setChecked(getPreferences(0).getBoolean("batterySaver",false));battery.setOnCheckedChangeListener((v,on)->getPreferences(0).edit().putBoolean("batterySaver",on).apply());add(queueCard,battery,6);add(queueCard,button(t("Download limits","حدود التحميل"),INPUT,this::downloadLimits),8);LinearLayout queueActions=row();queueActions.addView(button(t("Pause all","إيقاف الكل"),CARD,()->{DownloadService.pauseAll(this);refreshQueue();}),new LinearLayout.LayoutParams(0,-2,1));queueActions.addView(button(t("Resume all","استكمال الكل"),ACC,()->{DownloadService.resumeAll(this);refreshQueue();}),new LinearLayout.LayoutParams(0,-2,1));add(queueCard,queueActions,8);add(queueCard,button(t("Remove all","إزالة الجميع"),0xff963d46,()->new AlertDialog.Builder(this).setTitle(t("Remove all downloads?","إزالة جميع التحميلات؟")).setMessage(t("Cancel and remove all queued downloads and incomplete files. Saved media will not be deleted.","سيتم إلغاء وإزالة جميع التحميلات والملفات غير المكتملة. لن يتم حذف الملفات المحفوظة.")).setNegativeButton(t("Keep","احتفاظ"),null).setPositiveButton(t("Remove all","إزالة الجميع"),(dialog,which)->worker.execute(()->{int count=DownloadService.removeAll(getApplicationContext());runOnUiThread(()->{if(destroyed)return;refreshQueue();Toast.makeText(this,count+" "+t("downloads removed","تحميل تمت إزالته"),Toast.LENGTH_SHORT).show();});})).show()),8);queueItems=col();add(queueCard,queueItems,8);add(content,queueCard,12);toolsCard=card();add(toolsCard,label(t("Media tools","أدوات الوسائط"),20,WHITE,true),0);add(toolsCard,label(t("Edit, compress, convert or merge local videos of different sizes.","قص وضغط وتحويل ودمج الفيديوهات حتى لو اختلفت أبعادها."),14,MUTED,false),8);add(toolsCard,button(t("Select local video","اختيار فيديو من الجهاز"),ACC,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,501);}),12);add(toolsCard,button(t("Timeline studio","استوديو تعديل الفيديو"),ACC,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,505);}),8);add(toolsCard,button(t("Compress video","ضغط الفيديو"),CARD,()->pickExtra(0)),8);add(toolsCard,button(t("Convert to MP4 / MKV / MP3","تحويل إلى MP4 / MKV / MP3"),CARD,()->new AlertDialog.Builder(this).setTitle(t("Output format","صيغة الإخراج")).setItems(new String[]{"MP4","MKV","MP3"},(d,i)->pickExtra(i+1)).show()),8);add(toolsCard,button(t("Merge videos","دمج الفيديوهات"),CARD,()->pickExtra(4)),8);add(toolsCard,button(t("Rotate / video speed / GIF","تدوير / سرعة الفيديو / GIF"),INPUT,()->new AlertDialog.Builder(this).setTitle(t("Studio tools","أدوات الاستوديو")).setItems(new String[]{t("Rotate right 90°","تدوير يمين 90°"),t("Speed 2×","تسريع 2×"),t("Speed 0.5×","إبطاء 0.5×"),t("GIF (first 10 seconds)","GIF (أول 10 ثوانٍ)")},(dlg,i)->pickExtra(5+i)).show()),8);add(toolsCard,button(t("Engine & device check","فحص المحركات والجهاز"),INPUT,()->HealthCheck.open(this,ar)),8);add(content,toolsCard,12);history=card();add(content,history,12);add(history,label(t("Media library","مكتبة الوسائط"),20,WHITE,true),0);historyCount=label("",12,MUTED,false);add(history,historyCount,5);add(history,button(t("Open local video player","فتح مشغل فيديو محلي"),INPUT,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,504);}),8);EditText historySearch=new EditText(this);historySearch.setSingleLine(true);historySearch.setTextColor(WHITE);historySearch.setHintTextColor(MUTED);historySearch.setHint(t("Search saved files…","ابحث في الملفات…"));historySearch.setBackground(shape(INPUT,12));historySearch.setPadding(dp(12),dp(9),dp(12),dp(9));add(history,historySearch,10);LinearLayout libraryControls=row();Spinner filterSpinner=new Spinner(this);filterSpinner.setBackground(shape(INPUT,12));filterSpinner.setPadding(dp(8),0,dp(8),0);filterSpinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{t("All media","كل الوسائط"),t("Videos","فيديوهات"),t("Audio","صوت"),t("Images","صور"),t("Subtitles","ترجمات"),"YouTube","Facebook","Instagram","TikTok",t("Local edits","ملفات محلية")}));filterSpinner.setSelection(libraryFilter);filterSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> parent){}public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){if(libraryFilter!=position){libraryFilter=position;libraryPage=0;getPreferences(0).edit().putInt("libraryFilter",position).apply();renderHistory();}}});libraryControls.addView(filterSpinner,new LinearLayout.LayoutParams(0,-2,1));Spinner sortSpinner=new Spinner(this);sortSpinner.setBackground(shape(INPUT,12));sortSpinner.setPadding(dp(8),0,dp(8),0);sortSpinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{t("Newest first","الأحدث أولاً"),t("Largest first","الأكبر حجماً"),t("Name A–Z","الاسم أ–ي")}));sortSpinner.setSelection(librarySort);sortSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> parent){}public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){if(librarySort!=position){librarySort=position;libraryPage=0;getPreferences(0).edit().putInt("librarySort",position).apply();renderHistory();}}});libraryControls.addView(sortSpinner,new LinearLayout.LayoutParams(0,-2,1));add(history,libraryControls,8);historyItems=col();add(history,historyItems,4);historySearch.setText(historyFilter);historySearch.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){historyFilter=s.toString();libraryPage=0;renderHistory();}public void afterTextChanged(Editable e){}});renderHistory();
  link.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){String p=Platforms.detect(s.toString());platform.setText(t("Platform: ","المنصة: ")+(p.isEmpty()?"—":p));platform.setTextColor(p.isEmpty()?MUTED:0xff8ae9d0);;clearResult();analysisProgress.setVisibility(View.GONE);analysisStatus.setTextColor(MUTED);analysisStatus.setText(p.isEmpty()?t("Paste a video link to begin","الصق رابط الفيديو للبدء"):t("Platform detected · press Analyze link: ","تم التعرف على المنصة · اضغط تحليل الرابط: ")+p);}public void afterTextChanged(Editable e){}});
  link.setText(old);
  LinearLayout libraryActions=row();
  libraryActions.addView(button(t("Play visible","تشغيل الظاهر"),ACC,this::playVisibleLibrary),new LinearLayout.LayoutParams(0,-2,1));
  libraryActions.addView(button(t("★ Favorites","★ المفضلة"),CARD,()->{libraryFavoritesOnly=!libraryFavoritesOnly;libraryPage=0;renderHistory();}),new LinearLayout.LayoutParams(0,-2,1));
  libraryActions.addView(button(t("Clean missing","تنظيف المفقود"),INPUT,this::cleanMissingFiles),new LinearLayout.LayoutParams(0,-2,1));
  add(history,libraryActions,8);
  LinearLayout dataActions=row();
  dataActions.addView(button(t("Backup settings","نسخ الإعدادات"),INPUT,this::createBackup),new LinearLayout.LayoutParams(0,-2,1));
  dataActions.addView(button(t("Restore backup","استعادة نسخة"),INPUT,this::openBackup),new LinearLayout.LayoutParams(0,-2,1));
  dataActions.addView(button(t("Storage overview","مساحة التخزين"),INPUT,this::showStorageOverview),new LinearLayout.LayoutParams(0,-2,1));
  add(history,dataActions,8);
  LinearLayout nav=row();nav.setBackground(shape(CARD,18));tabs=new Button[]{button(t("⌂ Home","⌂ الرئيسية"),CARD,()->selectTab(0)),button(t("↓ Queue","↓ التحميل"),CARD,()->selectTab(1)),button(t("✂ Tools","✂ الأدوات"),CARD,()->selectTab(2)),button(t("▣ Files","▣ ملفاتي"),CARD,()->selectTab(3)),button("⚙",CARD,this::settings)};for(Button x:tabs){x.setTextSize(11);x.setPadding(dp(2),dp(8),dp(2),dp(8));nav.addView(x,new LinearLayout.LayoutParams(0,-2,1));}add(root,nav,8);queueFingerprint="";libraryFingerprint="";libraryDirty=true;refreshQueue();selectTab(tab);

 }
 private String valid(){
  String url=Platforms.normalize(link.getText().toString());
  if(url.isEmpty()||!url.toLowerCase(Locale.ROOT).startsWith("https://")){String msg=t("Enter a valid HTTPS link","أدخل رابط HTTPS صالحاً");link.setError(msg);analysisStatus.setText(msg);Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();return null;}
  return url;
 }
 private void state(boolean b,boolean canCancel){busy=b;analyze.setEnabled(!b);download.setEnabled(!b&&!analyzedUrl.isEmpty());link.setEnabled(!b);quality.setEnabled(false);if(formatPicker!=null)formatPicker.enabled(!b&&formatInfo!=null);for(Button chip:qualityButtons)chip.setEnabled(!b);cancel.setEnabled(b&&canCancel);cancel.setVisibility(b&&analysisId==null&&canCancel?View.VISIBLE:View.GONE);stopAnalysis.setVisibility(b&&analysisId!=null?View.VISIBLE:View.GONE);analyze.setAlpha(b?.65f:1f);download.setAlpha(b?.65f:1f);analyze.setText(b&&analysisId!=null?t("Analyzing…","جارٍ التحليل…"):t("Analyze link","تحليل الرابط"));}
 private void initEngine()throws Exception {Engine.prepare(this,false);}
 private void stopEngine(String id){Engine.stopAsync(id);}
 private String errorText(Throwable e){return ErrorDetails.summarize(e,600);}
 private void showAnalysisDetails(){String body=analysisStatus.getText().toString();if(!lastAnalysisError.isEmpty())body+="\n\n"+lastAnalysisError;if((lastIssue==AccessIssue.Kind.LOGIN||lastIssue==AccessIssue.Kind.AGE||lastIssue==AccessIssue.Kind.PRIVATE)&&!lastAnalysisError.isEmpty())body+="\n\n"+t("Signing in on the official site does not share your session with VideoGrab. If the platform offers an authorized download, save it there and import the file. VideoGrab does not collect passwords or session cookies.","تسجيل الدخول في الموقع الرسمي لا ينقل جلستك إلى VideoGrab. إذا أتاح المصدر تنزيل الفيديو بشكل مصرح به، احفظه هناك ثم اختر الملف من الهاتف. التطبيق لا يجمع كلمات المرور أو ملفات جلسة الدخول.");final String report=body;new AlertDialog.Builder(this).setTitle(t("Analysis details","تفاصيل التحليل")).setMessage(report).setPositiveButton(t("Close","إغلاق"),null).setNeutralButton(t("Copy report","نسخ التقرير"),(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("VideoGrab",report));}).show();}
 private void openSource(String url){if(url==null||Platforms.extract(url).isEmpty())return;try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception ex){Toast.makeText(this,t("No browser available","لا يوجد متصفح متاح"),Toast.LENGTH_SHORT).show();}}
 private void finishAnalysis(String id,String message,boolean success){if(destroyed||!id.equals(analysisId))return;analysisId=null;processId=null;analysisProgress.setVisibility(success?View.VISIBLE:View.GONE);if(success)analysisProgress.setProgress(100,true);analysisStatus.setTextColor(success?0xff83e6bd:0xffffb7a7);analysisStatus.setSingleLine(success);analysisStatus.setMaxLines(success?1:5);analysisStatus.setText(success?"100% · "+message:message);status.setText(message);state(false,false);}
 private JSONObject runAnalysisAttempt(String id,String url,int attempt)throws Exception{
  AnalysisRecovery.checkCanceled(()->canceled||destroyed||!id.equals(analysisId));
  analysisAttempts=attempt;
  String activeId=id+"-"+attempt;
  processId=activeId;
  try{
   AnalysisRecovery.checkCanceled(()->canceled||destroyed||!id.equals(analysisId));
   stage(id,35,"Connecting to "+Platforms.detect(url)+" ("+attempt+"/"+AnalysisRecovery.MAX_ATTEMPTS+")",
       "الاتصال بـ "+Platforms.detect(url)+" ("+attempt+"/"+AnalysisRecovery.MAX_ATTEMPTS+")");
   YoutubeDLRequest r=new YoutubeDLRequest(url);
   r.addOption("--no-playlist");
   r.addOption("--socket-timeout",String.valueOf(AnalysisRecovery.SOCKET_TIMEOUT_SECONDS));
   // The app owns bounded retries and backoff; avoid multiplying retries inside the extractor.
   r.addOption("--retries","0");r.addOption("--extractor-retries","0");
   r.addOption("--skip-download");r.addOption("--dump-single-json");r.addOption("--no-warnings");
   Engine.addFacebookImpersonation(r,url);
   String output=YoutubeDL.INSTANCE.execute(r,activeId,(p,eta,line)->{
    if(canceled||destroyed||!id.equals(analysisId))stopEngine(activeId);
    else if(line!=null&&!line.trim().isEmpty())stage(id,45,"Reading source response","قراءة استجابة المصدر");
    return Unit.INSTANCE;
   }).getOut();
   AnalysisRecovery.checkCanceled(()->canceled||destroyed||!id.equals(analysisId));
   stage(id,70,"Reading video details","قراءة بيانات الفيديو");
   JSONObject info;
   try{info=new JSONObject(output.trim());}catch(JSONException ex){throw new IOException("Invalid video metadata from source",ex);}
   if(info.has("entries")){
    JSONArray entries=info.optJSONArray("entries");
    JSONObject single=entries!=null&&entries.length()==1?entries.optJSONObject(0):null;
    if(single==null||single.has("entries"))throw new IOException("Choose one video, not a playlist");
    info=single;
   }
   if(info.optBoolean("is_live",false))throw new IOException("Live streams are not supported");
   if(info.optBoolean("has_drm",false))throw new IOException("DRM protected video");
   if("url".equals(info.optString("_type"))||"url_transparent".equals(info.optString("_type")))throw new IOException("Unable to extract final video metadata");
   JSONArray formats=info.optJSONArray("formats");
   if(formats!=null&&formats.length()>0){
    boolean playable=false,drm=false;
    for(int i=0;i<formats.length();i++){JSONObject f=formats.optJSONObject(i);if(f==null)continue;if(f.optBoolean("has_drm",false))drm=true;else if(!f.optString("url","").isEmpty())playable=true;}
    if(!playable)throw new IOException(drm?"All formats have DRM":"No downloadable formats");
   }else if(info.optString("url","").isEmpty())throw new IOException("No downloadable formats");
   return info;
  }finally{if(activeId.equals(processId))processId=null;}
 }
 private void analysisRetry(String id,int next,long delayMs,boolean redirected){
  runOnUiThread(()->{
   if(destroyed||canceled||!id.equals(analysisId))return;
   analysisStage=35;analysisProgress.setProgress(35,true);
   String message=redirected?t("Following public video link","جارٍ استخدام رابط الفيديو المباشر"):
       t("Temporary connection problem. Retrying in "+(delayMs/1000)+" s","مشكلة اتصال مؤقتة. إعادة المحاولة بعد "+(delayMs/1000)+" ث");
   analysisStatus.setText(message+" · "+next+"/"+AnalysisRecovery.MAX_ATTEMPTS);
   status.setText(message);
  });
 }
 private void finishAnalysisFailure(String id,String url,Throwable error){
  if(destroyed||!id.equals(analysisId))return;
  lastIssue=analysisTimeout?AccessIssue.Kind.NETWORK:canceled?AccessIssue.Kind.OTHER:AnalysisRecovery.classify(error);
  String detail=errorText(error),engine=Engine.currentVersion();
  lastAnalysisError=canceled&&!analysisTimeout?"":detail+"\n"+t("Platform: ","المنصة: ")+Platforms.detect(url)
      +"\n"+t("Engine: ","المحرك: ")+engine+"\n"+t("Attempts: ","المحاولات: ")+analysisAttempts+"/"+AnalysisRecovery.MAX_ATTEMPTS;
  failedLink=url;
  String msg=analysisTimeout?t("Analysis timed out. Check the connection and try again.","انتهت مهلة التحليل. تحقق من الاتصال وأعد المحاولة."):
      canceled?t("Analysis canceled","تم إلغاء التحليل"):AccessIssue.message(lastIssue,ar);
  if(recoveryActions!=null)recoveryActions.setVisibility(canceled&&!analysisTimeout?View.GONE:View.VISIBLE);
  preview.setText(t("No verified video found","لم يتم التحقق من الفيديو"));
  finishAnalysis(id,msg,false);
 }
 private void analyze(){
  if(destroyed||isFinishing()||busy)return;
  String url=valid();if(url==null)return;
  if(!Platforms.youtubePlaylistId(url).isEmpty()){analyzePlaylist(url);return;}
  clearResult();
  ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(link.getWindowToken(),0);
  link.clearFocus();
  String id=UUID.randomUUID().toString();
  analysisId=id;processId=null;canceled=false;analysisTimeout=false;analysisAttempts=0;state(true,true);
  analysisStage=10;analysisStatus.setSingleLine(true);analysisStatus.setTextColor(MUTED);
  analysisStatus.setText("10% · "+t("Platform detected","تم التعرف على المنصة")+" · "+Platforms.detect(url));
  analysisProgress.setProgress(10);analysisProgress.setVisibility(View.VISIBLE);status.setText(t("Analyzing…","جارٍ تحليل الرابط…"));progress.setProgress(0);
  ui.postDelayed(()->{
   if(id.equals(analysisId)){
    analysisTimeout=true;canceled=true;
    analysisStatus.setText(t("Request timed out. Stopping engine…","انتهت مهلة الاتصال. جارٍ إيقاف المحرك…"));
    stopEngine(processId);
   }
  },AnalysisRecovery.OVERALL_TIMEOUT_MS);
  worker.execute(()->{
   try{
    AnalysisRecovery.checkCanceled(()->canceled||destroyed||!id.equals(analysisId));
    stage(id,20,"Verifying video engine","التحقق من محرك الفيديو");
    try{Engine.prepareForUse(this,false);}catch(Exception e){throw new IOException("Video engine initialization failed: "+errorText(e),e);}
    AnalysisRecovery.Result<JSONObject> result=AnalysisRecovery.run(url,()->canceled||destroyed||!id.equals(analysisId),
        (source,attempt)->runAnalysisAttempt(id,source,attempt),ShortLinkResolver::resolve,
        (next,delay,redirected)->analysisRetry(id,next,delay,redirected),Thread::sleep);
    JSONObject info=result.value;
    String title=info.optString("title",t("Video","فيديو"));
    stage(id,85,"Checking quality options","فحص الجودات المتاحة");
    String thumb=info.optString("thumbnail",""),author=info.optString("uploader",info.optString("channel","")),dur=durationLabel(info.optDouble("duration",0));
    stage(id,90,"Preparing preview","تجهيز المعاينة");
    runOnUiThread(()->{
     if(destroyed||!id.equals(analysisId))return;
     if(canceled){finishAnalysisFailure(id,url,new InterruptedException("Analysis canceled or timed out"));return;}
     analyzedUrl=url;resolvedAnalysisUrl=result.url;
     canonicalKey=info.optString("extractor_key","")+":"+info.optString("id","");
     if(canonicalKey.equals(":")||canonicalKey.endsWith(":"))canonicalKey="";
     videoTitle=title;preview.setText(title);
     String details=Platforms.detect(result.url)+(author.isEmpty()?"":"  •  "+author)+(dur.isEmpty()?"":"  •  "+dur);
     metadata.setText(details);configureFormats(info,result.url);sourceCard.setVisibility(View.GONE);optionsCard.setVisibility(tab==0?View.VISIBLE:View.GONE);
     finishAnalysis(id,t("Video ready to download","الفيديو جاهز للتحميل"),true);
     final long generation=previewGeneration;final ImageView target=thumbnail;
     artworkWorker.execute(()->{
      android.graphics.Bitmap bitmap=getThumbnail(thumb);
      runOnUiThread(()->{if(!destroyed&&!isFinishing()&&generation==previewGeneration&&target==thumbnail&&url.equals(analyzedUrl)&&bitmap!=null){target.setImageBitmap(bitmap);target.setVisibility(View.VISIBLE);}});
     });
    });
   }catch(Throwable e){runOnUiThread(()->finishAnalysisFailure(id,url,e));}
  });
 }
 private void download(){
  if(busy)return;
  String url=valid();
  if(url==null)return;
  if(!rights.isChecked()){rights.setError(t("Permission required","يلزم تأكيد الإذن"));return;}
  if(!url.equals(analyzedUrl)||formatSelectors.isEmpty()){
   Toast.makeText(this,t("Press Analyze link first","اضغط تحليل الرابط أولاً"),Toast.LENGTH_SHORT).show();
   return;
  }
  final String sourceUrl=resolvedAnalysisUrl.isEmpty()?url:resolvedAnalysisUrl;
  int q=quality.getSelectedItemPosition();
  final String selector=formatSelectors.get(Math.max(0,q));
  final boolean fastMode=turbo;
  final String selectedName="audio".equals(selector)?"MP3":"MP4 · "+String.valueOf(quality.getSelectedItem());
  final String title=videoTitle;
  final long estimate=q>=0&&q<estimatedSizes.size()?estimatedSizes.get(q):0;
  long free=getFilesDir().getUsableSpace();
  if(estimate>0&&free<estimate*2+32L*1024*1024){
   new AlertDialog.Builder(this).setTitle(t("Low storage","المساحة غير كافية"))
           .setMessage(t("Free space is below the estimated temporary and output size.",
                   "المساحة أقل من الحجم المتوقع للملفات المؤقتة والنهائية."))
           .setPositiveButton(t("OK","حسناً"),null).show();
   return;
  }
  final String key=MediaIdentity.key(canonicalKey.isEmpty()?url:canonicalKey,selector);
  JSONObject existing=findSaved(key);
  if(existing!=null){
   new AlertDialog.Builder(this).setTitle(t("Already downloaded","تم تحميله مسبقاً"))
           .setMessage(t("This link and quality are in your library.",
                   "هذا الرابط والجودة موجودان في مكتبتك."))
           .setPositiveButton(t("Open file","فتح الملف"),
                   (d,w)->openLibraryItem(existing))
           .setNeutralButton(t("Download again","تحميل مرة أخرى"),
                   (d,w)->startDownload(sourceUrl,selector,selectedName,title,key,fastMode,estimate))
           .setNegativeButton(t("Cancel","إلغاء"),null).show();
   return;
  }
  startDownload(sourceUrl,selector,selectedName,title,key,fastMode,estimate);
 }
 private void startDownload(String url,String selector,String selectedName,String title,
                            String key,boolean fastMode,long estimate){
  if(busy)return;
  if(android.os.Build.VERSION.SDK_INT>=33
          &&checkSelfPermission("android.permission.POST_NOTIFICATIONS")
          !=android.content.pm.PackageManager.PERMISSION_GRANTED){
   requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},502);
  }
  Spinner schedule=schedulePicker(),captions=captionPicker();
  LinearLayout panel=col();
  panel.setPadding(dp(20),dp(8),dp(20),0);
  int rate=getPreferences(0).getInt("rateKB",0);
  long seconds=DownloadScreenModel.estimatedSeconds(estimate,rate);
  String estimateText=estimate>0
          ?t("Estimated size: ","الحجم المتوقع: ")+sizeLabel(estimate)
          :t("Estimated size unavailable","الحجم المتوقع غير متاح");
  estimateText+=seconds>0
          ?" · ~"+Math.max(1,(seconds+59)/60)+" "+t("min","دقيقة")
          :" · "+t("time depends on connection","الوقت حسب سرعة الاتصال");
  add(panel,label(estimateText,13,0xff8ae9d0,true),0);
  add(panel,schedule,10);
  if(!"audio".equals(selector))add(panel,captions,8);
  add(panel,new AppCompatTextView(this){{
   setText(t("Scheduled downloads start when the app is open; a reminder appears when due.",
           "التحميل المجدول يبدأ عند فتح التطبيق؛ يظهر تنبيه عند الموعد."));
  }},8);
  new AlertDialog.Builder(this).setTitle(t("Download options","خيارات التحميل"))
          .setView(panel)
          .setPositiveButton(t("Confirm","تأكيد"),(dlg,w)->{
           boolean accepted=DownloadService.enqueue(this,url,selector,title,selectedName,key,
                   fastMode,ScheduleRules.time(System.currentTimeMillis(),
                           delayMinutes(schedule.getSelectedItemPosition())),
                   "audio".equals(selector)?"":ScheduleRules.subtitleLanguage(captions.getSelectedItemPosition()));
           Toast.makeText(this,accepted?t("Added to download queue","تمت الإضافة إلى قائمة التحميل")
                   :t("Already queued or unable to start. Check Downloads.",
                           "موجود في القائمة أو تعذر البدء. راجع التحميلات."),
                   Toast.LENGTH_LONG).show();
           refreshQueue();
           selectTab(1);
          })
          .setNegativeButton(t("Cancel","إلغاء"),null).show();
 }
 private void selectTab(int n){tab=n;if(heroCard==null||queueCard==null)return;heroCard.setVisibility(n==0?View.VISIBLE:View.GONE);sourceCard.setVisibility(n==0&&analyzedUrl.isEmpty()?View.VISIBLE:View.GONE);optionsCard.setVisibility(n==0&&!analyzedUrl.isEmpty()?View.VISIBLE:View.GONE);queueCard.setVisibility(n==1?View.VISIBLE:View.GONE);toolsCard.setVisibility(n==2?View.VISIBLE:View.GONE);history.setVisibility(n==3?View.VISIBLE:View.GONE);if(tabs!=null)for(int i=0;i<4;i++)tabs[i].setTextColor(i==n?0xff8ae9d0:WHITE);page.scrollTo(0,0);if(n==1){renderQueue(displayedJobs,displayedSummary);}if(n==3&&libraryDirty){libraryDirty=false;renderHistory();}refreshQueue();}
 private String jobState(String s){switch(s){case "scheduled":return t("Scheduled","مجدول");case "queued":return t("Queued","في الانتظار");case "running":return t("Downloading","جارٍ التحميل");case "waiting":return t("Waiting for Wi-Fi","في انتظار Wi-Fi");case "waiting_network":return t("Waiting for internet · auto resume","في انتظار الإنترنت · استكمال تلقائي");case "retry_wait":return t("Retrying automatically","إعادة المحاولة تلقائياً");case "paused":return t("Paused","متوقف");case "stopping":return t("Stopping","جارٍ الإيقاف");case "done":return t("Saved","تم الحفظ");case "failed":return t("Failed","فشل");default:return t("Canceled","ملغي");}}
 private void refreshQueue(){
  if(queueItems==null||destroyed||queueRefreshPending)return;
  queueRefreshPending=true;
  queueWorker.execute(()->{
   try{
    DownloadService.activateDue(getApplicationContext());
    JSONArray jobs=DownloadService.snapshot(this),saved=LibraryStore.read(this);
    String lib=saved.toString(),fingerprint=jobs.toString();
    DownloadScreenModel.Summary summary=DownloadScreenModel.summarize(jobs);
    long totalBytes=0;for(int i=0;i<saved.length();i++){JSONObject item=saved.optJSONObject(i);if(item!=null)totalBytes+=item.optLong("bytes");}
    final long bytes=totalBytes;
    runOnUiThread(()->{
     queueRefreshPending=false;if(destroyed)return;
     if(!lib.equals(libraryFingerprint)){libraryFingerprint=lib;records=saved;libraryDirty=true;}
     if(tab==3&&libraryDirty){libraryDirty=false;renderHistory();}
     dashboard.setText(saved.length()+" "+t("files","ملفات")+"  •  "+summary.active+" "+t("active","نشط")+"  •  "+(bytes>0?sizeLabel(bytes):"0 KB"));
     if(tabs!=null&&tabs.length>1){String queueLabel=t("↓ Queue","↓ التحميل");tabs[1].setText(summary.total()>0?queueLabel+" ("+summary.total()+")":queueLabel);}
     displayedJobs=jobs;displayedSummary=summary;if(speedGraph!=null)speedGraph.recordFrom(jobs);
     String visibleFingerprint=fingerprint+"|"+ar;
     if(tab==1&&!visibleFingerprint.equals(queueFingerprint)){queueFingerprint=visibleFingerprint;renderQueue(jobs,summary);}
    });
   }catch(RuntimeException error){
    android.util.Log.w("VideoGrabDownloads","Could not refresh queue",error);
    runOnUiThread(()->queueRefreshPending=false);
   }
  });
 }
 private boolean playlistTab=false;
 private String expandedPlaylist="";
 private int playlistPage=0;
 private void renderQueue(JSONArray jobs,DownloadScreenModel.Summary summary){
  if(tab!=1||queueItems==null)return;
  queueItems.removeAllViews();
  JSONArray singles=new JSONArray();
  java.util.LinkedHashMap<String,JSONArray> groups=new java.util.LinkedHashMap<>();
  for(int i=0;i<jobs.length();i++){JSONObject job=jobs.optJSONObject(i);if(job==null)continue;String key=job.optString("playlistId");if(key.isEmpty())singles.put(job);else{JSONArray group=groups.get(key);if(group==null){group=new JSONArray();groups.put(key,group);}group.put(job);}}
  LinearLayout switcher=row();
  switcher.addView(button(t("Individual","تحميلات فردية")+" ("+singles.length()+")",playlistTab?INPUT:ACC,()->{playlistTab=false;renderQueue(displayedJobs,displayedSummary);}),new LinearLayout.LayoutParams(0,-2,1));
  switcher.addView(button(t("Playlists","قوائم التشغيل")+" ("+groups.size()+")",playlistTab?ACC:INPUT,()->{playlistTab=true;renderQueue(displayedJobs,displayedSummary);}),new LinearLayout.LayoutParams(0,-2,1));
  add(queueItems,switcher,8);
  if(playlistTab){
   if(groups.isEmpty())add(queueItems,label(t("No playlists","لا توجد قوائم تشغيل"),14,MUTED,false),8);
   for(java.util.Map.Entry<String,JSONArray> entry:groups.entrySet()){
    String key=entry.getKey();JSONArray group=entry.getValue();JSONObject first=group.optJSONObject(0);boolean expanded=key.equals(expandedPlaylist);
    LinearLayout tile=card();
    add(tile,button((expanded?"▲ ":"▼ ")+first.optString("playlistTitle")+" ("+group.length()+")",INPUT,()->{expandedPlaylist=expanded?"":key;playlistPage=0;renderQueue(displayedJobs,displayedSummary);}),0);
    PlaylistQueueModel stats=PlaylistQueueModel.summarize(group);
    int done=stats.completed,failed=stats.failed,pct=stats.progress;
    ProgressBar overall=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);overall.setMax(100);overall.setProgress(pct);add(tile,overall,6);
    add(tile,label(pct+"% · "+t("Done","مكتمل")+": "+done+" · "+t("Remaining","متبقي")+": "+(group.length()-done-failed)+" · "+t("Failed / canceled","فاشل / ملغى")+": "+failed,12,MUTED,false),6);
    LinearLayout controls=row();
    controls.addView(button(t("Pause","إيقاف"),INPUT,()->playlistAction(key,"pause")),new LinearLayout.LayoutParams(0,-2,1));
    controls.addView(button(t("Resume","استكمال"),ACC,()->playlistAction(key,"resume")),new LinearLayout.LayoutParams(0,-2,1));
    Button retryFailed=button(t("Retry failed ("+stats.retryable+")","إعادة الفاشل ("+stats.retryable+")"),INPUT,()->playlistAction(key,"retry_failed"));
    retryFailed.setEnabled(stats.retryable>0);
    controls.addView(retryFailed,new LinearLayout.LayoutParams(0,-2,1));
    controls.addView(button(t("Remove","إزالة"),0xff963d46,()->new AlertDialog.Builder(this).setTitle(t("Remove playlist?","إزالة القائمة؟")).setMessage(t("Saved media will be kept.","سيتم الاحتفاظ بالملفات المحفوظة.")).setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Remove","إزالة"),(dialog,which)->playlistAction(key,"remove")).show()),new LinearLayout.LayoutParams(0,-2,1));
    add(tile,controls,6);
    if(expanded){
     int pages=Math.max(1,(group.length()+19)/20);playlistPage=Math.min(playlistPage,pages-1);
     for(int i=playlistPage*20;i<Math.min(group.length(),(playlistPage+1)*20);i++){JSONObject job=group.optJSONObject(i);if(job!=null)renderQueueJob(tile,job);}
     if(pages>1){LinearLayout paging=row();Button prev=button(t("Previous","السابق"),INPUT,()->{playlistPage--;renderQueue(displayedJobs,displayedSummary);});Button next=button(t("Next","التالي"),INPUT,()->{playlistPage++;renderQueue(displayedJobs,displayedSummary);});prev.setEnabled(playlistPage>0);next.setEnabled(playlistPage+1<pages);paging.addView(prev,new LinearLayout.LayoutParams(0,-2,1));paging.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(tile,paging,8);}
    }
    add(queueItems,tile,8);
   }
   return;
  }
  jobs=singles;summary=DownloadScreenModel.summarize(jobs);
  if(summary.total()==0){
   add(queueItems,label(t("No active downloads","لا توجد تحميلات نشطة"),14,MUTED,false),6);
   return;
  }
  for(int section=DownloadScreenModel.ACTIVE;section<=DownloadScreenModel.ATTENTION;section++){
   int count=section==DownloadScreenModel.ACTIVE?summary.active
           :section==DownloadScreenModel.PAUSED?summary.paused:summary.attention;
   if(count==0)continue;
   String heading=section==DownloadScreenModel.ACTIVE?t("Active","نشط")
           :section==DownloadScreenModel.PAUSED?t("Paused & scheduled","متوقف ومجدول")
           :t("Needs attention","يحتاج متابعة");
   add(queueItems,label(heading+" · "+count,14,section==DownloadScreenModel.ATTENTION
           ?0xffffb4ab:0xff8ae9d0,true),10);
   final int group=section;
   int pages=DownloadScreenModel.pageCount(count);
   queuePages[group]=Math.min(queuePages[group],pages-1);
   for(JSONObject job:DownloadScreenModel.page(jobs,group,queuePages[group])){
    renderQueueJob(queueItems,job);

   }
   if(pages>1){
    LinearLayout paging=row();
    Button prev=button(t("Previous","السابق"),INPUT,()->{queuePages[group]--;renderQueue(displayedJobs,displayedSummary);});
    Button next=button(t("Next","التالي"),INPUT,()->{queuePages[group]++;renderQueue(displayedJobs,displayedSummary);});
    prev.setEnabled(queuePages[group]>0);next.setEnabled(queuePages[group]+1<pages);
    paging.addView(prev,new LinearLayout.LayoutParams(0,-2,1));
    TextView number=label((queuePages[group]+1)+" / "+pages,13,MUTED,true);number.setGravity(Gravity.CENTER);
    paging.addView(number,new LinearLayout.LayoutParams(0,-2,1));
    paging.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(queueItems,paging,8);
   }
  }
 }
 private void playlistAction(String key,String action){
  worker.execute(()->{DownloadService.commandPlaylist(getApplicationContext(),key,action);runOnUiThread(()->{if(!destroyed)refreshQueue();});});
 }
 private void renderQueueJob(LinearLayout parent,JSONObject job){
    String id=job.optString("id"),state=job.optString("state");
    LinearLayout tile=card();
    TextView title=label(job.optString("title"),15,WHITE,true);
    title.setMaxLines(2);
    add(tile,title,0);
    add(tile,label(Platforms.detect(job.optString("url"))+" • "
            +job.optString("quality"),12,MUTED,false),5);
    ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
    bar.setMax(100);
    bar.setProgress(job.optInt("pct"));
    add(tile,bar,8);
    if(state.equals("scheduled")){
     add(tile,label(java.text.DateFormat.getDateTimeInstance()
             .format(new Date(job.optLong("scheduledAt")))+" · "
             +t("Open app when due","افتح التطبيق عند الموعد"),12,MUTED,false),6);
    }
    String eta=job.optLong("eta",-1)>=0?" · "+job.optLong("eta")+"s":"";
    add(tile,label(jobState(state)+" · "+job.optInt("pct")+"% "
            +job.optString("speed")+eta,13,0xff8ae9d0,false),6);
    if(!job.optString("detail").isEmpty()){
     add(tile,label(job.optString("detail"),12,MUTED,false),6);
    }
    LinearLayout actions=row();
    if(state.equals("paused")||state.equals("failed")
            ||state.equals("waiting")||state.equals("scheduled")){
     actions.addView(button(t("Resume / retry","استكمال / إعادة"),ACC,()->{
      DownloadService.command(this,id,"resume");
      refreshQueue();
     }),new LinearLayout.LayoutParams(0,-2,1));
    }
    if(state.equals("running")||state.equals("queued")||state.equals("waiting")
            ||state.equals("waiting_network")||state.equals("retry_wait")){
     actions.addView(button(t("Pause","إيقاف"),CARD,()->{
      DownloadService.command(this,id,"pause");
      refreshQueue();
     }),new LinearLayout.LayoutParams(0,-2,1));
    }
    if(state.equals("canceled")||state.equals("failed")){
     actions.addView(button(t("Remove","إزالة"),CARD,()->{
      DownloadService.command(this,id,"remove");
      refreshQueue();
     }),new LinearLayout.LayoutParams(0,-2,1));
    }else{
     actions.addView(button(t("Cancel","إلغاء"),CARD,()->
             new AlertDialog.Builder(this)
                     .setTitle(t("Cancel and discard partial file?",
                             "إلغاء وحذف الجزء غير المكتمل؟"))
                     .setPositiveButton(t("Cancel download","إلغاء التحميل"),(d,w)->{
                      DownloadService.command(this,id,"cancel");
                      refreshQueue();
                     })
                     .setNegativeButton(t("Keep","احتفاظ"),null).show()),
             new LinearLayout.LayoutParams(0,-2,1));
    }
    add(tile,actions,8);
    add(parent,tile,8);
 }
 private final Runnable queueTick=new Runnable(){public void run(){if(!destroyed&&!isFinishing()){refreshQueue();ui.postDelayed(this,tab==1?2000:3500);}}};
 @Override protected void onResume(){super.onResume();queueWorker.execute(()->DownloadService.ensureRunning(getApplicationContext()));ui.removeCallbacks(queueTick);ui.post(queueTick);}
 @Override protected void onPause(){ui.removeCallbacks(queueTick);super.onPause();}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==505&&result==RESULT_OK&&data!=null&&data.getData()!=null)TimelineStudio.open(this,data.getData(),ar,this::refreshQueue);if(req==504&&result==RESULT_OK&&data!=null&&data.getData()!=null)launch(data.getData(),"video/mp4",false);if(req==501&&result==RESULT_OK&&data!=null&&data.getData()!=null)LocalTools.edit(this,data.getData(),t("Local video","فيديو محلي"),ar,this::refreshQueue);if(req==503&&result==RESULT_OK&&data!=null){ArrayList<Uri> uris=new ArrayList<>();if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());else if(data.getData()!=null)uris.add(data.getData());if(extraMode==4&&uris.size()>1)mergeOrder(uris);else if(!uris.isEmpty()&&extraMode!=4)ExtraMedia.run(this,uris,extraMode,ar,this::refreshQueue);else Toast.makeText(this,t("Select two or more videos","اختر فيديوهين أو أكثر"),Toast.LENGTH_SHORT).show();}if(req==506&&result==RESULT_OK&&data!=null&&data.getData()!=null)writeBackup(data.getData());if(req==507&&result==RESULT_OK&&data!=null&&data.getData()!=null)restoreBackup(data.getData());}
 private boolean exists(Uri uri){try(android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r")){return fd!=null;}catch(Exception e){return false;}}
 private JSONObject findSaved(String key){for(int i=records.length()-1;i>=0;i--){JSONObject item=records.optJSONObject(i);if(item!=null&&key.equals(item.optString("key"))&&exists(Uri.parse(item.optString("uri"))))return item;}return null;}
 private void persistHistory(){records=LibraryStore.read(this);renderHistory();}
 private void toggleFavorite(JSONObject item){String uri=item.optString("uri");boolean favorite=!LibraryCatalog.favorite(item);LibraryStore.setFavorite(this,uri,favorite);persistHistory();}

 private void createBackup(){Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"VideoGrab-backup.json");startActivityForResult(intent,506);}
 private void openBackup(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(intent,507);}
 private void writeBackup(Uri uri){worker.execute(()->{String error=null;try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Backup destination unavailable");out.write(ProjectBackup.create(this).getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();}catch(Exception e){error=ErrorDetails.summarize(e,300);}final String result=error;runOnUiThread(()->Toast.makeText(this,result==null?t("Backup saved. Media files themselves are not copied.","تم حفظ النسخة الاحتياطية. ملفات الوسائط نفسها لم تُنسخ."):t("Backup failed: ","فشل النسخ الاحتياطي: ")+result,Toast.LENGTH_LONG).show());});}
 private void restoreBackup(Uri uri){new AlertDialog.Builder(this).setTitle(t("Restore VideoGrab backup?","استعادة نسخة VideoGrab؟")).setMessage(t("Settings will be restored and library records merged. Media files are not copied; entries may refer to files unavailable on this device.","ستتم استعادة الإعدادات ودمج سجل المكتبة. لا يتم نسخ ملفات الوسائط وقد تشير السجلات إلى ملفات غير موجودة على هذا الجهاز.")).setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Restore","استعادة"),(d,w)->worker.execute(()->{String error=null;int added=0;try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Backup file unavailable");ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>10*1024*1024)throw new IOException("Backup file is too large");out.write(buffer,0,n);}added=ProjectBackup.restore(this,out.toString("UTF-8"));}catch(Exception e){error=ErrorDetails.summarize(e,300);}final String result=error;final int count=added;runOnUiThread(()->{if(result==null){ar=getPreferences(0).getBoolean("ar",ar);records=LibraryStore.read(this);libraryPage=0;renderHistory();Toast.makeText(this,count+" "+t("library entries merged. Reopen the app to apply all settings."," سجل مكتبة تم دمجه. أعد فتح التطبيق لتطبيق جميع الإعدادات."),Toast.LENGTH_LONG).show();}else Toast.makeText(this,t("Restore failed: ","فشلت الاستعادة: ")+result,Toast.LENGTH_LONG).show();});})).show();}
 private void showStorageOverview(){long total=0;for(int i=0;i<records.length();i++){JSONObject item=records.optJSONObject(i);if(item!=null)total+=Math.max(0,item.optLong("bytes"));}long free=getFilesDir().getUsableSpace(),capacity=getFilesDir().getTotalSpace();String message=t("Saved media indexed: ","الوسائط المسجلة: ")+sizeLabel(total)+"\n"+t("Free app storage: ","المساحة الحرة للتطبيق: ")+sizeLabel(free)+"\n"+t("App storage capacity: ","السعة المتاحة لمساحة التطبيق: ")+sizeLabel(capacity)+"\n\n"+t("Media files are stored separately through Android MediaStore. This panel reports app data volume and indexed media size; it does not delete user files.","تُحفظ الوسائط عبر Android MediaStore بشكل منفصل. تعرض هذه اللوحة مساحة بيانات التطبيق وحجم الوسائط المسجل دون حذف ملفات المستخدم.");new AlertDialog.Builder(this).setTitle(t("Storage overview","نظرة عامة على التخزين")).setMessage(message).setPositiveButton(t("Android storage settings","إعدادات تخزين Android"),(d,w)->{try{startActivity(new Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS));}catch(Exception ignored){}}).setNegativeButton(t("Close","إغلاق"),null).show();}

 private void cleanMissingFiles(){
  Toast.makeText(this,t("Checking saved files…","جارٍ فحص الملفات…"),Toast.LENGTH_SHORT).show();
  worker.execute(()->{
   int removed=LibraryStore.cleanMissing(this);
   runOnUiThread(()->{
    persistHistory();
    Toast.makeText(this,removed+" "+t("missing entries removed","سجل مفقود تم حذفه"),
            Toast.LENGTH_SHORT).show();
   });
  });
 }
 private ArrayList<JSONObject> visibleLibraryItems(){return LibraryCatalog.select(records,libraryFilter,historyFilter,libraryFavoritesOnly,librarySort);}
 private void playVisibleLibrary(){ArrayList<JSONObject> playable=new ArrayList<>();for(JSONObject item:visibleLibraryItems())if(LibraryCatalog.playable(item))playable.add(item);if(playable.isEmpty()){Toast.makeText(this,t("No playable files in this view","لا توجد ملفات قابلة للتشغيل هنا"),Toast.LENGTH_SHORT).show();return;}LibraryPlayer.open(this,playable,ar,this::persistHistory);}
 private void openLibraryItem(JSONObject item){if(LibraryCatalog.playable(item))LibraryPlayer.open(this,Collections.singletonList(item),ar,this::persistHistory);else launch(Uri.parse(item.optString("uri")),item.optString("type"),false);}
 private void removeRecord(JSONObject item,boolean deleteFile){if(deleteFile){Uri uri=Uri.parse(item.optString("uri"));try{int n=getContentResolver().delete(uri,null,null);if(n==0&&exists(uri))throw new IOException("Delete failed");}catch(Exception e){Toast.makeText(this,t("Cannot delete this file","تعذر حذف الملف"),Toast.LENGTH_SHORT).show();return;}}LibraryStore.remove(this,item.optString("uri"));persistHistory();}
 private void fileMenu(JSONObject item){String type=item.optString("type");boolean video=type.startsWith("video/");String[] options=video?new String[]{t("Open in timeline studio","فتح في استوديو التعديل"),t("Quick media tools","أدوات سريعة"),t("Remove from history only","إزالة من السجل فقط"),t("Delete saved file","حذف الملف المحفوظ")}:new String[]{t("Remove from history only","إزالة من السجل فقط"),t("Delete saved file","حذف الملف المحفوظ")};new AlertDialog.Builder(this).setTitle(item.optString("title",item.optString("name"))).setItems(options,(dialog,choice)->{int action=video?choice:choice+2;Uri uri=Uri.parse(item.optString("uri"));if(video&&action==0)TimelineStudio.open(this,uri,ar,this::refreshQueue);else if(video&&action==1)LocalTools.edit(this,uri,item.optString("title",item.optString("name")),ar,this::refreshQueue);else if(action==2)removeRecord(item,false);else new AlertDialog.Builder(this).setTitle(t("Delete file?","حذف الملف؟")).setMessage(t("This removes the file from your device.","سيتم حذف الملف من جهازك.")).setPositiveButton(t("Delete","حذف"),(d,w)->removeRecord(item,true)).setNegativeButton(t("Cancel","إلغاء"),null).show();}).setNegativeButton(t("Close","إغلاق"),null).show();}
 private void bindLibraryThumbnail(ImageView image,Uri uri,String type,long generation){String key=uri.toString();image.setTag(key);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(shape(INPUT,12));if(type.startsWith("audio/")){image.setImageResource(android.R.drawable.ic_media_ff);return;}if(type.startsWith("text/")||type.contains("subrip")){image.setImageResource(android.R.drawable.ic_menu_info_details);return;}if(type.startsWith("image/"))image.setImageResource(android.R.drawable.ic_menu_gallery);else image.setImageResource(android.R.drawable.ic_media_play);if(!type.startsWith("video/")&&!type.startsWith("image/"))return;android.graphics.Bitmap cached=libraryThumbCache.get(key);if(cached!=null){image.setImageBitmap(cached);return;}libraryArtworkWorker.execute(()->{android.graphics.Bitmap bitmap=null;try{bitmap=getContentResolver().loadThumbnail(uri,new android.util.Size(320,180),null);}catch(Exception ignored){}if(bitmap!=null)libraryThumbCache.put(key,bitmap);android.graphics.Bitmap result=bitmap;runOnUiThread(()->{if(!destroyed&&generation==libraryRenderGeneration&&key.equals(image.getTag())&&result!=null){image.clearColorFilter();image.setImageBitmap(result);}});});}
 private void renderHistory(){
  if(tab!=3||historyItems==null||historyCount==null){libraryDirty=true;return;}
  long generation=++libraryRenderGeneration;
  historyItems.removeAllViews();
  String search=historyFilter.trim().toLowerCase(Locale.ROOT);
  ArrayList<JSONObject> items=LibraryCatalog.select(
          records,libraryFilter,search,libraryFavoritesOnly,librarySort);

  int total=items.size(),shown=0;
  int start=libraryPage*60;
  int columns=Math.max(2,Math.min(3,getResources().getDisplayMetrics().widthPixels/Math.max(1,dp(190))));
  historyCount.setText(total+" "+t("saved files","ملفات محفوظة"));
  LinearLayout gridRow=null;

  for(int itemIndex=start;itemIndex<items.size()&&shown<60;itemIndex++){
   JSONObject item=items.get(itemIndex);
   String name=item.optString("name"),type=item.optString("type");
   String title=item.optString("title",name),source=item.optString("source");
   if(LibraryCatalog.favorite(item))title="★ "+title;
   String qualityName=item.optString("quality"),rawUri=item.optString("uri");
   if(rawUri.isEmpty())continue;
   Uri uri=Uri.parse(rawUri);

   if(shown%columns==0){
    gridRow=row();
    LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);
    if(shown>0)rowParams.topMargin=dp(10);
    historyItems.addView(gridRow,rowParams);
   }

   LinearLayout tile=col();
   tile.setBackground(shape(CARD,16));
   tile.setPadding(dp(8),dp(8),dp(8),dp(8));
   tile.setMinimumHeight(dp(226));

   FrameLayout previewFrame=new FrameLayout(this);
   previewFrame.setBackground(shape(INPUT,12));
   previewFrame.setClipToOutline(true);
   ImageView cover=new ImageView(this);
   cover.setContentDescription(title);
   previewFrame.addView(cover,new FrameLayout.LayoutParams(-1,-1));
   bindLibraryThumbnail(cover,uri,type,generation);
   if(type.startsWith("video/")){
    TextView play=label("▶",17,WHITE,true);
    play.setGravity(Gravity.CENTER);
    play.setBackground(shape(0xb3000000,32));
    previewFrame.addView(play,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.CENTER));
   }
   tile.addView(previewFrame,new LinearLayout.LayoutParams(-1,dp(118)));

   TextView titleView=label(title,14,WHITE,true);
   titleView.setMaxLines(2);
   titleView.setMinHeight(dp(38));
   titleView.setOnClickListener(v->openLibraryItem(item));
   add(tile,titleView,8);

   ArrayList<String> tags=new ArrayList<>();
   if(!source.isEmpty())tags.add(source);
   String folder=item.optString("folder");
   if(!folder.isEmpty()&&!folder.equalsIgnoreCase(source))tags.add(folder);
   if(!qualityName.isEmpty())tags.add(qualityName);
   String bytes=sizeLabel(item.optLong("bytes",0));
   if(!bytes.isEmpty())tags.add(bytes);
   TextView meta=label(String.join(" · ",tags),11,MUTED,false);
   meta.setMaxLines(2);
   add(tile,meta,4);

   int positionMs=item.optInt("positionMs",0),durationMs=item.optInt("durationMs",0);
   if(durationMs>0&&positionMs>0){
    ProgressBar watched=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
    watched.setMax(durationMs);
    watched.setProgress(Math.min(positionMs,durationMs));
    add(tile,watched,4);
    add(tile,label(t("Continue watching","متابعة المشاهدة"),10,0xff8ae9d0,true),2);
   }

   long timestamp=item.optLong("time",0);
   if(timestamp>0){
    String date=java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT)
            .format(new Date(timestamp));
    add(tile,label(date,10,MUTED,false),4);
   }

   LinearLayout actions=row();
   Button open=button("▶",ACC,()->openLibraryItem(item));
   open.setContentDescription(t("Open","تشغيل"));
   Button favorite=button(LibraryCatalog.favorite(item)?"★":"☆",CARD,()->toggleFavorite(item));
   favorite.setContentDescription(t("Favorite","المفضلة"));
   Button share=button("↗",CARD,()->launch(uri,type,true));
   share.setContentDescription(t("Share","مشاركة"));
   Button more=button("⋮",CARD,()->fileMenu(item));
   more.setContentDescription(t("More actions","المزيد"));
   for(Button action:new Button[]{open,favorite,share,more}){
    LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(0,dp(38),1);
    actionParams.leftMargin=dp(2);
    actionParams.rightMargin=dp(2);
    actions.addView(action,actionParams);
   }
   add(tile,actions,8);
   tile.setOnClickListener(v->openLibraryItem(item));

   LinearLayout.LayoutParams tileParams=new LinearLayout.LayoutParams(0,-2,1);
   if(shown%columns!=0)tileParams.leftMargin=dp(6);
   if(shown%columns!=columns-1)tileParams.rightMargin=dp(6);
   gridRow.addView(tile,tileParams);
   shown++;
  }

  if(start+shown<total){
   add(historyItems,label(t("Showing "+(start+shown)+" of "+total+" files",
          "يتم عرض "+(start+shown)+" من "+total+" ملف"),12,MUTED,false),8);
   add(historyItems,button(t("Load 60 more","تحميل 60 ملفاً إضافياً"),INPUT,()->{libraryPage++;renderHistory();}),8);
  }
  if(shown==0)add(historyItems,label(search.isEmpty()?t("No files in this category","لا توجد ملفات في هذا التصنيف")
          :t("No matching files","لا توجد نتائج مطابقة"),14,MUTED,false),8);
 }
 private void launch(Uri uri,String type,boolean share){if(!share&&type.startsWith("video/")){try{VideoView video=new VideoView(this);video.setVideoURI(uri);MediaController controls=new MediaController(this);controls.setAnchorView(video);video.setMediaController(controls);LinearLayout player=col();player.addView(video,new LinearLayout.LayoutParams(-1,dp(260)));Spinner playback=new Spinner(this);String[] speeds={"0.5×","1×","1.5×","2×"};float[] values={.5f,1f,1.5f,2f};playback.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,speeds));playback.setSelection(1);add(player,playback,4);final android.media.MediaPlayer[] current={null};String resumeKey="playpos_"+MediaIdentity.key(uri.toString(),"playback");video.setOnPreparedListener(mp->{current[0]=mp;int pos=getPreferences(0).getInt(resumeKey,0);if(pos>0&&pos<video.getDuration()-1000)video.seekTo(pos);});playback.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int n,long id){if(current[0]!=null)try{current[0].setPlaybackParams(current[0].getPlaybackParams().setSpeed(values[n]));}catch(RuntimeException ignored){}}});AlertDialog d=new AlertDialog.Builder(this).setTitle(t("Video player","مشغل الفيديو")).setView(player).setPositiveButton(t("Close","إغلاق"),null).create();d.setOnDismissListener(x->{int pos=video.getCurrentPosition();getPreferences(0).edit().putInt(resumeKey,pos>=video.getDuration()-1000?0:pos).apply();current[0]=null;video.stopPlayback();});video.setOnCompletionListener(mp->getPreferences(0).edit().remove(resumeKey).apply());video.setOnErrorListener((v,what,extra)->{d.dismiss();openExternal(uri,type);return true;});d.show();video.start();return;}catch(Exception ignored){}}try{Intent i=new Intent(share?Intent.ACTION_SEND:Intent.ACTION_VIEW);if(share){i.setType(type);i.putExtra(Intent.EXTRA_STREAM,uri);}else i.setDataAndType(uri,type);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(share?Intent.createChooser(i,t("Share","مشاركة")):i);}catch(Exception e){Toast.makeText(this,t("File or player unavailable","الملف أو المشغل غير متاح"),Toast.LENGTH_SHORT).show();}}
 private void openExternal(Uri uri,String type){try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){Toast.makeText(this,t("Player unavailable","المشغل غير متاح"),Toast.LENGTH_SHORT).show();}}

}
