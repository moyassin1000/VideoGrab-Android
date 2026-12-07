package com.videograb.android;
import org.junit.Test;import static org.junit.Assert.*;
public class ErrorDetailsTest {
 @Test public void prioritizesActualError(){assertEquals("ERROR: Requested format is not available",ErrorDetails.summarize(new Exception("WARNING: old version\nERROR: Requested format is not available"),600));}
 @Test public void hidesUrls(){assertEquals("ERROR: [URL]",ErrorDetails.summarize(new Exception("ERROR: https://example.com/video?token=secret"),600));}
 @Test public void retainsExceptionType(){assertEquals("IllegalStateException",ErrorDetails.summarize(new IllegalStateException(),600));}
 @Test public void limitsOutput(){assertTrue(ErrorDetails.summarize(new Exception("ERROR: long message"),8).length()<=9);}
}