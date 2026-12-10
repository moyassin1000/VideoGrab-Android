package com.videograb.android;
import java.util.Locale;
final class AccessIssue {
 enum Kind {AGE,LOGIN,PRIVATE,REMOVED,NETWORK,RATE,OTHER}
 static Kind classify(String text){String s=text==null?"":text.toLowerCase(Locale.ROOT);
 if(s.contains("age-restricted")||s.contains("age restricted")||s.contains("verify your age")||s.contains("confirm your age")||s.contains("age restriction"))return Kind.AGE;
 if(s.contains("private video")||s.contains("video is private")||s.contains("friends only")||s.contains("not authorized to access"))return Kind.PRIVATE;
 if(s.contains("deleted")||s.contains("removed by")||s.contains("video has been removed")||s.contains("no longer available"))return Kind.REMOVED;
 if(s.contains("requires authentication")||s.contains("login required")||s.contains("log in")||s.contains("sign in")||s.contains("login is required")||s.contains("authentication required")||s.contains("cookies are needed"))return Kind.LOGIN;
 if(s.contains("too many requests")||s.contains("http error 429")||s.contains("rate limit"))return Kind.RATE;
 if(s.contains("timed out")||s.contains("connection reset")||s.contains("unable to resolve")||s.contains("network is unreachable")||s.contains("connection refused"))return Kind.NETWORK;
 return Kind.OTHER;}
 static String message(Kind k,boolean ar){switch(k){
 case AGE:return ar?"محرك المصدر أبلغ عن تحقق عمر أو تسجيل دخول. إذا كان الفيديو يفتح في التصفح الخفي دون حساب، فقد تكون المشكلة في طريقة اتصال المحرك بالمصدر؛ حدّث المحرك وأعد المحاولة.":"The extractor reported age verification or login. If the video opens anonymously in incognito, this may be an extractor or browser-connection issue; update the engine and retry.";
 case LOGIN:return ar?"المصدر يتطلب تسجيل الدخول. افتح الفيديو في الموقع الرسمي.":"The source requires login. Open the official video.";
 case PRIVATE:return ar?"الفيديو خاص أو لا تتوفر صلاحية الوصول إليه.":"The video is private or access is unavailable.";
 case REMOVED:return ar?"الفيديو غير متاح أو تمت إزالته من المصدر.":"The video is unavailable or removed.";
 case RATE:return ar?"المصدر يحدّ الطلبات مؤقتاً. حاول مرة أخرى لاحقاً.":"The source is rate limiting requests. Retry later.";
 case NETWORK:return ar?"تعذر الاتصال بالمصدر. تحقق من الإنترنت ثم أعد المحاولة.":"Could not connect to the source. Check your connection and retry.";
 default:return ar?"تعذر استخراج بيانات الفيديو. اضغط لعرض التفاصيل.":"Could not extract video details. Tap to see details.";}}
 static boolean restricted(Kind k){return k==Kind.AGE||k==Kind.LOGIN||k==Kind.PRIVATE;}
}