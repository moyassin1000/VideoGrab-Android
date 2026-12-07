package com.videograb.android;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import kotlin.Unit;

public class MainActivity extends Activity {
 private final int BG=0xff101525, CARD=0xff1c2740, INPUT=0xff121c30, ACC=0xff7185ff, WHITE=0xfff3f6ff, MUTED=0xffa4b3cc;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private LinearLayout content,history; private TextView analysisStatus; private ProgressBar analysisProgress; private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper()); private volatile String analysisId=null; private volatile boolean analysisTimeout=false; private EditText link; private TextView platform,status,preview;
 private Button analyze,download,cancel; private Spinner quality; private ProgressBar progress; private CheckBox rights;
 private boolean ar, busy=false; private volatile boolean canceled=false; private volatile String processId=null;
 private String analyzedUrl="",videoTitle=""; private JSONArray records=new JSONArray();
 private final String[] qualities={"Best available / 4K","1080p","720p","480p","360p","MP3 audio"};
 private String t(String en,String arabic){return ar?arabic:en;}
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b); ar=getPreferences(0).getBoolean("ar",Locale.getDefault().getLanguage().equals("ar"));
  try{records=new JSONArray(getPreferences(0).getString("records","[]"));}catch(Exception ignored){}
  build(); receive(getIntent());
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(!busy)receive(i);}
 private void receive(Intent i){if(Intent.ACTION_SEND.equals(i.getAction())){String s=Platforms.extract(i.getStringExtra(Intent.EXTRA_TEXT)); if(!s.isEmpty())link.setText(s);}}
 private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private TextView label(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private void add(LinearLayout parent,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(v,p);}
 private Button button(String s,int c,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(WHITE);b.setTextSize(14);b.setBackground(shape(c,14));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setMinHeight(dp(48));b.setOnClickListener(v->r.run());return b;}
 private LinearLayout card(){LinearLayout l=col();l.setPadding(dp(17),dp(17),dp(17),dp(17));l.setBackground(shape(CARD,22));return l;}
 private void build(){
  String old=link==null?"":link.getText().toString();
  LinearLayout root=col();root.setBackgroundColor(BG);root.setLayoutDirection(ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
  root.setPadding(dp(16),dp(12),dp(16),dp(12));
  root.setOnApplyWindowInsetsListener((v,in)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);}else{v.setPadding(dp(16)+in.getSystemWindowInsetLeft(),dp(12)+in.getSystemWindowInsetTop(),dp(16)+in.getSystemWindowInsetRight(),dp(12)+in.getSystemWindowInsetBottom());}return in;});
  setContentView(root);
  LinearLayout header=row();TextView brand=label("▶  VideoGrab",25,WHITE,true);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
  header.addView(button(ar?"EN":"عربي",CARD,()->{if(!busy){ar=!ar;getPreferences(0).edit().putBoolean("ar",ar).apply();build();}}));add(root,header,0);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  content=col();content.setPadding(0,0,0,dp(12));scroll.addView(content);
  LinearLayout hero=card();add(hero,label(t("One link. All videos.","رابط واحد. كل الفيديوهات."),25,WHITE,true),0);
  add(hero,label(t("Paste a public video link to detect its source.","الصق رابط فيديو عام للتعرف على مصدره تلقائياً."),14,MUTED,false),8);
  LinearLayout inputRow=row();link=new EditText(this);link.setSingleLine();link.setTextColor(WHITE);link.setHintTextColor(MUTED);link.setHint("https://...");link.setTextDirection(View.TEXT_DIRECTION_LTR);link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);link.setPadding(dp(12),dp(12),dp(12),dp(12));link.setBackground(shape(INPUT,12));inputRow.addView(link,new LinearLayout.LayoutParams(0,dp(52),1));
  inputRow.addView(button(t("Paste","لصق"),ACC,()->{if(busy)return;android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c.hasPrimaryClip()){CharSequence s=c.getPrimaryClip().getItemAt(0).coerceToText(this);link.setText(Platforms.extract(s.toString()));}}));add(hero,inputRow,16);
  platform=label(t("Platform: —","المنصة: —"),15,0xffaebaff,true);add(hero,platform,10);
  analyze=button(t("Analyze link","تحليل الرابط"),ACC,this::analyze);add(hero,analyze,12);analysisProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);analysisProgress.setIndeterminate(true);analysisProgress.setVisibility(View.GONE);add(hero,analysisProgress,8);analysisStatus=label(t("Paste a link and tap Analyze","الصق الرابط ثم اضغط تحليل"),14,MUTED,false);analysisStatus.setTextIsSelectable(true);add(hero,analysisStatus,8);Button stop=button(t("Cancel analysis","إلغاء التحليل"),INPUT,()->{String id=analysisId;if(id!=null){canceled=true;analysisStatus.setText(t("Canceling…","جارٍ الإلغاء…"));stopEngine(id);}});add(hero,stop,8);add(content,hero,16);
  LinearLayout sources=card();add(sources,label(t("Automatic detection","التعرف التلقائي"),16,WHITE,true),0);add(sources,label("YouTube  •  Facebook  •  Instagram  •  TikTok\nVimeo  •  X  •  Reddit  •  Web",14,MUTED,false),8);add(content,sources,12);
  LinearLayout options=card();preview=label(t("Ready for a link","جاهز لاستقبال الرابط"),16,WHITE,true);add(options,preview,0);
  quality=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,qualities);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);quality.setAdapter(adapter);add(options,quality,12);
  rights=new CheckBox(this);rights.setText(t("I have permission to save this content.","لدي الحق والإذن بحفظ هذا المحتوى."));rights.setTextColor(MUTED);add(options,rights,8);
  download=button(t("↓  Download","↓  تحميل"),ACC,this::download);add(options,download,10);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(ColorStateList.valueOf(ACC));add(options,progress,14);
  status=label(t("Idle","في الانتظار"),13,MUTED,false);status.setMaxLines(4);add(options,status,8);
  cancel=button(t("Cancel","إلغاء"),0xff34425d,()->{canceled=true;String id=processId;if(id!=null)YoutubeDL.INSTANCE.destroyProcessById(id);status.setText(t("Cancel requested","جارٍ الإلغاء"));if(analysisId!=null)analysisStatus.setText(t("Canceling…","جارٍ الإلغاء…"));});cancel.setEnabled(false);add(options,cancel,8);
  add(content,options,12);
  history=card();add(content,history,12);renderHistory();
  link.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){String p=Platforms.detect(s.toString());platform.setText(t("Platform: ","المنصة: ")+(p.isEmpty()?"—":p));analyzedUrl="";videoTitle="";preview.setText(t("Ready for a link","جاهز لاستقبال الرابط"));}public void afterTextChanged(Editable e){}});
  link.setText(old);
  LinearLayout nav=row();Button home=button(t("Home","الرئيسية"),CARD,()->scroll.smoothScrollTo(0,0));Button saved=button(t("Downloads","التحميلات"),CARD,()->scroll.smoothScrollTo(0,history.getTop()));nav.addView(home,new LinearLayout.LayoutParams(0,-2,1));nav.addView(saved,new LinearLayout.LayoutParams(0,-2,1));add(root,nav,8);
 }
 private String valid(){
  String url=Platforms.extract(link.getText().toString());
  if(url.isEmpty()||!url.toLowerCase(Locale.ROOT).startsWith("https://")){String msg=t("Enter a valid HTTPS link","أدخل رابط HTTPS صالحاً");link.setError(msg);analysisStatus.setText(msg);Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();return null;}
  return url;
 }
 private void state(boolean b,boolean canCancel){busy=b;analyze.setEnabled(!b);download.setEnabled(!b);link.setEnabled(!b);quality.setEnabled(!b);cancel.setEnabled(b&&canCancel);analyze.setText(b&&analysisId!=null?t("Analyzing…","جارٍ التحليل…"):t("Analyze link","تحليل الرابط"));}
 private void init()throws Exception {YoutubeDL.INSTANCE.init(getApplicationContext());FFmpeg.INSTANCE.init(getApplicationContext());}
 private void stopEngine(String id){try{YoutubeDL.INSTANCE.destroyProcessById(id);}catch(Exception ignored){}}
 private String errorText(Throwable e){String s=e.getMessage();if(s==null||s.trim().isEmpty())s=e.getClass().getSimpleName();s=s.replaceAll("https?://[^\\s]+","[URL]").replaceAll("[\\r\\n]+"," ");return s.length()>380?s.substring(0,380)+"…":s;}
 private void finishAnalysis(String id,String message,boolean success){if(!id.equals(analysisId))return;analysisId=null;processId=null;analysisProgress.setVisibility(View.GONE);analysisStatus.setTextColor(success?0xff83e6bd:0xffffb7a7);analysisStatus.setText(message);status.setText(message);state(false,false);}
 private void analyze(){
  if(busy)return;String url=valid();if(url==null)return;
  ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(link.getWindowToken(),0);link.clearFocus();
  String id=UUID.randomUUID().toString();analysisId=id;processId=id;canceled=false;analysisTimeout=false;state(true,true);
  analysisStatus.setTextColor(MUTED);analysisStatus.setText(t("Initializing video engine…","جارٍ تشغيل محرك الفيديو…"));analysisProgress.setVisibility(View.VISIBLE);status.setText(t("Analyzing…","جارٍ تحليل الرابط…"));progress.setProgress(0);
  ui.postDelayed(()->{if(id.equals(analysisId)){analysisTimeout=true;canceled=true;analysisStatus.setText(t("Request timed out. Stopping engine…","انتهت مهلة الاتصال. جارٍ إيقاف المحرك…"));stopEngine(id);}},60000);
  worker.execute(()->{try{
    init();if(canceled)throw new InterruptedException();
    runOnUiThread(()->{if(id.equals(analysisId))analysisStatus.setText(t("Contacting ","جارٍ الاتصال بـ ")+Platforms.detect(url)+"…");});
    YoutubeDLRequest r=new YoutubeDLRequest(url);r.addOption("--no-playlist");r.addOption("--socket-timeout","12");r.addOption("--retries","1");r.addOption("--extractor-retries","1");r.addOption("--skip-download");r.addOption("--dump-single-json");r.addOption("--no-warnings");
    String output=YoutubeDL.INSTANCE.execute(r,id,(p,eta,line)->{if(canceled)stopEngine(id);return Unit.INSTANCE;}).getOut();
    if(canceled)throw new InterruptedException();
    JSONObject info=new JSONObject(output.trim());String title=info.optString("title",t("Video","فيديو"));
    runOnUiThread(()->{if(!id.equals(analysisId))return;analyzedUrl=url;videoTitle=title;preview.setText(title);finishAnalysis(id,t("Found: ","تم العثور على: ")+title,true);});
  }catch(Throwable e){String detail=errorText(e);runOnUiThread(()->{if(!id.equals(analysisId))return;String msg=analysisTimeout?t("Analysis timed out. Try another link or network.","انتهت مهلة التحليل. جرب رابطاً أو شبكة أخرى."):canceled?t("Analysis canceled","تم إلغاء التحليل"):t("Analysis failed: ","فشل التحليل: ")+detail;preview.setText(t("No verified video found","لم يتم التحقق من الفيديو"));finishAnalysis(id,msg,false);});}});
 }
 private void download(){
  if(busy)return;String url=valid();if(url==null)return;if(!rights.isChecked()){rights.setError(t("Permission required","يلزم تأكيد الإذن"));return;}
  int q=quality.getSelectedItemPosition();boolean audio=q==5;String id=UUID.randomUUID().toString();processId=id;canceled=false;state(true,true);progress.setProgress(0);status.setText(t("Preparing…","جارٍ التجهيز…"));
  worker.execute(()->{File dir=new File(getCacheDir(),"job-"+id);try{
    init();if(canceled)throw new InterruptedException();if(!dir.mkdirs())throw new IOException("Cannot create download directory");
    YoutubeDLRequest req=new YoutubeDLRequest(url);req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("--restrict-filenames");req.addOption("--socket-timeout","20");req.addOption("-o",new File(dir,"%(title).150s-%(id)s.%(ext)s").getAbsolutePath());
    if(audio){req.addOption("-x");req.addOption("--audio-format","mp3");req.addOption("--audio-quality","0");}
    else{int h=new int[]{2160,1080,720,480,360}[q];req.addOption("-f","bestvideo[height<="+h+"][ext=mp4]+bestaudio[ext=m4a]/best[height<="+h+"][ext=mp4]");req.addOption("--merge-output-format","mp4");}
    YoutubeDL.INSTANCE.execute(req,id,(p,eta,line)->{if(canceled)YoutubeDL.INSTANCE.destroyProcessById(id);runOnUiThread(()->{if(!canceled){int v=Math.max(0,Math.min(100,p.intValue()));progress.setProgress(v);status.setText(v+"%  •  "+t("ETA ","متبقي ")+(eta<0?"—":eta+"s")+"\n"+line);}});return Unit.INSTANCE;});
    if(canceled)throw new InterruptedException();File[] fs=dir.listFiles((d,n)->n.endsWith(audio?".mp3":".mp4"));if(fs==null||fs.length==0)throw new IOException("No media file");
    for(File f:fs){Uri uri=save(f,audio);String name=f.getName();runOnUiThread(()->{try{JSONObject item=new JSONObject();item.put("name",name);item.put("uri",uri.toString());item.put("type",audio?"audio/mpeg":"video/mp4");records.put(item);getPreferences(0).edit().putString("records",records.toString()).apply();renderHistory();}catch(Exception ignored){}});}
    runOnUiThread(()->{progress.setProgress(100);status.setText(t("Saved to Downloads / VideoGrab","تم الحفظ في Downloads / VideoGrab"));state(false,false);});
  }catch(Throwable e){String detail=errorText(e);runOnUiThread(()->{status.setText(canceled?t("Canceled","تم الإلغاء"):t("Download failed: ","فشل التحميل: ")+detail);state(false,false);});}finally{processId=null;File[] f=dir.listFiles();if(f!=null)for(File x:f)x.delete();dir.delete();}});
 }
 private Uri save(File f,boolean audio)throws Exception{
  ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,f.getName());v.put(MediaStore.MediaColumns.MIME_TYPE,audio?"audio/mpeg":"video/mp4");v.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/VideoGrab");v.put(MediaStore.MediaColumns.IS_PENDING,1);
  Uri uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Storage unavailable");
  try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Cannot open output");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
  catch(Exception e){getContentResolver().delete(uri,null,null);throw e;}
  v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);getContentResolver().update(uri,v,null,null);return uri;
 }
 private void renderHistory(){
  history.removeAllViews();add(history,label(t("Your downloads","ملفاتك المحملة"),18,WHITE,true),0);
  if(records.length()==0)add(history,label(t("No downloads yet","لا توجد تحميلات بعد"),14,MUTED,false),8);
  for(int i=records.length()-1;i>=0;i--){JSONObject item=records.optJSONObject(i);if(item==null)continue;String name=item.optString("name"),type=item.optString("type");Uri uri=Uri.parse(item.optString("uri"));
   add(history,label(name,14,WHITE,false),10);LinearLayout r=row();r.addView(button(t("Open","تشغيل"),INPUT,()->launch(uri,type,false)),new LinearLayout.LayoutParams(0,-2,1));r.addView(button(t("Share","مشاركة"),INPUT,()->launch(uri,type,true)),new LinearLayout.LayoutParams(0,-2,1));add(history,r,6);
  }
 }
 private void launch(Uri uri,String type,boolean share){try{Intent i=new Intent(share?Intent.ACTION_SEND:Intent.ACTION_VIEW);if(share){i.setType(type);i.putExtra(Intent.EXTRA_STREAM,uri);}else i.setDataAndType(uri,type);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(share?Intent.createChooser(i,t("Share","مشاركة")):i);}catch(Exception e){Toast.makeText(this,t("File or player unavailable","الملف أو المشغل غير متاح"),Toast.LENGTH_SHORT).show();}}
 @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setMessage(t("A task is active. Stay on this screen?","هناك عملية جارية. ابق في الشاشة؟")).setPositiveButton(t("Stay","البقاء"),null).setNegativeButton(t("Leave","خروج"),(d,w)->{canceled=true;if(processId!=null)YoutubeDL.INSTANCE.destroyProcessById(processId);finish();}).show();}else super.onBackPressed();}
}
